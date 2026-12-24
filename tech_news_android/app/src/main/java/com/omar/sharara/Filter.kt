package com.omar.sharara

// Words are written the way tokenize() leaves them: without "ال", with ا for أ and ه for ة.

private fun String.toWords() = trim().split(Regex("\\s+")).toSet()

/** One of these is enough to make a headline technology news. */
private val TECH = """
    amazon amd android apple arm chatgpt claude copilot deepseek facebook gemini github
    google gpt grammarly grok huawei instagram intel ios ipad iphone meta microsoft nvidia
    openai oracle playstation qualcomm samsung sony spacex starlink tesla tiktok tsmc
    whatsapp windows xbox youtube ابل اختراق اصطناعي اصطناعيه اكسبوكس امازون انترنت انتل
    انثروبيك اندرويد انستجرام انستغرام انفيديا اوبو اوراكل ايفون برمجه برمجيات بلايستيشن
    تسلا تشفير تطبيقات تمان تيليجرام ثغرات ثغره جوجل جيميناي حاسوب حواسيب خوادم خوارزميات
    ديبسيك رقائق روبوت روبوتات زوكربيرغ سامسونج سامسونغ سبيس ستارشيب ستارلينك سحابيه سوني
    سيبراني سيبرانيه شاومي شريحه غوغل فيسبوك قراصنه كترونيه كلود كمومي كموميه كوالكوم
    مايكروسوفت مستخدمي مستخدميه معالج ميتا نيورالينك هاتف هاتفك هاكرز هواتف هواوي هونر
    واتساب يوتيوب
""".toWords()

/** Two of these are needed. */
private val MAYBE_TECH = """
    ai اتصالات اكس بيانات تقنيه تكنولوجيا رقمي رقميه كترونيه ماسك محمول
""".toWords()

/** Health, war, sport and arts stories that slip into technology feeds. */
private val OFF_TOPIC = """
    غابات مواي ارينا كف يتزوج سوشيال ادويه ازياء بركان جامعات جامعه جراحه جيش حوثي حوثيه حوثيين خلايا دواء دوري ذهب زفاف
    زهايمر سرطان سكري صاروخيه صواريخ طبيه عارضات غذائيه فنان فنانه فيروس فيلم قمر قهوه كاس
    كورونا لاعب لقاح لقاحات مباراه محاضره مخطوطه مرض مرضي مرمي مستشفي مسيرات مسيره مغني منير
    نوويه
""".toWords()

/** Leaks, rumours, teasers and how-to articles. */
private val UNRELIABLE = """
    اسوا اغرب افضل السر تسريب تسريبات حصاد خطا دليلك سر شائعات شائعه طريقه قد قريبا كيف
    لماذا ماذا مراجعه مرتقب مسربه مفاجاه مقارنه منتظر مواصفات نصائح هل
""".toWords()

private val ARABIC_NAMES = mapOf(
    "CNN Arabic" to "سي إن إن بالعربية",
    "BBC" to "بي بي سي",
    "BBC Arabic" to "بي بي سي",
    "Euronews.com" to "يورونيوز",
    "annahar.com" to "النهار",
    "Alsumaria" to "السومرية",
    "Arageek" to "أراجيك",
    "DW.com" to "دويتشه فيله",
    "Forbes Middle East" to "فوربس الشرق الأوسط",
    "Masrawy" to "مصراوي",
    "Argaam" to "أرقام",
    "اقتصاد سكاي نيوز عربية" to "سكاي نيوز عربية",
)

private val ESTABLISHED = listOf(
    "الجزيرة", "سكاي نيوز", "بلومبرغ", "الشرق الأوسط", "بي بي سي", "سي إن إن", "فرانس 24", "مونت كارلو",
    "دويتشه فيله", "يورونيوز", "رويترز", "فوربس", "إندبندنت", "اندبندنت", "العربي الجديد", "القدس العربي",
    "الأهرام", "الشروق", "المصري اليوم", "اليوم السابع", "البيان", "الخليج", "الإمارات اليوم", "الاتحاد",
    "عكاظ", "سبق", "الاقتصادية", "أرقام", "الحرة", "النهار", "عالم التقنية", "البوابة التقنية",
    "عرب هاردوير", "أراجيك",
)

/** Well-known newspapers, channels and technology sites. */
fun isEstablished(publisher: String) =
    publisher == "العربية" || publisher == "الشرق" || ESTABLISHED.any { it in publisher }

/** The Arabic name of a publisher, or null when there is none to show. */
fun arabicName(publisher: String): String? =
    ARABIC_NAMES[publisher] ?: publisher.takeIf { it.isArabic() }

/** Mostly Arabic letters. Product names such as iPhone may stay in Latin letters. */
fun String.isArabic(): Boolean {
    val arabic = count { it in '\u0621'..'\u064a' }
    return arabic > count { it in 'a'..'z' || it in 'A'..'Z' }
}

/** Only confirmed technology news in Arabic may enter the app. */
fun isAcceptable(title: String): Boolean {
    if (!title.isArabic() || '؟' in title || '?' in title) return false
    val words = tokenize(title)
    val tech = words.any { it in TECH } || words.count { it in MAYBE_TECH } >= 2
    return tech && words.none { it in OFF_TOPIC || it in UNRELIABLE }
}
