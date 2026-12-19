<div dir="rtl">

# امضا و انتشار ساعتِ صفر

[صفحهٔ اصلی](../README.md) · [توسعه](development.md) · [گواهی](security.md)

این راهنما برای نگهدارندهٔ مخزن است. برای نصب برنامه به [راهنمای کاربر](../README.md) و برای کنترل گواهی به [اصالت برنامه](security.md) رجوع کنید.

| خروجی | شناسه | کاربرد |
|---|---|---|
| Debug | `ir.saate.sefr.debug` | آزمایش هر commit با کلید موقت |
| QA | `ir.saate.sefr.qa` | آزمون تیمی با کلید مستقل |
| Release | `ir.saate.sefr` | APK برای نصب مستقیم و AAB برای توزیع فروشگاهی |

## امضا روی ویندوز مالک

گیت‌هاب میزبان کد، آزمون‌ها و فایل‌های انتشار است. کلید خصوصی اندروید در اختیار حساب ویندوز مالک می‌ماند. امضای commit در Git و امضای بستهٔ اندروید دو کنترل جداگانه‌اند.

### نگهداری و بازیابی کلید

در پوشهٔ خصوصی `%LOCALAPPDATA%\Saat-e-Sefr\Signing\ir.saate.sefr` فایل `release.p12` کلید رمزدار، `password.dpapi` رمز محافظت‌شده با حساب ویندوز و `release.cer` گواهی عمومی است. نام مستعار کلید `sefr-release` است. فقط گواهی عمومی قابلیت اشتراک دارد. دسترسی به همان حساب کاربری می‌تواند دسترسی به کلید را نیز فراهم کند.

**پیش از تعویض ویندوز یا حذف حساب، نسخهٔ پشتیبان مستقل بگیرید.** کپی کردن فایل DPAPI به رایانه‌ای دیگر به‌تنهایی راه بازیابی نیست. در PowerShell 7 با JDK 17، یک حافظهٔ جداگانه و رمزگذاری‌شده انتخاب کنید. مسیر مقصد باید جدید باشد. دستور زیر رمز فعلی را نمایش نمی‌دهد. رمز مستقل مقصد را هنگام درخواست خود keytool وارد کنید و در مدیر رمز جداگانه نگه دارید.

<div dir="ltr">

```powershell
$dir = Join-Path $env:LOCALAPPDATA 'Saat-e-Sefr\Signing\ir.saate.sefr'
$backup = Read-Host 'New absolute .p12 path on encrypted removable storage'
if (!( [IO.Path]::IsPathFullyQualified($backup)) -or (Test-Path $backup)) { throw 'Choose a new absolute path' }
$secure = Get-Content "$dir\password.dpapi" -Raw | ConvertTo-SecureString
try {
    $env:SEFR_SOURCE = [Net.NetworkCredential]::new('', $secure).Password
    keytool -importkeystore -srckeystore "$dir\release.p12" -srcstoretype PKCS12 -srcstorepass:env SEFR_SOURCE -srcalias sefr-release -destkeystore $backup -deststoretype PKCS12
    if ($LASTEXITCODE) { throw 'Backup failed' }
} finally {
    Remove-Item Env:SEFR_SOURCE -ErrorAction SilentlyContinue
    $secure.Dispose()
}
keytool -list -v -keystore $backup -alias sefr-release
```

</div>

وجود `PrivateKeyEntry` و یکسان بودن اثرانگشت SHA-256 با [گواهی پروژه](security.md) را کنترل کنید. در دستگاه امن دیگری، بازیابی و امضای یک خروجی آزمایشی را بررسی کنید. پس از بازیابی فایل پشتیبان در مسیر جدید و محدود به حساب مالک، آن را با نام `release.p12` قرار دهید و رمز مقصد را با دستور زیر به حساب جدید متصل کنید. هیچ فایل موجودی را بازنویسی نکنید.

<div dir="ltr">

```powershell
$dir = Join-Path $env:LOCALAPPDATA 'Saat-e-Sefr\Signing\ir.saate.sefr'
Read-Host 'Restored keystore password' -AsSecureString | ConvertFrom-SecureString |
    Out-File "$dir\password.dpapi" -NoClobber -NoNewline -Encoding ascii
```

</div>

### ساخت و کنترل نسخهٔ مستقیم

۱. تغییرات را در شاخهٔ اصلی بازبینی کنید. شماره‌ای بزرگ‌تر از نسخه‌های منتشرشده انتخاب و تگ آن را در **Settings → Rules → Rulesets** در برابر تغییر و حذف محافظت کنید. ایجاد تگ را به مسئول انتشار محدود کنید. شمارهٔ نسخه فقط از [اسکریپت نسخه](../scripts/version.sh) می‌آید. برای `v0.1.0` نام نسخه `0.1.0` و کد آن `1000` است.

۲. پس از موفقیت CI، روی commit تأییدشدهٔ شاخهٔ اصلی یک تگ توضیح‌دار با عنوان دقیق زیر بسازید. مثال مربوط به **نسخهٔ بعدی** است. هرگز تگ منتشرشده را جابه‌جا نکنید.

