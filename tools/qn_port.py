"""Python copy of core/QueryNormalizer.kt, used only to dedupe seed foods by the same key the app searches with."""
import json, re, unicodedata, math
dd = {chr(0x966+i): str(i) for i in range(10)}
NUM = {"ek":1,"one":1,"\u090f\u0915":1,"do":2,"two":2,"\u0926\u094b":2,"teen":3,"three":3,"char":4,"chaar":4,"four":4,"paanch":5,"panch":5,"five":5,
 "chhe":6,"six":6,"saat":7,"seven":7,"aath":8,"eight":8,"nau":9,"nine":9,"das":10,"ten":10,"aadha":.5,"aadhi":.5,"adha":.5,"adhi":.5,"half":.5,
 "quarter":.25,"dedh":1.5,"derh":1.5,"dhai":2.5,"dhaai":2.5,"thoda":.5,"thodi":.5}
FILL = {"sa","si","se","ke","ka","ki","of","a","an","the","some","with","aur","and","plus"}
US = {"katori":"katori","katoris":"katori","katora":"katori","bowl":"katori","bowls":"katori","cup":"cup","cups":"cup","glass":"glass","glasses":"glass","gilas":"glass","gilaas":"glass",
 "plate":"plate","plates":"plate","piece":"piece","pieces":"piece","pc":"piece","pcs":"piece","slice":"slice","slices":"slice","tsp":"tsp","teaspoon":"tsp","teaspoons":"tsp",
 "tbsp":"tbsp","tablespoon":"tbsp","tablespoons":"tbsp","chamach":"chamach","chammach":"chamach","mutthi":"mutthi","muthi":"mutthi","mushti":"mutthi","handful":"mutthi",
 "scoop":"scoop","scoops":"scoop","packet":"packet","pack":"packet","packets":"packet","can":"can","g":"g","gm":"g","gms":"g","gram":"g","grams":"g","ml":"ml"}
UNITS = set(US.values()); SIZES = {"small","medium","large","big","regular","chhota","chota","chhoti","choti","bada","badi"}
def qty(t):
    try:
        v = float(t)
        if v > 0 and math.isfinite(v): return v
    except ValueError: pass
    m = re.fullmatch(r"(\d+)/(\d+)", t)
    if m and int(m[1])>0 and int(m[2])>0: return int(m[1])/int(m[2])
    return NUM.get(t)
def canon(t):
    if t in US: return US[t]
    s = t[:-1] if len(t)>3 and t.endswith("s") and not t.endswith("ss") and not t.endswith("us") else t
    return US.get(s, s)
def parse(raw):
    s = "".join(dd.get(c,c) for c in raw.lower())
    s = re.sub(r"(?<=\d)(?=[a-z])|(?<=[a-z])(?=\d)", " ", s)
    s = "".join(c if (c.isalnum() or unicodedata.category(c).startswith("M") or c in "./ ") else " " for c in s)
    toks = [t.strip("./") for t in s.split()]; toks = [t for t in toks if t]
    q=None; unit=None; key=[]; food=[]
    for t in toks:
        if t in FILL: continue
        if q is None:
            v = qty(t)
            if v is not None: q=v; continue
        w = canon(t)
        if w in UNITS:
            unit = unit or w; key.append(w)
        elif w in SIZES: key.append(w)
        else: key.append(w); food.append(w)
    return " ".join(sorted(key)), " ".join(sorted(food)), q or 1.0, unit
