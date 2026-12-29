# Screen Recorder (Windows)

مسجّل شاشة بسيط لويندوز. يسجّل الشاشة كاملة، يبدأ ويوقف باختصار **Ctrl+8**، ويحفظ MP4.

## طريقة إنشاء ملف exe (3 خطوات على جهازك)

1. حمّل هذا المجلد كاملاً (`screen_recorder/`) على ويندوز.
2. تأكد أن Python 3.10+ مثبّت (من python.org).
3. دبل كليك على **`build_exe.bat`** — رح يثبّت المكتبات ويبني الـ exe.

الناتج: `screen_recorder\dist\ScreenRecorder.exe` — ملف واحد مستقل تقدر تشاركه.

## الاستخدام

- دبل كليك على `ScreenRecorder.exe` → تطلع أيقونة رمادية في tray.
- **Ctrl+8** → تبدأ التسجيل (الأيقونة تصير حمراء).
- **Ctrl+8** ثانية → توقف وتحفظ.
- الفيديوهات في: `C:\Users\<اسمك>\Videos\ScreenRecordings\`

## إعدادات (ملف `recorder.py`)

- `FPS = 20` — عدد الإطارات بالثانية
- `HOTKEY = "ctrl+8"` — الاختصار
- `OUTPUT_DIR` — مجلد الحفظ
