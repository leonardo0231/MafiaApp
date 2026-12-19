<div dir="rtl">

# تصویر، صدا و مجوزهای استفاده

[صفحهٔ اصلی](../README.md) · [گالری](gallery/README.md) · [مجوز وزیرمتن](OFL.txt)

## هویت بصری

- پوستر و مه، نقش‌ها و مهر در Art.kt با Canvas اختصاصی این پروژه رسم می‌شوند. کلاه آیکون تطبیقی در drawable/hat.xml طراحی اختصاصی است. این طراحی‌ها و گفتار تولیدشده برای استفاده و توزیع همراه پروژه تهیه شده‌اند. هیچ تصویر یا صدای ضبط‌شدهٔ شخص ثالث همراه برنامه نیست.
- فایل‌های Regular، Bold و Black از [وزیرمتن](https://github.com/rastikerdar/vazirmatn/tree/master/fonts/ttf) با [SIL OFL 1.1](OFL.txt) در app/src/main/res/font قرار دارند. متن مجوز نیز در assets است.
- [جلد راهنما](cover.svg) همان منظرهٔ شهر و کلاه در بازی را در قاب افقی بازآفرینی می‌کند. عنوان و دکمهٔ دانلود با مسیرهای برداری وزیرمتن نمایش داده می‌شوند.

## راوی فارسی

- صدای تک‌کانالهٔ PCM شانزده‌بیتی با نرخ ۲۲۰۵۰ هرتز در app/src/main/res/raw است. در توسعه با [Piper](https://github.com/OHF-Voice/piper1-gpl) و [مدل عمومی فارسی fa_IR-amir-medium](https://huggingface.co/rhasspy/piper-voices/blob/main/fa/fa_IR/amir/medium/MODEL_CARD) ساخته شد. کارت مدل منبع داده و مدل پایه را CC0 اعلام می‌کند. وزن‌ها و ابزار تولید در APK توزیع نمی‌شوند. دستگاه از فایل WAV آماده استفاده می‌کند. برای بازتولید در محیط توسعه با Python 3.12 و piper-tts 1.9.2 فایل مدل و فایل کنار آن با پسوند onnx.json را تهیه کنید و `python scripts/narrate.py مسیر-مدل` را اجرا کنید. برای جایگزینی، نام و متن زیر را نگه دارید و `python scripts/check_audio.py` را اجرا کنید. بررسی طول و سطح RMS تضمین تلفظ نیست.
- اولویت پخش با WAV است. در خطا فقط صدای نصب‌شدهٔ فارسی بدون نیاز به شبکه و در نبود آن زنگ و متن به کار می‌رود. در رد تمرکز صوتی، متن باقی می‌ماند. فایل پخش شب هیچ نام نقشی را اعلام نمی‌کند.

## کتابخانه‌ها

ZXing Core و JourneyApps Android Embedded برای اسکن آفلاین، AndroidX، Kotlin و kotlinx.serialization با مجوز Apache 2.0 توزیع می‌شوند. [مجوز ZXing](https://github.com/zxing/zxing/blob/master/LICENSE) و [مجوز JourneyApps](https://github.com/journeyapps/zxing-android-embedded/blob/master/COPYING).

## متن فایل‌های صوتی

| فایل | متن |
|---|---|
| cards.wav | کارتت رو ببین و بعد، گوشی رو روی میز بذار. |
| intro.wav | شب معارفه‌ست. امشب کسی از بازی خارج نمی‌شه. |
| night.wav | شب شد. بی‌صدا تصمیم بگیرید. |
| ten.wav | ده ثانیه فرصت دارید. |
| stop.wav | وقت تموم شد. گوشی‌ها روی میز. |
| quiet.wav | صبح شد. دیشب کسی از بازی خارج نشد. |
| morning.wav | صبح شد. نتیجه روی صفحه‌ست. |
| vote.wav | وقت رأی‌گیریه. |
| city.wav | بازی تموم شد. شهر برنده شد. |
| mob.wav | بازی تموم شد. مافیا برنده شد. |

</div>
