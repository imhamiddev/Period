<p align="center">
  <img src="./assets/readme/01-hero.svg" alt="لونا (Luna): ردیاب ساده و آرام چرخه‌ی پریود برای اندروید، با رابط فارسی راست‌به‌چپ و تقویم شمسی" width="100%">
</p>

<p align="center">
  <a href="../../releases/latest"><img alt="آخرین نسخه" src="https://img.shields.io/github/v/release/imhamiddev/Period?color=FF7A1A&label=%D9%86%D8%B3%D8%AE%D9%87&labelColor=171717"></a>
  <a href="../../actions/workflows/build.yml"><img alt="Build" src="https://img.shields.io/github/actions/workflow/status/imhamiddev/Period/build.yml?branch=main&labelColor=171717"></a>
  <img alt="Android 8+" src="https://img.shields.io/badge/Android-8%2B-FF7A1A?labelColor=171717">
  <img alt="Kotlin, Jetpack Compose" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-FF7A1A?labelColor=171717">
</p>

<p align="center">
  <a href="../../releases/latest"><b>دانلود آخرین نسخه</b></a> ·
  <a href="../../issues">گزارش مشکل</a> ·
  <a href="SECURITY.md">امنیت</a>
</p>

<p align="center">
  <img src="./assets/readme/02-overview.svg" alt="در یک نگاه: لونا یه برنامه‌ی ردیابی چرخه‌ی پریود با رابط فارسی راست‌به‌چپ و تقویم شمسیه؛ برای کسی که چرخه‌اش رو ثبت می‌کنه و کسی که می‌خواد بدونه کی مراقبش باشه. اعلان مهربون برای همراه و یه خونه‌ی ۳بعدی مشترک برای دو نفر داره. اندروید ۸ (API 26) یا بالاتر." width="100%">
</p>

<p align="center">
  <img src="./assets/readme/03-features.svg" alt="امکانات: چرخه و پیش‌بینی (طول چرخه‌ی وزنی، تخمین تخمک‌گذاری، بازه‌ی باروری و PMS)، تقویم رنگی، ثبت روزانه (جریان، علائم، حالات، پیشگیری، یادداشت، وزن، دما و آب)، ردیاب و نمودار (وزن، BMI، دما، آب مصرفی و تاریخچه‌ی چرخه‌ها)، همراه با اتصال امن با کد، پیام‌های سریع که بعد از ۷ روز پاک می‌شن، آیکن همراه فاز و قفل برنامه با اثر انگشت یا چهره" width="100%">
</p>

<p align="center">
  <img src="./assets/readme/04-house.svg" alt="خونه‌مون: بازی ۳بعدی مشترک برای دو نفر با بیش از ۱۸۰۰ وسیله در ۲۴ دسته و ۱۲ نوع اتاق؛ زمین و اتاق بخرید و بسازید و با هم یکی کنید، فروشگاه با بخش‌بندی و جستجو، و چیدمان هم‌زمان برای هر دو نفر" width="100%">
</p>

<p align="center">
  <img src="./assets/readme/05-privacy.svg" alt="حریم خصوصی: به همراه فقط چیزی نشون داده می‌شه که اشتراک‌گذاری‌ش روشنه؛ داروها، یادداشت‌ها، تاریخ تولد و تلفن همیشه خصوصی‌ان؛ حساب رو می‌شه از داخل برنامه حذف کرد" width="100%">
</p>

<p align="center">برای گزارش مشکل امنیتی: <a href="SECURITY.md">SECURITY.md</a></p>

<p align="center">
  <img src="./assets/readme/06-install.svg" alt="نصب در سه قدم: فایل luna-*.apk رو از Releases دانلود کن، نصب از این منبع رو اجازه بده، برنامه رو باز کن و ثبت‌نام کن" width="100%">
</p>

<p align="center"><a href="../../releases/latest"><b>رفتن به صفحه‌ی Releases</b></a></p>

> [!TIP]
> برنامه خودش آخرین نسخه رو از همین‌جا چک می‌کنه و داخل خود برنامه نصب می‌کنه. کنار هر APK یه فایل `.sha256` هم هست تا درستی دانلود رو بسنجی.

## برای توسعه‌دهنده‌ها

برنامه با Kotlin و Jetpack Compose نوشته شده و بک‌اند اون Supabase هست.

```bash
gradle :app:testDebugUnitTest      # تست‌ها
gradle :app:assembleDebug          # ساخت نسخه‌ی دیباگ
```

- **دیتابیس:** در Supabase → SQL Editor فایل `supabase/schema.sql` و بعد `supabase/migrations_*.sql` رو به‌ترتیب شماره اجرا کن (همه قابل اجرای دوباره‌ان).
- **تنظیم اتصال:** فایل `supabase.properties.example` رو به `supabase.properties` کپی و پر کن.
- **انتشار:** تگ `vX.Y.Z` بزن؛ GitHub Actions تست‌ها رو اجرا می‌کنه، APK امضاشده رو می‌سازه و با فایل `.sha256` منتشر می‌کنه.

<details>
<summary>ساختار پروژه و فروشگاه خونه‌مون</summary>

| مسیر | محتوا |
|---|---|
| `app/` | برنامه‌ی اندروید (رابط، موتور چرخه، داده، اعلان‌ها، به‌روزرسانی) |
| `prismal/` | کتابخانه‌ی افکت شیشه‌ای (با مجوز خودش) |
| `supabase/` | شِما و مایگریشن‌های دیتابیس، و اسکریپت‌های ساخت فهرست وسیله‌ها |
| `tools/` | ابزارهای دریافت و رندر مدل‌های سه‌بعدی |

فهرست وسیله‌ها از `supabase/house_models.py` و `supabase/house_catalog_base.json` ساخته می‌شه:

```bash
python3 supabase/gen_house_catalog.py && python3 supabase/gen_house_sql.py
```

تصویر مدل‌های سه‌بعدی با `tools/render_sprites.py` (رندر سریع) یا `tools/render_blender.py` (رندر Cycles) ساخته می‌شه.

</details>

## منابع و سپاس

- موتور چرخه بر پایه‌ی مدل [Bloomery](https://github.com/krugerhomeassistant/Bloomery).
- مدل‌های سه‌بعدی وسایل خونه از [Kenney](https://kenney.nl) (CC0).
- افکت شیشه‌ای: کتابخانه‌ی `prismal` (پوشه‌ی `prismal/` و مجوزش).
- فونت: وزیرمتن.

<p align="center">
  <img src="./assets/readme/07-footer.svg" alt="لونا، ساخته‌ی ImHamidDev" width="100%">
</p>
