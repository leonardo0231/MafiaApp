<div dir="rtl">

# راهنمای توسعه

[صفحهٔ اصلی](../README.md) · [آزمون‌ها](tests.md) · [امضا و انتشار](release.md)

## از اولین Push تا نصب بدون Android Studio

۱. پوشهٔ پروژه را همراه با `.github`، فایل‌های Wrapper و دو ماژول در گیت ثبت کنید. برای اجرای عادی به کلید انتشار و حساب Play نیاز ندارید. پوشهٔ ابزار محلی، خروجی‌ها و فایل‌های کلید را به مخزن نفرستید.

۲. پس از **Push origin** به بخش **Actions → Android CI** بروید. اجرای همان commit را انتخاب و موفقیت `apk` و `checks` را بررسی کنید. برای اجرای شبیه‌ساز روی همان شاخه **Run workflow** را بزنید.

۳. در حالت ورود به حساب GitHub از **Artifacts** فایل `mafia-debug-xxxxxxxx` را بگیرید. این بسته ۱۴ روز نگهداری می‌شود. اگر خروجی ZIP بود آن را استخراج و `app-debug.apk` را روی همهٔ گوشی‌ها نصب کنید.

۴. امضای Debug ممکن است بین اجراها تغییر کند. اگر نصب به‌عنوان به‌روزرسانی رد شد، ابتدا بازی را تمام کنید. حذف نسخهٔ قبلی اطلاعات همان برنامه را پاک می‌کند. برای آزمون‌های پیوسته [گزینهٔ QA](release.md) را ببینید.

## ساختار پروژه

| بخش | مسئولیت |
|---|---|
| [game](../game/src/main/kotlin/sefr/) | موتور مستقل از اندروید، زمان، فرمان‌ها، نمای مخصوص هر گیرنده و ارتباط TLS |
| [app](../app/src/main/java/ir/saate/sefr/) | رابط Compose، وضعیت ViewModel و StateFlow، شبکهٔ محلی، نگهداری اتاق در Room و راوی |
| [scripts](../scripts/) | آزمون صدا و دو شبیه‌ساز، محاسبهٔ نسخه، امضا و کنترل خروجی |
| [workflows](../.github/workflows/) | ساخت Debug، آزمایش دستگاه، QA، انتشار و مسیر اختیاری Play داخلی |

## ساخت و اجرا

پوشهٔ دارای settings.gradle.kts را در Android Studio با پشتیبانی از AGP 9.1.1 باز کنید. در SDK Manager بسته‌های `platforms;android-37.0`، `build-tools;36.0.0` و platform-tools را نصب کنید. ANDROID_HOME یا sdk.dir محلی باید به SDK اشاره کند. در ویندوز از `.\gradlew.bat` به جای `./gradlew` استفاده کنید.

<div dir="ltr">

```sh
./gradlew --no-daemon :game:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest
python scripts/check_audio.py
```

</div>

خروجی محلی در `app/build/outputs/apk/debug/app-debug.apk` است. شناسه‌های بسته به‌ترتیب `ir.saate.sefr.debug`، `ir.saate.sefr.qa` و `ir.saate.sefr` هستند. شناسهٔ نسخهٔ اصلی را برای حفظ مسیر به‌روزرسانی ثابت نگه دارید.

| بخش | نسخه |
|---|---|
| JDK | 17، محلی Corretto 17.0.21.1 و CI توزیع Temurin از خط 17 |
| Gradle / AGP | 9.3.1 / 9.1.1 |
| Kotlin، افزونهٔ Compose و serialization | 2.3.10 |
| Compose BOM / UI / Material 3 | 2026.02.01 / 1.10.4 / 1.4.0 |
| KSP / Room / Navigation | 2.3.6 / 2.8.4 / 2.9.7 |
| Android | min 26، compile و target برابر 37، Build Tools 36.0.0 |

[سازگاری AGP](https://developer.android.com/build/releases/agp-9-1-0-release-notes) · [نسخه‌های Kotlin](https://kotlinlang.org/docs/releases.html) · [نگاشت Compose](https://developer.android.com/develop/ui/compose/bom/bom-mapping) · [هش‌های Gradle](https://gradle.org/release-checksums/)

در اجرای اول برای دریافت SDK و وابستگی‌ها اینترنت لازم است. پس از نصب APK، بازی روی شبکهٔ محلی اجرا می‌شود. تست‌های دستگاه را روی شبیه‌ساز مجزا اجرا کنید، زیرا دادهٔ برنامهٔ تست پاک می‌شود.

## بررسی تغییرات

در هر push، ساخت و بررسی کیفیت مستقل‌اند. در pull request یا اجرای دستی **Android CI** شبیه‌ساز هم فعال می‌شود. گزارش‌های `test-lint` و `android-tests` را در Artifacts ببینید. فایل APK موجود در اجرای ناموفق برای عیب‌یابی است.

برای تغییرات قواعد، [آزمون میز هشت‌نفره](tests.md) و [راهنمای بازیکنان](play.md) را به‌روز کنید. هنگام تغییر پیام‌ها، [قرارداد ارتباط](protocol.md) و سازگاری نسخه را بررسی کنید. دستورهای امضا در [راهنمای نگهدارنده](release.md) آمده‌اند.

</div>
