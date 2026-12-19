# ساعتِ صفر

## از اولین Push تا نصب روی گوشی

۱. پوشهٔ پروژه را با فایل‌های مخفی آن در مخزن GitHub قرار دهید. در بخش **Settings → Actions → General** اجرای Actions باید فعال باشد. پروژه از ابتدا به کلید انتشار یا حساب Play نیاز ندارد.

اگر مخزن روی رایانه از قبل به GitHub متصل است، در GitHub Desktop ابتدا فهرست تغییرات را کنترل کنید، همهٔ سورس و پوشهٔ .github و Wrapper را با هم commit کنید و سپس Publish branch یا Push origin را بزنید. پوشهٔ محلی .tools و خروجی‌های build نباید به Git بروند.

۲. پس از اولین push، از **Actions → Android CI** اجرای متناظر با شناسهٔ commit را باز کنید. منتظر موفقیت **apk** و **checks** بمانید. در push عادی آزمون شبیه‌ساز اجرا نمی‌شود. برای آن **Run workflow** یا pull request به کار ببرید.

۳. در پایین همان صفحه، بخش **Artifacts**، بستهٔ `mafia-debug-xxxxxxxx` را طی ۱۴ روز بگیرید. اگر ZIP بود آن را استخراج کنید و `app-debug.apk` یکسان را روی تمام گوشی‌ها کپی کنید. اگر بررسی‌ها قرمز شده‌اند، فایل صرفاً برای عیب‌یابی است.

۴. در فایل‌منیجر اندروید APK را باز کنید. فقط برای منبع مورد اعتماد مجوز نصب را فعال کنید و پس از نصب آن را برگردانید. کلید موقت runner ممکن است عوض شود. در این حالت نصب روی نسخهٔ قبلی رد می‌شود. پاک کردن نسخهٔ debug دادهٔ بازی را از بین می‌برد. برای به‌روزرسانی‌های مکرر از [مسیر مستقل QA](docs/release.md) استفاده کنید.

۵. روی یک گوشی نقطهٔ اتصال را روشن کنید. در بازی «ساخت اتاق» و روی بقیه، پس از اتصال وای‌فای، «پیوستن به اتاق» را بزنید. [راهنمای تصویری](docs/play.md) را ببینید.

## ساخت توسعه‌دهنده

پوشهٔ دارای settings.gradle.kts را در Android Studio با پشتیبانی از AGP 9.1.1 باز کنید. در SDK Manager بسته‌های `platforms;android-37.0`، `build-tools;36.0.0` و platform-tools را نصب کنید. ANDROID_HOME یا sdk.dir محلی باید به SDK اشاره کند. در ویندوز از `.\gradlew.bat` به جای `./gradlew` استفاده کنید.

```sh
./gradlew --no-daemon :game:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest
python scripts/check_audio.py
```

خروجی محلی در `app/build/outputs/apk/debug/app-debug.apk` است. شناسه‌های بسته به‌ترتیب `ir.saate.sefr.debug`، `ir.saate.sefr.qa` و `ir.saate.sefr` هستند. نام نهایی فروشگاه را پیش از اولین عرضه قطعی کنید.

| بخش | نسخه |
|---|---|
| JDK | 17، محلی Corretto 17.0.21.1 و CI توزیع Temurin از خط 17 |
| Gradle / AGP | 9.3.1 / 9.1.1 |
| Kotlin، افزونهٔ Compose و serialization | 2.3.10 |
| Compose BOM / UI / Material 3 | 2026.02.01 / 1.10.4 / 1.4.0 |
| KSP / Room / Navigation | 2.3.6 / 2.8.4 / 2.9.7 |
| Android | min 26، compile و target برابر 37، Build Tools 36.0.0 |

[سازگاری AGP](https://developer.android.com/build/releases/agp-9-1-0-release-notes) · [نسخه‌های Kotlin](https://kotlinlang.org/docs/releases.html) · [نگاشت Compose](https://developer.android.com/develop/ui/compose/bom/bom-mapping) · [هش‌های Gradle](https://gradle.org/release-checksums/)

## پرونده‌های پروژه

- [قواعد بازی و رفع اشکال](docs/play.md)
- [شبکه، بازیابی و مرزهای محرمانگی](docs/protocol.md)
- [آزمون چندگوشی و وضعیت اجرا](docs/tests.md)
- [دارایی‌ها و مجوزها](docs/assets.md)
- [امضا و انتشار](docs/release.md)
- [تصاویر تست با دادهٔ ساختگی](docs/gallery/)

موتور و پروتکل در game مستقل از Android هستند. app رابط Compose، نقش ViewModel، جریان StateFlow، سرویس، Room، راوی و شبکهٔ اندروید را پیاده می‌کند. بازی اینترنتی، حساب، چت، میزبانی ابری، انتقال خودکار میزبان و خرید ندارد. این نسخه را پیش از استفادهٔ جدی با سخت‌افزار گروه خود امتحان کنید.