<div dir="ltr">

```powershell
$tag = 'v0.1.1'
git tag -a $tag -m "Android $tag (local signing)"
git push origin "refs/tags/$tag"
```

</div>

۳. در **Actions → Android Release** تطابق SHA، موفقیت `trusted`، آزمون‌های واحد، lint هر دو نوع ساخت، شبیه‌ساز و `local-handoff` را بررسی کنید. این روش بدون درخواست کلید از GitHub پایان می‌یابد. دو مرحلهٔ امضا و انتشار ابری باید skipped باشند. در صورت خطا انتشار را متوقف کنید.

۴. در همان commit تمیز، پس از آماده‌سازی [ابزار توسعه](development.md) و وابستگی‌های Gradle، از PowerShell 7، Git for Windows، متغیر ANDROID_HOME و [bundletool 1.18.3](https://github.com/google/bundletool/releases/tag/1.18.3) استفاده کنید. اسکریپت را پیش از دادن دسترسی کلید به آن و Gradle بازبینی کنید.

<div dir="ltr">

```powershell
.\scripts\sign-local.ps1 -Tag $tag -Bundletool 'C:\Tools\bundletool-all-1.18.3.jar'
```

</div>

۵. اسکریپت در حالت آفلاین امضا، بسته، نسخه، گواهی، ساختار AAB و تطابق HEAD با تگ را می‌سنجد. پس از خروج موفق، از `build/delivery/<tag>/` فقط چهار فایل `sefr.apk`، `sefr.aab`، `SHA256SUMS` و `commit.txt` را به پیش‌نویس GitHub Release همان تگ بیفزایید. تغییرات، حداقل اندروید و محدودیت‌ها را ثبت و هش فایل‌های بارگذاری‌شده را مقایسه کنید. پس از انتشار، APK را دوباره دانلود و امضا را کنترل کنید.

## امضا در GitHub Actions (اختیاری)

این روش فقط برای تگ‌هایی است که عنوان مخصوص امضای محلی را ندارند. انتقال کلید به گیت‌هاب تصمیم جداگانهٔ مالک است. برای به‌روزرسانی همان برنامه، گواهی باید با نسخهٔ اصلی سازگار باشد.

### پیش‌نیاز مالک

۱. در GitHub شاخهٔ main را با Ruleset محافظت کنید. تغییر workflow و فایل‌های Gradle باید بازبینی شود. برای تگ‌های v* فقط افراد مجاز امکان ایجاد داشته باشند. بازنویسی و حذف را ممنوع کنید. اجرای Actions را به کد مورد اعتماد و اکشن‌های ضروری محدود کنید.

۲. در Settings → Environments سه محیط مستقل release، qa و play-internal بسازید. پیش از افزودن secret، بازبین اجباری و منع تأیید توسط آغازگر را تنظیم کنید. برای release فقط تگ‌های نسخهٔ محافظت‌شده و برای دو محیط دیگر فقط main محافظت‌شده را مجاز کنید. اگر پلن مخزن از این حفاظت‌ها پشتیبانی نمی‌کند مسیر دارای کلید را فعال نکنید. در صورت امکان immutable releases را هم فعال کنید.

۳. قبل از تنظیم محیط، نسخهٔ پشتیبان و امکان بازیابی کلید را کنترل کنید. برای این برنامه کلید جایگزین نسازید.

۴. در محیط release چهار secret با نام‌های ANDROID_KEYSTORE_BASE64، ANDROID_KEYSTORE_PASSWORD، ANDROID_KEY_ALIAS و ANDROID_KEY_PASSWORD وارد کنید. Base64 فقط کدگذاری انتقال است. در محیط امن محتوای فایل را به Base64 تک‌خطی تبدیل و مستقیم در secret ذخیره کنید. خروجی را در کنسول اشتراکی چاپ نکنید. مقدار SHA-256 گواهی عمومی را از `keytool -list -v -keystore مسیر-کلید` بگیرید و در **Variable** محیط با نام CERT_SHA256 قرار دهید. فایل موقت runner در RUNNER_TEMP با سطح دسترسی محدود ایجاد و پس از امضا حذف می‌شود. کش job امضا خاموش است.

### نسخهٔ آزمایش تیم

برای qa چهار secret هم‌نام با مقادیر کاملاً مستقل و یک کلید ثابت مخصوص QA بگذارید. از Actions → QA → Run workflow فقط روی main محافظت‌شده اجرا کنید. خروجی mafia-qa برای شناسهٔ ir.saate.sefr.qa است. شمارهٔ بیلد از شمارندهٔ اجرای workflow می‌آید. کلید QA را با debug یا release مشترک نکنید.

### انتشار GitHub

پس از قبولی کنترل‌ها روی main، مالک نسخهٔ بالاتری با قالب vX.Y.Z انتخاب می‌کند. هر مؤلفه از صفر تا ۹۹۹ بدون صفر پیشرو است. نسخهٔ صفر کامل رد می‌شود. برای نمونه v1.2.3 نام 1.2.3 و کد 1002003 دارد. فرمول X×۱۰۰۰۰۰۰ + Y×۱۰۰۰ + Z در scripts/version.sh است. اگر Play قبلاً کد بالاتری داشته، تگ را متناسب انتخاب کنید.

مالک پس از بازبینی می‌تواند تگ محافظت‌شده را روی commit شاخهٔ اصلی منتشر کند یا اجرای دستی را با همان ref تگ انجام دهد. اجرای دستی از شاخه رد می‌شود. workflow تاریخچه و نسخه‌های موجود را بررسی می‌کند. سپس تست، lint دیباگ و انتشار و شبیه‌ساز را اجرا می‌کند. بعد از تأیید محیط، Gradle با signingConfig هر دو خروجی را امضا می‌کند. اسکریپت verify.sh امضای APK، امضای JAR، ساختار AAB، بسته، نسخه و گواهی را کنترل می‌کند. [bundletool 1.18.3](https://github.com/google/bundletool/releases/tag/1.18.3) با هش ثابت دریافت می‌شود.

فقط job آخر مجوز نوشتن دارد. پس از کنترل commit و checksum، دستور gh release create با تگ موجود، یادداشت تولیدی و sefr.apk، sefr.aab، SHA256SUMS و commit.txt اجرا می‌شود. خروجی موجود جایگزین نمی‌شود. برای کنترل دانلود در همان پوشه از `sha256sum -c SHA256SUMS` استفاده کنید. APK نصب مستقیم است و AAB برای توزیع از طریق فروشگاه است.

## توزیع برای آزمایش‌کنندگان داخلی Google Play

۱. حساب توسعه‌دهنده را تکمیل و تأیید کنید. در Play Console برنامه، فهرست فروشگاه، مشخصات تماس، مخاطب، رده‌بندی، سیاست حریم خصوصی، Data safety و الزامات جاری حساب را تکمیل کنید. شناسهٔ نهایی بسته باید با برنامهٔ ساخته‌شده یکسان باشد. اولین AAB امضاشده و راه‌اندازی اولیهٔ مسیر آزمون را از کنسول انجام دهید. فهرست آزمایش‌کنندگان را تعیین کنید. از نسخهٔ بعدی با versionCode بالاتر برای API استفاده کنید.

۲. [Play App Signing](https://developer.android.com/studio/publish/app-signing) را تنظیم کنید. کلید آپلود اصالت بستهٔ ارسالی را اثبات می‌کند. Play ممکن است APKهای نصب‌شده را با کلید متفاوت امضا کند. در این حالت APK مستقیم GitHub روی نسخهٔ فروشگاهی با همان شناسه به‌روزرسانی نمی‌شود و برعکس. پیش از حذف، از پایان بازی مطمئن شوید.

۳. Android Publisher API را در پروژهٔ Google Cloud فعال کنید. یک service account فقط برای همان برنامه و مدیریت نسخه‌های آزمایشی مجاز کنید. مجوز production لازم نیست. [راهنمای API](https://developers.google.com/android-publisher/getting_started) و [بارگذاری AAB](https://developers.google.com/android-publisher/api-ref/rest/v3/edits.bundles/upload) را ببینید.

۴. برای احراز هویت کوتاه‌مدت، GitHub OIDC و Workload Identity Federation را با شرط repository_id، ref شاخهٔ main و محیط play-internal محدود کنید. روی حساب سرویس نقش مناسب Workload Identity User را برای همان هویت بدهید. WIF_PROVIDER، PLAY_SERVICE_ACCOUNT و CERT_SHA256 گواهی آپلود را به‌صورت Variable محیط ثبت کنید. هیچ JSON بلندمدتی در این مسیر لازم نیست.

۵. فقط هنگام نیاز متغیر مخزن ENABLE_PLAY_INTERNAL را برابر true بگذارید. از Actions → Play Internal → Run workflow روی main تگ تأییدشده را بدهید. پس از تأیید محیط، همان فایل انتشار بدون ساخت دوباره گرفته می‌شود. تگ، commit، checksum، امضا و نسخه کنترل می‌شوند. مقصد API فقط tracks/internal است. اگر کنسول هنوز در حالت draft است، راه‌اندازی اولیه را کامل کنید. در پایان وضعیت را در کنسول و روی دستگاه آزمایش‌کننده بررسی کنید. انتشار عمومی خودکار تعریف نشده است.

### منابع پیکربندی

[checkout](https://github.com/actions/checkout) · [setup-java](https://github.com/actions/setup-java) · [setup-gradle](https://github.com/gradle/actions/tree/main/setup-gradle) · [بارگذاری artifact](https://github.com/actions/upload-artifact) · [گرفتن artifact](https://github.com/actions/download-artifact) · [هویت کوتاه‌مدت](https://github.com/google-github-actions/auth) · [محیط‌های محافظت‌شده](https://docs.github.com/actions/deployment/targeting-different-environments/managing-environments-for-deployment)

</div>
