# Luna (Period)

Minimal period / PMS tracker for Android. Her logs the cycle; her partner gets gentle notifications before PMS and period, and whenever she records her mood.

- Cycle engine: Kotlin port of the [Bloomery](https://github.com/krugerhomeassistant/Bloomery) model (weighted cycle length, luteal-based ovulation, fertile window) + a PMS window.
- Backend: Supabase (email + password, RLS, pairing by code with approval).
- Updates: the app checks the latest GitHub Release and installs it in-app.

## Setup
1. Supabase → SQL Editor → run `supabase/schema.sql`, then each `supabase/migrations_00N_*.sql` in order (`migrations_005_security.sql` must be applied **before** releasing the app version that uses `request_pair_v2`). Authentication → Providers → Email → disable "Confirm email".
2. Create `supabase.properties` from `supabase.properties.example` and commit it (it holds only the public anon key; Row Level Security protects the data).
3. Signing key (never commit it): in GitHub → Settings → Secrets and variables → Actions add
   - `KEYSTORE_BASE64`: `base64 -w0 luna.jks`
   - `KEYSTORE_PASSWORD` (and `KEY_ALIAS` / `KEY_PASSWORD` if they differ; the alias defaults to `luna` and the key password to the store password)

   Locally, export `KEYSTORE_FILE` (path to the `.jks`) and `KEYSTORE_PASSWORD`. Without them a release build falls back to the debug key.
4. Release: `git tag v1.0.0 && git push --tags` → GitHub Actions runs the unit tests, builds the signed APK and publishes it with a `.sha256` file; the in-app updater verifies the download against it. Tag builds fail on purpose when the signing secrets are missing.

## Security notes
- Tokens, the offline copy and the unsent-changes queue are encrypted on the phone (AES-GCM, Android Keystore). With the app lock on, screenshots and the Recents preview are blocked.
- Rate limits: the app throttles sign-in / sign-up / reset codes / messages on the phone (with growing lockouts after wrong passwords), and `migrations_011_rate_limits.sql` adds server-side limits on write-heavy tables. Passwords need at least 8 characters.
- Pairing codes are rate-limited on the server (8 tries / 10 min) and new accounts get 8-character codes.

## Security
See [SECURITY.md](SECURITY.md). Run `supabase/migrations_010_hardening.sql` (safe to re-run; the app does not depend on it).

## Tests
`gradle :app:testDebugUnitTest`


## Lunari redesign

Light theme only, one accent colour (magenta), Persian/RTL, Jalali calendar, Material icons (no emoji in the UI).

- Bottom bar: Home / Calendar / خونه‌مون / Tracker / Account.
- Home: cycle dial, phase carousel + phase pages, edit-period calendar.
- Calendar: every day filled with its phase colour (period, follicular, fertile, ovulation, luteal, PMS) with a face for the partner's mood of that day, legend, add log (flow, symptoms, moods, contraception, note, weight, temperature, water).
- Tracker: log counts, my cycles, weight / BMI / temperature / water charts. Her partner sees the Health tab too.
- Account: personal info, units, cycle settings, reminder, notifications, partner & messages, security (app lock, password), help.
- Sign up / sign in / password reset by e-mail code, 7-step setup.

Run `supabase/migrations_006_lunari.sql` before installing (it is safe to re-run). Visibility: flow, symptoms, moods, weight, temperature, water and height/weight are shared with her connected partner while sharing is on; medicines, notes, birth date and phone are only hers.

## خونه‌مون (our home)

A small 3D game for a connected pair: decorate the inside of a shared room with furniture bought with coins.
Both partners see the same room and can rearrange it at the same time (it refreshes every few seconds).

- **3D**: [Compose Canvas](https://threejs.org) r149 (MIT, bundled as `app/src/main/assets/house/three.min.js`) in a WebView. There are no model files: every piece is built from primitives in `house.js`, thumbnails are rendered by the same code.
- **Shop**: `assets/house/catalog.json` is the single source of items and prices. After changing it run `python3 supabase/gen_house_sql.py` (a unit test fails if the SQL and the catalog disagree).
- **Coins** (the shared pot; the server decides every amount, see `supabase/migrations_007_house.sql`): daily login 10 + 2 per streak day (max 14) and +50 every 7th day, daily log 6, message / quick reaction 2 (5 a day each). Shared missions of the day: both opened the app +12, both sent something +15, one logged and the other sent +20.
- **Setup**: run `supabase/migrations_007_house.sql` once in the SQL editor (safe to re-run). The room is only available once the two of you are connected.

## خانه‌ی ۳بعدی (Pastel Cozy Isometric Diorama)

طراحی اتاق در Spline ساخته شد («Period Cozy Room») و همان زبان بصری (دیوار صورتی/یاسی، کف چوبی، تریم کرم، آباژورهای گرم، فرش و وسایل نرم) به‌صورت نیتیو با Compose Canvas در `ui/HouseArt.kt` پیاده شده است.
Spline خروجی Kotlin ندارد و WebView قبلاً روی بعضی گوشی‌ها صفحه‌ی سفید می‌داد؛ برای همین رندر نیتیو مانده و فقط لایه‌ی طراحی عوض شد.
منطق سکه، فروشگاه، موجودی، چیدمان و ذخیره‌سازی (`HouseState`, `catalog.json`, Supabase) دست‌نخورده است.


## Messages
- Quick messages are sectioned (romantic, sad, spicy, fun, care, food). Mother / sister / friend connections only get the calm sections. There is no free-text message any more.
- Messages are deleted automatically after 7 days: run `supabase/migrations_009_message_retention.sql` once (safe to re-run). It purges on every insert and, when `pg_cron` is enabled, hourly; the app also ignores anything older than 7 days.
- Notifications (PMS, period, mood) are worded by who the receiver is to her: partner, mother ("your daughter…"), sister, friend, other.

## خونه‌مون v2.19.0

- دیوار بین اتاق‌های چسبیده کامل و بلنده؛ از «تنظیمات خونه» (دکمه‌ی چرخ‌دنده) می‌شه کوتاهش کرد.
- قیمت‌ها گرون‌تر شد (وسایل ×۳، اتاق ×۴، زمین ۴۰۰ + ۱۵۰ برای هر زمین). بعد از تغییر قیمت: `python3 supabase/gen_house_catalog.py && python3 supabase/gen_house_sql.py` و اجرای `supabase/migrations_015_house_merge.sql` در Supabase.
- ادغام چند اتاق یا چند زمین: از «ساخت‌وساز» → «یکی‌کردن با همسایه‌ها» (۳۰۰ سکه، جداکردن رایگان).
- مدل‌های سه‌بعدی CC0 (Kenney Furniture Kit): `python3 tools/render_sprites.py <پوشه‌ی glb>` عکس ایزومتریک می‌سازه (`assets/house/sprites`)؛ `HouseSprites.kt` ازشون به‌جای نقاشی قدیمی استفاده می‌کنه.

## v2.20.0

- **Manual merge**: خونه‌مون → ساخت → «انتخاب برای یکی‌کردن», then tap the rooms / plots that should become one space and press «یکی کن» (walls between picked neighbours, `merge_price` each) or «جدا کن» (free).
- Zoom buttons removed (pinch / double tap does it).
- Shop and bag: search bar, categories cut into sections (the `s` field of every catalog item, built by `gen_house_catalog.py`), cheapest first.
- ~320 new pieces drawn from real 3D models (CC0 Kenney kits: nature, cube pets, food, holiday, arcade, market, fantasy town, graveyard, survival) and ~40 old hand-drawn ones now use a model too. Models and sizes live in `supabase/house_models.py`; `tools/render_sprites.py <models dir>` renders them to `assets/house/sprites`.
- Run `supabase/migrations_015_house_merge.sql` again in Supabase (safe to re-run) so the new pieces have prices.
