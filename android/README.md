# CubeLab — تطبيق أندرويد

غلاف Kotlin (WebView) يحمّل واجهة CubeLab من مجلد `../cubelab` مضمّنة داخل الـ APK، فيعمل بدون إنترنت.

- الألغاز المدعومة حالياً: 3×3، 2×2، Pyraminx، Skewb.
- APK جاهز للتثبيت: `release/CubeLab-1.0.apk` (موقّع بمفتاح debug — للنشر على Google Play أنشئ مفتاحك الخاص).

## البناء
```
export ANDROID_HOME=/path/to/android-sdk
./gradlew assembleRelease
```
الناتج: `app/build/outputs/apk/release/app-release.apk`
