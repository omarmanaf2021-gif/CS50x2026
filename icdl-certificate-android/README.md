# شهادة ICDL — تطبيق أندرويد (بدون إنترنت)

- `ICDL-Certificate.apk` — ملف التثبيت الجاهز (Android 7.0 فأحدث).
- كل الخطوط والمكتبات (jsPDF، SheetJS، JSZip) مضمّنة داخل التطبيق في `app/src/main/assets`.
- الملفات المُنزّلة تُحفظ في: التنزيلات / ICDL Certificates، مع خيار فتحها أو مشاركتها.

## البناء
```
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew assembleRelease
```
مفتاح التوقيع في `keystore/release.jks` (كلمة المرور: icdlcert). احتفظ به لإصدار تحديثات تُثبَّت فوق النسخة الحالية.
