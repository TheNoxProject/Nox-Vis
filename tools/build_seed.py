"""Builds app/src/main/assets/seed_foods.json from the curated table and the open datasets.

Priority (first one wins when two sources have the same food):
  1. curated   - the hand-checked 150 everyday foods (seed_foods_curated.json)
  2. indb      - Anuvaad Indian Nutrient Databank, cooked dishes
  3. ifct      - IFCT 2017 raw foods, ICMR-NIN (via the ifct2017 package)
  4. usda_foundation, usda_sr_legacy, usda_fndds - USDA FoodData Central
  5. indian5k  - indian_foods_5000.json
Everything is stored per 100 g. Micronutrients (iron, calcium, sodium, sugar, B12, D) are kept when a source has them. Rows whose macros do not add up to their own calories are dropped.
Run: python3 tools/build_seed.py <inputs_dir> <curated.json> <out.json>
"""
import csv, glob, json, math, os, re, sys
import openpyxl
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from qn_port import parse as qn_parse

def core(n): return qn_parse(n)[1]

inputs, curated_path, out_path = sys.argv[1:4]
stats, dropped = {}, {}

def clean(s): return re.sub(r"\s+", " ", s).strip()
def f(v):
    try:
        x = float(v)
        return x if math.isfinite(x) else None
    except (TypeError, ValueError):
        return None

# Words in brackets that appear on many foods ("toasted", "fried") say how a food is made, not what it is called.
inner_count = {}
def _count_inner(name):
    for i in re.findall(r"\(([^()]*)\)", name or ""):
        inner_count[i.lower()] = inner_count.get(i.lower(), 0) + 1
_ws = openpyxl.load_workbook(glob.glob(os.path.join(inputs, "*INDB*.xlsx"))[0], read_only=True).active
for _r in list(_ws.iter_rows(values_only=True))[1:]: _count_inner(_r[1])

def aliases(name, extra=(), loose=True):
    """The name, its slash-separated variants and (for the curated sources) parenthesised words.
    loose=False is used for the big USDA-style list: only a simple 'name (preparation)' also gets a short alias."""
    out = []
    def add(n):
        n = clean(n).lower().strip(" ,.;")
        if n and n not in out and len(n) <= 80 and n.count("(") == n.count(")"): out.append(n)
    add(name)
    plain = re.sub(r"\([^)]*\)", " ", name)
    inner = re.findall(r"\(([^)]*)\)", name)
    if loose or (inner and all("," not in i for i in inner)):
        for part in re.split(r"/", plain): add(part)
    if loose:
        for i in inner:
            if len(i) <= 40 and inner_count.get(i.lower(), 0) <= 2 and not re.search(r"[()]|\d|raw|cooked|boneless|grades|lean|fat", i, re.I):
                for part in re.split(r"/", i): add(part)
        # IFCT lists varieties as "Brinjal 2", "Brinjal 20": the plain name should find them too
        add(re.sub(r"\s+\d+$", "", plain))
    for e in extra: add(e)
    return out[:8]

def plausible(source, kcal, p, c, fat, fiber, fibre_in_carbs):
    if kcal is None or p is None or c is None or fat is None: return False
    if min(kcal, p, c, fat) < 0: return False
    if kcal > 900 or p > 100 or c > 100 or fat > 100 or p + c + fat > 110: return False
    fi = fiber or 0
    est = 4 * p + 4 * max(c - fi, 0) + 2 * min(fi, c) + 9 * fat if fibre_in_carbs else 4 * p + 4 * c + 2 * fi + 9 * fat
    if kcal < 25: return abs(est - kcal) <= 15
    return abs(est - kcal) / kcal <= 0.30

rows, seen = [], set()
def add(source, names, portion, grams, kcal, p, c, fat, fiber, micro=None):
    """Adds a food unless its main name's search key is taken. Aliases whose search key is
    already used by an earlier food are dropped, so every key points at exactly one food."""
    kept = []
    for n in names:
        k = core(n)
        if k and k not in seen and k not in [core(x) for x in kept]: kept.append(n)
    if not names or core(names[0]) == "" or names[0] not in kept:
        stats[source + "_dupe"] = stats.get(source + "_dupe", 0) + 1; return
    for n in kept: seen.add(core(n))
    row = {"names": kept, "portion": portion, "grams": round(grams, 1), "kcal": round(kcal, 1),
           "protein": round(p, 2), "carbs": round(c, 2), "fat": round(fat, 2), "fiber": round(fiber, 2)}
    for k, v in (micro or {}).items():
        if v is not None and v > 0: row[k] = round(v, 3)
    rows.append(row)
    stats[source] = stats.get(source, 0) + 1

