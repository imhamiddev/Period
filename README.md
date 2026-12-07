<p align="center">
  <img src="./assets/readme/01-hero.svg" alt="Luna: a calm period tracker for Android with a Persian right-to-left interface, a Jalali calendar and a kinder heads-up for two" width="100%">
</p>

<p align="center">
  <a href="../../releases/latest"><img alt="release" src="https://img.shields.io/github/v/release/imhamiddev/Period?color=E5486B&label=release&labelColor=171717"></a>
  <a href="../../actions/workflows/build.yml"><img alt="Build" src="https://img.shields.io/github/actions/workflow/status/imhamiddev/Period/build.yml?branch=main&labelColor=171717"></a>
  <img alt="Android 8+" src="https://img.shields.io/badge/Android-8%2B-E5486B?labelColor=171717">
  <img alt="Kotlin, Jetpack Compose" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-E5486B?labelColor=171717">
</p>

<p align="center">
  <a href="../../releases/latest"><b>Download the latest release</b></a> ·
  <a href="../../issues">Report an issue</a> ·
  <a href="SECURITY.md">Security</a>
</p>

<p align="center">
  <img src="./assets/readme/02-overview.svg" alt="At a glance: Luna is a period tracker with a Persian right-to-left UI and a Jalali calendar, for anyone tracking a cycle and the person who wants to know when to care. It gives your companion a gentle heads-up and includes a shared 3D home for two. Requires Android 8 (API 26) or newer." width="100%">
</p>

<p align="center">
  <img src="./assets/readme/03-features.svg" alt="Features: predictions (weighted cycle length, ovulation estimate, fertile window and PMS window), colour calendar, daily log (flow, symptoms, moods, protection, notes, weight, temperature, water), trackers and charts (weight, BMI, temperature, water intake, cycle history), companion linking with a secure code, quick messages deleted after 7 days, a phase-aware app icon, and fingerprint or face app lock" width="100%">
</p>

<p align="center">
  <img src="./assets/readme/04-house.svg" alt="Our Home: a shared 3D game for two with over 1,800 items in 24 categories and 12 room types. Buy and build land and rooms, merge rooms or plots, shop with sections and search, and both of you see the layout at the same time" width="100%">
</p>

<p align="center">
  <img src="./assets/readme/05-privacy.svg" alt="Privacy: your companion only sees what you have chosen to share; medications, notes, birth date and phone number always stay private; you can delete your account from inside the app" width="100%">
</p>

<p align="center">To report a security issue, see <a href="SECURITY.md">SECURITY.md</a>.</p>

<p align="center">
  <img src="./assets/readme/06-install.svg" alt="Install in three steps: download luna-*.apk from Releases, allow installing from this source if your phone asks, then open the app, sign up and finish the 7 quick setup steps" width="100%">
</p>

<p align="center"><a href="../../releases/latest"><b>Go to Releases</b></a></p>

> [!TIP]
> The app checks this repository for new versions and installs them from inside the app. Every APK ships with a `.sha256` file so you can verify your download.

## For developers

Luna is written in Kotlin with Jetpack Compose, and its backend is Supabase.

```bash
gradle :app:testDebugUnitTest      # run the tests
gradle :app:assembleDebug          # build the debug APK
```

- **Database:** in Supabase → SQL Editor, run `supabase/schema.sql`, then `supabase/migrations_*.sql` in numeric order (all of them are safe to re-run).
- **Connection setup:** copy `supabase.properties.example` to `supabase.properties` and fill it in.
- **Releasing:** push a `vX.Y.Z` tag; GitHub Actions runs the tests, builds a signed APK and publishes it with a `.sha256` file.

<details>
<summary>Project structure and the Our Home item catalogue</summary>

| Path | Contents |
|---|---|
| `app/` | The Android app (UI, cycle engine, data, notifications, updates) |
| `prismal/` | Glass-effect library (with its own licence) |
| `supabase/` | Database schema and migrations, plus scripts that build the item catalogue |
| `tools/` | Tools for fetching and rendering 3D models |

The item catalogue is generated from `supabase/house_models.py` and `supabase/house_catalog_base.json`:

```bash
python3 supabase/gen_house_catalog.py && python3 supabase/gen_house_sql.py
```

Model images are rendered with `tools/render_sprites.py` (fast render) or `tools/render_blender.py` (Cycles render).

</details>

## Credits

- The cycle engine is based on the [Bloomery](https://github.com/krugerhomeassistant/Bloomery) model.
- 3D furniture models for Our Home come from [Kenney](https://kenney.nl) (CC0).
- Glass effect: the `prismal` library (see the `prismal/` folder and its licence).
- Font in the app: Vazirmatn.

<p align="center">
  <img src="./assets/readme/07-footer.svg" alt="Luna, made by ImHamidDev" width="100%">
</p>
