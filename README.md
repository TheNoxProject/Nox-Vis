# Nox Vis

A native Android calorie tracker for North Indian diets and desi portions ("ek katori", "ek mutthi", "thoda sa").
Pure AMOLED black by default, with muted dark and light themes. Kotlin, Jetpack Compose, Room, DataStore, WorkManager and a Glance widget.

Developed by Priyam Rai.

## What it does

- **Log by typing, speaking or photo.** Tap the "+" button on Home. Foods are looked up in this order: saved cache, the bundled seed of 150 common foods, then your AI providers in your chosen fallback order. With no connection, the entry is queued and added automatically later.
- **Voice edits.** Say "make the roti 2" or "remove the dal" and confirm the change before it is applied.
- **History.** Each day against its targets, editable day notes, a weight chart with 7 and 30-day averages, a weekly water average, and "Ask AI about my week".
- **Settings, in folders.** Profile and targets, Appearance, AI providers, Reminders and security, Data and backup, About.
- **Themes.** Midnight, Graphite, Forest and Dusk (dark), Paper, Mist and Sand (light).
- **Widget.** Today's calories, a progress bar, macros when the widget is wide, and a mic button that opens the app straight into voice logging.
- **Private.** Everything stays on the phone. Only the text of a food, or a downscaled photo, goes to the AI provider you set up. The weekly insight sends only totals. Photos are not stored. API keys are kept encrypted and are left out of backups unless you choose to include them.

Calorie values are estimates and can be off. Nox Vis is not medical advice.

## Building

Nothing needs installing on your computer. GitHub Actions builds it.

1. Push to `main`, or open **Actions, Build Nox Vis, Run workflow**. It runs the unit tests and builds a signed release APK.
2. Open the finished run and download the **NoxVis-APK** artifact. Unzip it and install `NoxVis.apk`.

### Signing keys

The first run has no keys, so it generates them and uploads a **SECRETS-TO-COPY** artifact (kept for one day). Do this once:

1. Download **SECRETS-TO-COPY** and unzip it.
2. In the repo go to **Settings, Secrets and variables, Actions, New repository secret**.
3. Create `KS_PASS` with the contents of `KS_PASS.txt`, and `KEYSTORE_B64` with the contents of `KEYSTORE_B64.txt`.

Every later run reuses those keys, so new builds install over the old one. Until the secrets are saved, each run makes a new key and cannot update an earlier install. Keep a copy of both values somewhere safe, because an app can only be updated with the key it was first signed with.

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