def drop(source): dropped[source] = dropped.get(source, 0) + 1

# 1. curated
for r in json.load(open(curated_path, encoding="utf-8")):
    add("curated", r["names"], r["portion"], r["grams"], r["kcal"], r["protein"], r["carbs"], r["fat"], r["fiber"])

# 2. INDB (Anuvaad)
ws = openpyxl.load_workbook(glob.glob(os.path.join(inputs, "*INDB*.xlsx"))[0], read_only=True).active
data = list(ws.iter_rows(values_only=True)); h = {n: i for i, n in enumerate(data[0])}
for r in data[1:]:
    name = r[h["food_name"]]
    kc, c, p, fa, fi = f(r[h["energy_kcal"]]), f(r[h["carb_g"]]), f(r[h["protein_g"]]), f(r[h["fat_g"]]), f(r[h["fibre_g"]]) or 0
    if not name or not plausible("indb", kc, p, c, fa, fi, True): drop("indb"); continue
    unit = clean(r[h["servings_unit"]] or "")
    skc = f(r[h["unit_serving_energy_kcal"]])
    grams = skc / kc * 100 if (skc and kc and kc > 5) else None
    if not grams:
        sp = f(r[h["unit_serving_protein_g"]])
        grams = sp / p * 100 if (sp and p and p > 1) else None
    if unit and grams and 5 <= grams <= 1500:
        portion, g = f"1 {unit} ({grams:.0f} g)", grams
    else:
        portion, g = "100 g", 100.0
    micro = {"iron": f(r[h["iron_mg"]]), "calcium": f(r[h["calcium_mg"]]), "sodium": f(r[h["sodium_mg"]]), "sugar": f(r[h["freesugar_g"]])}
    add("indb", aliases(name), portion, g, kc, p, c, fa, fi, micro)

# 3. IFCT 2017 raw foods
ifct = glob.glob(os.path.join(inputs, "ifct*", "ifct2017-main"))[0]
for r in csv.DictReader(open(os.path.join(ifct, "compositions", "index.csv"), encoding="utf-8")):
    kj, p, c, fa, fi = f(r["enerc"]), f(r["protcnt"]), f(r["choavldf"]), f(r["fatce"]), f(r["fibtg"]) or 0
    if kj is None: drop("ifct"); continue
    kc = kj / 4.184
    if not plausible("ifct", kc, p, c, fa, fi, False): drop("ifct"); continue
    hindi = [clean(x[2:]).rstrip(".") for x in r["lang"].split(";") if x.strip().startswith("H. ")]
    names = aliases(r["name"], [h for h in hindi if re.fullmatch(r"[A-Za-z' -]+", h)])
    micro = {"iron": f(r["fe"]), "calcium": f(r["ca"]), "sodium": f(r["na"]), "sugar": f(r["fsugar"]), "d": f(r["vitd"])}
    add("ifct", names, "100 g", 100.0, kc, p, c, fa, fi, micro)


# 4. USDA FoodData Central (public domain). Newest Foundation release first, then older ones for
#    foods that were dropped later, then SR Legacy and the FNDDS survey foods.
def usda_nutrients(food):
    by = {}
    for n in food.get("foodNutrients", []):
        nut = n.get("nutrient") or {}
        if n.get("amount") is not None: by[nut.get("id")] = n["amount"]
    kcal = next((by[i] for i in (1008, 2047, 2048) if i in by), None)
    if kcal is None and 1062 in by: kcal = by[1062] / 4.184
    return kcal, by

def usda_portion(food):
    """One household portion as (label, grams), or None. Skips 'quantity not specified' style rows."""
    best = None
    for pt in sorted(food.get("foodPortions", []), key=lambda x: x.get("sequenceNumber", 99)):
        grams = f(pt.get("gramWeight"))
        if not grams or grams <= 0: continue
        unit = (pt.get("measureUnit") or {}).get("name", "")
        desc = clean(pt.get("portionDescription") or "")
        mod = clean(str(pt.get("modifier") or ""))
        amount = f(pt.get("amount") or pt.get("value")) or 1.0
        if desc:
            label = desc
        else:
            label = " ".join(x for x in (f"{amount:g}", unit if unit not in ("undetermined", "RACC") else "", mod if not mod.isdigit() else "") if x)
        if re.search(r"not specified|n/?a|racc|guideline|undetermined\s*$", label, re.I) or len(label) > 60: continue
        per = grams / amount if not desc else grams
        if not (5 <= per <= 1500): continue
        label = re.sub(r"^(\d+(?:\.\d+)?)\s", lambda m: f"{float(m.group(1)):g} ", label)
        best = best or (label if desc or label.startswith("1 ") else f"1 {label.split(' ', 1)[-1]}" if amount != 1 else label, per)
        if best: break
    return best

