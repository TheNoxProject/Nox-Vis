# Nox Vis

A native Android calorie tracker for North Indian diets and desi portions ("ek katori", "ek mutthi", "thoda sa").
Pure AMOLED black by default, with muted dark and light themes. Kotlin, Jetpack Compose, Room, DataStore, WorkManager and a Glance widget.

Developed by Priyam Rai.

## Screenshots

<p align="center">
  <img src="docs/screenshots/home.jpg" width="30%" alt="Home: calorie ring, macro cards and water">
  <img src="docs/screenshots/history.jpg" width="30%" alt="History: 7-day average and Ask AI">
  <img src="docs/screenshots/settings.jpg" width="30%" alt="Settings, grouped into folders">
</p>

## What it does

- **Log by typing, speaking or photo.** Tap the "+" button on Home. Foods are looked up in this order: saved cache, the bundled offline foods (about 17,000, see below), then your AI providers in your chosen fallback order. With no connection, the entry is queued and added automatically later.
- **Voice edits.** Say "make the roti 2" or "remove the dal" and confirm the change before it is applied.
- **History.** Each day against its targets, editable day notes, a weight chart with 7 and 30-day averages, a weekly water average, and "Ask AI about my week".
- **Settings, in folders.** Profile and targets, Appearance, AI providers, Reminders and security, Data and backup, About.
- **Themes.** Midnight, Graphite, Forest and Dusk (dark), Paper, Mist and Sand (light).
- **Widget.** Today's calories, a progress bar, macros when the widget is wide, and a mic button that opens the app straight into voice logging.
- **Private.** Everything stays on the phone. Only the text of a food, or a downscaled photo, goes to the AI provider you set up. The weekly insight sends only totals. Photos are not stored. API keys are kept encrypted and are left out of backups unless you choose to include them.

Calorie values are estimates and can be off. Nox Vis is not medical advice.

## Food data and credits

The offline foods (about 17,000) come from a hand-checked starter list of about 150 foods, IFCT 2017 (ICMR-NIN), the Anuvaad Indian Nutrient Databank, USDA FoodData Central (Foundation, SR Legacy and Survey/FNDDS) and an Indian foods list of about 5,000 entries. Only sources that contributed foods are credited, with licences, in **Settings, Data sources and credits**. The merge script is `tools/build_seed.py`; it drops rows whose macros do not add up to their own calories and keeps the starter list first.

Licence notes: USDA FoodData Central is public domain (CC0), and the ifct2017 package is AGPL-3.0-or-later. Check this before publishing the app or its source anywhere public.

## AI providers

Add a key for any of Gemini, OpenAI, Groq or Claude in **Settings, AI providers**, and press Test. A local OpenAI-compatible server also works (set its URL and model). Order them to set the fallback sequence. Photos need a vision-capable provider: Gemini, OpenAI or Claude.

## Project layout

`app/src/main/java/com/noxproject/noxdiet/`

| Folder | Contents |
| --- | --- |
| `core` | Day clock, query normaliser, nutrition maths |
| `data` | Room database, DataStore settings, encrypted key store, repository, seed foods, backup and CSV |
| `ai` | Providers, fallback manager, food resolver, offline queue, voice edits, weekly insight, photo parser |
| `ui` | Home, History, Settings, Onboarding, theme and shared components |
| `reminders`, `security`, `widget` | Meal reminders, biometric lock, home screen widget |

The internal package name `com.noxproject.noxdiet`, the database file `nox_diet.db` and the `noxdiet://` link scheme are unchanged from the app's first name, so existing installs and data keep working.
