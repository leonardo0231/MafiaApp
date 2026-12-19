# امضا و عرضه

هیچ‌کدام از مراحل ساخت محلی به کلید انتشار نیاز ندارند. این راهنما برای مالک مخزن است. ساخت workflow به معنی انتشار یا اجازهٔ ایجاد تگ نیست.

### پیش‌نیاز مالک

۱. در GitHub شاخهٔ main را با Ruleset محافظت کنید. تغییر workflow و فایل‌های Gradle باید بازبینی شود. برای تگ‌های v* فقط افراد مجاز امکان ایجاد داشته باشند. بازنویسی و حذف را ممنوع کنید. اجرای Actions را به کد مورد اعتماد و اکشن‌های ضروری محدود کنید.

۲. در Settings → Environments سه محیط مستقل release، qa و play-internal بسازید. پیش از افزودن secret، بازبین اجباری و منع تأیید توسط آغازگر را تنظیم کنید. برای release فقط تگ‌های نسخهٔ محافظت‌شده و برای دو محیط دیگر فقط main محافظت‌شده را مجاز کنید. اگر پلن مخزن از این حفاظت‌ها پشتیبانی نمی‌کند مسیر دارای کلید را فعال نکنید. در صورت امکان immutable releases را هم فعال کنید.

۳. شناسهٔ فعلی ir.saate.sefr را برای برنامهٔ خود تأیید کنید. در صورت تغییر، Gradle و کنترل نام در اسکریپت‌ها و مسیر API را هم به‌روزرسانی کنید. برای ساخت کلید می‌توانید از Generate Signed Bundle / APK در Android Studio استفاده کنید. در محل جدا از مخزن یک keystore خصوصی بسازید. رمز قوی و نسخهٔ پشتیبان رمز‌شده را در دو محل کنترل‌شده با دسترسی محدود نگه دارید. بازیابی روی محیط امن را امتحان کنید. کلید و رمز را در چت، commit، artifact، log یا فایل نمونه نگذارید.

۴. در محیط release چهار secret با نام‌های ANDROID_KEYSTORE_BASE64، ANDROID_KEYSTORE_PASSWORD، ANDROID_KEY_ALIAS و ANDROID_KEY_PASSWORD وارد کنید. Base64 فقط کدگذاری انتقال است. در محیط امن محتوای فایل را به Base64 تک‌خطی تبدیل و مستقیم در secret ذخیره کنید. خروجی را در کنسول اشتراکی چاپ نکنید. مقدار SHA-256 گواهی عمومی را از `keytool -list -v -keystore مسیر-کلید` بگیرید و در **Variable** محیط با نام CERT_SHA256 قرار دهید. فایل موقت runner در RUNNER_TEMP با سطح دسترسی محدود ایجاد و پس از امضا حذف می‌شود. کش job امضا خاموش است.

### نسخهٔ آزمایش تیم

برای qa چهار secret هم‌نام با مقادیر کاملاً مستقل و یک کلید ثابت مخصوص QA بگذارید. از Actions → QA → Run workflow فقط روی main محافظت‌شده اجرا کنید. خروجی mafia-qa برای شناسهٔ ir.saate.sefr.qa است. شمارهٔ بیلد از شمارندهٔ اجرای workflow می‌آید. کلید QA را با debug یا release مشترک نکنید.

### انتشار GitHub

پس از قبولی کنترل‌ها روی main، مالک نسخهٔ بالاتری با قالب vX.Y.Z انتخاب می‌کند. هر مؤلفه از صفر تا ۹۹۹ بدون صفر پیشرو است. نسخهٔ صفر کامل رد می‌شود. برای نمونه v1.2.3 نام 1.2.3 و کد 1002003 دارد. فرمول X×۱۰۰۰۰۰۰ + Y×۱۰۰۰ + Z در scripts/version.sh است. اگر Play قبلاً کد بالاتری داشته، تگ را متناسب انتخاب کنید.

