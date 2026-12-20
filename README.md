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

## AI providers and API keys

Nox Vis logs most foods from its offline database. An AI key is used for foods it does not know, for photo logging, for editing an entry by voice and for "Ask AI about my week". You can add more than one key. If one fails or runs out, the app moves to the next in your order.

### Add a key in the app

1. Get a key from one of the providers below and copy it.
2. In Nox Vis, open **Settings, AI providers**.
3. Paste the key into that provider's card and press **Save and check**. The app picks a working model by itself, tells you if the key works and saves it.
4. Optional: set the order of providers. The first one is tried first.

Photo logging needs a provider that can read images: Gemini, OpenAI or Claude. Groq works for text.

### Where to get a key

Sign in, create a key, copy it right away (most sites show it only once) and never share it or post it online.

| Provider | Create a key here | Notes |
|---|---|---|
| Gemini (Google) | [aistudio.google.com/apikey](https://aistudio.google.com/apikey) | Sign in with a Google account in Google AI Studio and create an API key. A good first choice. |
| Groq | [console.groq.com/keys](https://console.groq.com/keys) | Sign up, press **Create API Key**, give it a name. The free plan needs no payment card. Text only. |
| OpenAI | [platform.openai.com/api-keys](https://platform.openai.com/api-keys) | A ChatGPT subscription does not include API access. The API is billed separately and usually needs credit added. |
| Mistral | [console.mistral.ai](https://console.mistral.ai) | Sign in, open **API keys** in the console and press **Create new key**. Mistral's quickstart says to set up payment information before creating a key. Reads photos too. |
| OpenRouter | [openrouter.ai/keys](https://openrouter.ai/keys) | Sign up, press **Create Key**. One key reaches many models, including some with a `:free` ending, which the app prefers when your account has no credit. Text only. |
| Claude (Anthropic) | [platform.claude.com/settings/keys](https://platform.claude.com/settings/keys) | In the Claude Console, go to **Settings, API keys** and press **Create key**. The API is billed separately. |

Free limits, prices and sign-up rules change, so check each provider's page for the current terms.

### Local model (optional)

Any OpenAI-compatible server on your network also works. Choose **Local LLM** in the same screen and enter its URL and model name.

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
