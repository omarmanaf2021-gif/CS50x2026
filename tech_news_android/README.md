# شرارة

تطبيق أندرويد لأخبار التكنولوجيا: أهم 20 خبر، وكل الأخبار المهمة اليوم، وسجل آخر سبعة أيام.
يعمل على Android 8 فما فوق، ويجلب الأخبار من المواقع مباشرة دون سيرفر.

- `Model.kt`: موديل Naive Bayes صغير يتدرّب داخل الهاتف على `assets/training_data.csv`.
- `News.kt`: قراءة RSS/Atom ودمج الأخبار المكررة وترتيبها.
- `NewsRepository.kt`: يفحص مصدرًا كل 3 ثوانٍ والتطبيق مفتوح، وكلها كل 3 ساعات تقريبًا وهو مغلق.
- `Welcome.kt` و`Screens.kt`: الواجهات والحركات.

البناء: `./gradlew assembleRelease`، والناتج في `app/build/outputs/apk/release/`.
الاختبارات: `./gradlew testDebugUnitTest`، ومع `LIVE=1` تُستخدم الأخبار الحقيقية.

`test.keystore` مفتاح تجريبي عام. قبل النشر على Google Play استخدم مفتاحًا خاصًا بك ولا ترفعه.

الخط Alexandria برخصة SIL Open Font License 1.1 (https://openfontlicense.org).