def usda_names(desc):
    """'Apples, raw, with skin' also answers to 'apples raw with skin', and 'Bananas, raw' to 'bananas'/'banana'."""
    desc = clean(desc)
    out = [desc.lower()]
    flat = re.sub(r"\s*,\s*", " ", desc).lower()
    if flat != out[0]: out.append(flat)
    parts = [x.strip() for x in desc.split(",")]
    if len(parts) == 2 and parts[1].lower() in ("raw", "fresh", "cooked", "boiled"):
        base = parts[0].lower()
        out.append(base)
        if base.endswith("s") and not base.endswith("ss") and len(base) > 3: out.append(base[:-1])
    return out[:6]

def usda_add(source, food, fibre_in_carbs=True):
    kcal, by = usda_nutrients(food)
    p, c, fa, fi = by.get(1003), by.get(1005), by.get(1004), by.get(1079) or 0
    if not plausible(source, kcal, p, c, fa, fi, True): drop(source); return
    portion = usda_portion(food)
    label, g = (f"{portion[0]} ({portion[1]:.0f} g)", portion[1]) if portion else ("100 g", 100.0)
    sugar = by.get(2000)
    d = by.get(1114)
    if d is None and 1110 in by: d = by[1110] * 0.025
    micro = {"iron": by.get(1089), "calcium": by.get(1087), "sodium": by.get(1093), "sugar": sugar, "b12": by.get(1178), "d": d}
    add(source, usda_names(food["description"]), label, g, kcal, p, c, fa, fi, micro)

seen_fdc = set()
for pat in ("*foundation_food_json_2026-10-29*", "*foundation_food_json_2026-04-30*", "*foundation_food_json_2025-12-18*"):
    for path in sorted(glob.glob(os.path.join(inputs, pat, "*.json"))):
        for food in json.load(open(path, encoding="utf-8"))["FoundationFoods"]:
            if not isinstance(food, dict) or food.get("fdcId") in seen_fdc: continue
            seen_fdc.add(food["fdcId"]); usda_add("usda_foundation", food)
for path in sorted(glob.glob(os.path.join(inputs, "*sr_legacy*", "*.json"))):
    for food in json.load(open(path, encoding="utf-8"))["SRLegacyFoods"]: usda_add("usda_sr_legacy", food)
survey = sorted(glob.glob(os.path.join(inputs, "*survey_food_json*", "surveyDownload.json")))
for food in json.load(open(survey[0], encoding="utf-8"))["SurveyFoods"]: usda_add("usda_fndds", food)

# 5. indian_foods_5000.json
five_k = json.load(open(glob.glob(os.path.join(inputs, "indian_foods_5000.json"))[0], encoding="utf-8"))
hindi_count = {}
for r in five_k:
    hn = (r.get("hindiName") or "").lower()
    hindi_count[hn] = hindi_count.get(hn, 0) + 1
for r in five_k:
    kc, p, c, fa = f(r.get("calories")), f(r.get("protein")), f(r.get("carbs")), f(r.get("fat"))
    if not plausible("indian5k", kc, p, c, fa, 0, False): drop("indian5k"); continue
    hn = r.get("hindiName", "")
    extra = [hn] if hn and re.fullmatch(r"[A-Za-z' -]+", hn) and hindi_count.get(hn.lower(), 0) <= 3 else []
    servings = [s for s in r.get("servings", []) if f(s.get("amount")) and 5 <= f(s["amount"]) <= 1500]
    pick = next((s for s in servings if s["label"].lower().startswith("1 ") and f(s["amount"]) != 100), None) \
        or next((s for s in servings if f(s["amount"]) != 100), None)
    portion, g = (pick["label"], f(pick["amount"])) if pick else ("100 g", 100.0)
    # fibre is not in this dataset, so it is left at 0 rather than guessed
    add("indian5k", aliases(r["name"], extra, loose=False), portion, g, kc, p, c, fa, 0.0)

json.dump(rows, open(out_path, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
print("added:", stats); print("dropped (macros do not add up):", dropped); print("total foods:", len(rows))
print("size KB:", os.path.getsize(out_path) // 1024)
