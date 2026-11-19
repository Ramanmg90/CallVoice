# RoboCall (CallVoice)

جواب‌دادن، ردکردن و گرفتن تماس با صدا، مناسب موتورسواری و رانندگی.

## اجرا
1. Android Studio -> Open -> این پوشه
2. مدل Vosk انگلیسی را دانلود کن: https://alphacephei.com/vosk/models  (vosk-model-small-en-us-0.15)
   محتویات پوشه‌ی مدل را (am, conf, graph, ivector, ...) داخل app/src/main/assets/model/ بریز
3. Run روی گوشی (USB debugging)
4. اپ را باز کن، دکمه‌ی Start را بزن و مجوزها را بده
5. شیائومی: Settings > Apps > RoboCall > Autostart روشن، Battery saver = No restrictions
   (میان‌بر: تب Settings > Battery and autostart)
6. در تماس: اسم را می‌گوید، بعد بگو "answer" یا "reject"

## ساختار رابط کاربری
چهار تب با ناوبری پایین:
- **Home**: دکمه‌ی روشن/خاموش با نوار صوتی زنده، بررسی سیستم، دستورهای صوتی، فعالیت اخیر
- **Contacts**: لیست مخاطبین با دستور صوتی هرکدام، افزودن دستی یا انتخاب از دفترچه‌ی تلفن
- **Activity**: تاریخچه‌ی تماس‌های ورودی، پاسخ‌داده‌شده، ردشده و خروجی (۴۰ مورد آخر)
- **Settings**: حالت Hey Robo، حساسیت کلمه‌ی بیدارکننده، گجت OLED، تایل Ride Mode، تنظیمات باتری

## فایل‌های طراحی
- `Ui.kt`: رنگ‌ها (Palette)، فونت‌ها و کامپوننت‌های مشترک
- `WaveformView.kt`: نوار صوتی متحرک
- `res/drawable/ic_*.xml`: آیکون‌های برداری یکدست (بدون ایموجی)
- `res/mipmap-anydpi-v26`: آیکون لانچر Adaptive با نسخه‌ی Monochrome