مالک پس از بازبینی می‌تواند تگ محافظت‌شده را روی commit شاخهٔ اصلی منتشر کند یا اجرای دستی را با همان ref تگ انجام دهد. اجرای دستی از شاخه رد می‌شود. workflow تاریخچه و نسخه‌های موجود را بررسی می‌کند. سپس تست، lint دیباگ و انتشار و شبیه‌ساز را اجرا می‌کند. بعد از تأیید محیط، Gradle با signingConfig هر دو خروجی را امضا می‌کند. اسکریپت verify.sh امضای APK، امضای JAR، ساختار AAB، بسته، نسخه و گواهی را کنترل می‌کند. [bundletool 1.18.3](https://github.com/google/bundletool/releases/tag/1.18.3) با هش ثابت دریافت می‌شود.

فقط job آخر مجوز نوشتن دارد. پس از کنترل commit و checksum، دستور gh release create با تگ موجود، یادداشت تولیدی و sefr.apk، sefr.aab، SHA256SUMS و commit.txt اجرا می‌شود. خروجی موجود جایگزین نمی‌شود. برای کنترل دانلود در همان پوشه از `sha256sum -c SHA256SUMS` استفاده کنید. APK نصب مستقیم است و AAB برای توزیع از طریق فروشگاه است.

### فقط تست داخلی Play

۱. حساب توسعه‌دهنده را تکمیل و تأیید کنید. در Play Console برنامه، فهرست فروشگاه، مشخصات تماس، مخاطب، رده‌بندی، سیاست حریم خصوصی، Data safety و الزامات جاری حساب را تکمیل کنید. شناسهٔ نهایی بسته باید با برنامهٔ ساخته‌شده یکسان باشد. اولین AAB امضاشده و راه‌اندازی اولیهٔ مسیر آزمون را از کنسول انجام دهید. فهرست آزمایش‌کنندگان را تعیین کنید. از نسخهٔ بعدی با versionCode بالاتر برای API استفاده کنید.

۲. [Play App Signing](https://developer.android.com/studio/publish/app-signing) را تنظیم کنید. کلید آپلود اصالت بستهٔ ارسالی را اثبات می‌کند. Play ممکن است APKهای نصب‌شده را با کلید متفاوت امضا کند. در این حالت APK مستقیم GitHub روی نسخهٔ فروشگاهی با همان شناسه به‌روزرسانی نمی‌شود و برعکس. پیش از حذف، از پایان بازی مطمئن شوید.

۳. Android Publisher API را در پروژهٔ Google Cloud فعال کنید. یک service account فقط برای همان برنامه و مدیریت نسخه‌های آزمایشی مجاز کنید. مجوز production لازم نیست. [راهنمای API](https://developers.google.com/android-publisher/getting_started) و [بارگذاری AAB](https://developers.google.com/android-publisher/api-ref/rest/v3/edits.bundles/upload) را ببینید.

۴. برای احراز هویت کوتاه‌مدت، GitHub OIDC و Workload Identity Federation را با شرط repository_id، ref شاخهٔ main و محیط play-internal محدود کنید. روی حساب سرویس نقش مناسب Workload Identity User را برای همان هویت بدهید. WIF_PROVIDER، PLAY_SERVICE_ACCOUNT و CERT_SHA256 گواهی آپلود را به‌صورت Variable محیط ثبت کنید. هیچ JSON بلندمدتی در این مسیر لازم نیست.

۵. فقط هنگام نیاز متغیر مخزن ENABLE_PLAY_INTERNAL را برابر true بگذارید. از Actions → Play Internal → Run workflow روی main تگ تأییدشده را بدهید. پس از تأیید محیط، همان فایل انتشار بدون ساخت دوباره گرفته می‌شود. تگ، commit، checksum، امضا و نسخه کنترل می‌شوند. مقصد API فقط tracks/internal است. اگر کنسول هنوز در حالت draft است، راه‌اندازی اولیه را کامل کنید. در پایان وضعیت را در کنسول و روی دستگاه آزمایش‌کننده بررسی کنید. انتشار عمومی خودکار تعریف نشده است.

### منابع پیکربندی

[checkout](https://github.com/actions/checkout) · [setup-java](https://github.com/actions/setup-java) · [setup-gradle](https://github.com/gradle/actions/tree/main/setup-gradle) · [بارگذاری artifact](https://github.com/actions/upload-artifact) · [گرفتن artifact](https://github.com/actions/download-artifact) · [هویت کوتاه‌مدت](https://github.com/google-github-actions/auth) · [محیط‌های محافظت‌شده](https://docs.github.com/actions/deployment/targeting-different-environments/managing-environments-for-deployment)
