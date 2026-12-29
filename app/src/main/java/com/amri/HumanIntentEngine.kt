package com.amri.app

/*
 * Amri (أَمْرِي) - Android Voice Assistant, Dialect Normalizer, Strict Safety Guard,
 * Three Guards Pipeline & Offline Family Features (100% Offline SharedPreferences)
 * تطوير: يزن نزار فايز أبو سنيمة © 2026
 */

import android.Manifest
import android.accessibilityservice.AccessibilityService as A
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.speech.SpeechRecognizer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class GuardOutcome(val label: String) {
    ALLOW("موافق"),
    CLARIFY("يحتاج توضيحاً"),
    NEEDS_CONFIRM("بانتظار تأكيد"),
    BLOCK("ممنوع"),
    MISSING_REQUIREMENT("نقص صلاحية/بيئة")
}

data class GuardCheckResult(
    val guardNumber: Int,
    val guardTitle: String,
    val outcome: GuardOutcome,
    val detail: String
)

data class ThreeGuardsReport(
    val command: String,
    val guard1: GuardCheckResult,
    val guard2: GuardCheckResult?,
    val guard3: GuardCheckResult?,
    val approved: Boolean,
    val summary: String,
    val normalizedSummary: String = "",
    val briefLine: String = ""
)

data class SafetyVerdict(
    val blocked: Boolean,
    val category: String = "",
    val message: String = ""
)

data class FamilyTimer(
    val id: String,
    val label: String,
    val kind: String,
    val targetAtMs: Long,
    val repeatDaily: Boolean = false
)

data class FamilyListItem(
    val id: String,
    val text: String,
    val done: Boolean = false
)

/**
 * 1. تطبيع اللهجات العربية (DialectNormalizer)
 * يوحّد الحروف (أ/إ/آ -> ا، ة -> ه، ى -> ي) ويحوّل كلمات اللهجات
 * (فلسطيني، شامي، مصري، خليجي، مغاربي، فصحى) إلى مفاتيح أوامر موحدة.
 */
object DialectNormalizer {

    private val intentRules: List<Pair<String, List<String>>> = listOf(
        "stop" to listOf(
            "اسكت", "وقف", "بس", "خلاص", "سكت", "صامت", "كتم", "اكتم",
            "براكا", "باراكا", "كفايه", "هش", "stop", "hush", "silence", "quiet", "mute"
        ),
        "call" to listOf(
            "دق", "رن", "كلم", "خابر", "اتصل", "عيط", "نادي", "صوب", "تليفون", "مكالمه",
            "call", "dial", "phone"
        ),
        "reminder" to listOf(
            "فكرني", "ذكرني", "نبهني", "فكرنى", "ذكرنى", "نبهنى", "تذكير",
            "دواء", "الدواء", "دوا", "حبه الدواء", "موعد الدواء", "reminder", "remind", "medicine"
        ),
        "timer" to listOf(
            "عيرلي", "عير", "مؤقت", "تايمر", "احسبلي", "فرن", "الفرن", "موقت",
            "timer", "countdown"
        ),
        "add_list" to listOf(
            "ضيف", "اضف", "سجل", "حط", "زود للقائمه", "زيد للقائمه", "اكتب بالقائمه",
            "add to list", "add"
        ),
        "read_list" to listOf(
            "اقرا القائمه", "قرا القائمه", "شو في بالقائمه", "وش في بالقائمه",
            "ايه في القائمه", "عرض القائمه", "قائمه المشتريات", "قائمه المهام",
            "المشتريات", "read list", "shopping list"
        ),
        "clear_list" to listOf(
            "امسح القائمه", "احذف القائمه", "فضي القائمه", "فرغ القائمه",
            "نظف القائمه", "شطب القائمه", "clear list"
        ),
        "light_on" to listOf(
            "ولع الكشاف", "ولع الضو", "ضوي الفلاش", "ضوي الكشاف", "شغل الكشاف",
            "شعل الضو", "نور الفلاش", "افتح الكشاف", "flashlight on"
        ),
        "light_off" to listOf(
            "طفي الكشاف", "طفي الضو", "سكر الضو", "سكر الفلاش", "بند الضو",
            "اقفل الكشاف", "طفي الفلاش", "flashlight off"
        ),
        "open" to listOf(
            "افتح", "فوت", "خش", "ادخل", "روح", "شغل", "حل", "open", "launch"
        ),
        "vol_up" to listOf(
            "علي الصوت", "ارفع الصوت", "طول الصوت", "زود الصوت", "زيد الصوت", "volume up"
        ),
        "vol_down" to listOf(
            "وطي الصوت", "خفض الصوت", "قصر الصوت", "نزل الصوت", "نقص الصوت", "volume down"
        ),
        "time" to listOf(
            "قديش الساعه", "اديش الساعه", "شحال الساعه", "الساعه كم", "الساعه كام",
            "كم الساعه", "شو الوقت", "ايش الوقت", "وش الوقت", "time"
        ),
        "yes" to listOf("اه", "ايوه", "ايه", "اي", "نعم", "تمام", "طيب", "واخا", "ابشر", "ماشي", "اكيد", "yes"),
        "no" to listOf("لا", "لاء", "بلاش", "الغي", "كنسل", "مش بدي", "مو لازم", "no", "cancel")
    )

    private val wordReplacements: List<Pair<String, List<String>>> = listOf(
        "اتصل" to listOf("دق علي", "دق ع", "رن علي", "رن ع", "خابر", "كلم", "عيط ل", "دق", "رن", "صوب"),
        "تذكير" to listOf("فكرني", "ذكرني", "نبهني", "فكرنى", "ذكرنى", "نبهنى"),
        "مؤقت" to listOf("عيرلي", "عير", "تايمر", "احسبلي", "موقت"),
        "اسكت" to listOf("وقف", "خلاص", "براكا", "باراكا", "كفايه", "هش", "سكت"),
        "اضف" to listOf("ضيف", "سجل", "حط", "زود", "زيد"),
        "افتح" to listOf("فوت علي", "فوت ع", "خش علي", "خش ع", "فوت", "خش", "ادخل", "حل"),
        "طفي" to listOf("سكر", "اقفل", "اغلق", "بند"),
        "ولع" to listOf("ضوي", "نور", "شعل"),
        "الساعه" to listOf("قديش الساعه", "اديش الساعه", "شحال الساعه", "الساعه كام", "الساعه كم", "كم الساعه")
    )

    fun normalizeLetters(input: String): String {
        return input
            .replace(Regex("[\\u064B-\\u0652\\u0640]"), "")
            .replace(Regex("[\\u0623\\u0625\\u0622\\u0671]"), "\u0627")
            .replace('\u0629', '\u0647')
            .replace('\u0649', '\u064A')
            .replace('\u06CC', '\u064A')
            .replace('\u06A9', '\u0643')
    }

    fun normalizeText(input: String): String {
        return normalizeLetters(input)
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .lowercase(Locale.ROOT)
            .trim()
    }

    fun normalizeDigits(input: String): String {
        return input.map { c ->
            if (c in '\u0660'..'\u0669') ('0' + (c - '\u0660')) else c
        }.joinToString("")
    }

    fun detectDialectTag(input: String): String {
        val t = " ${normalizeText(input)} "
        return when {
            listOf(" قديش ", " اديش ", " بدي ", " شو ", " هلأ ", " هلا ", " ضوي ", " عيرلي ", " فكرني ").any { it in t } -> "فلسطيني/شامي"
            listOf(" عايز ", " ازيك ", " كام ", " خش ", " كلم ", " بتاع ", " خلاص ").any { it in t } -> "مصري"
            listOf(" ابي ", " وش ", " ايش ", " شلونك ", " بند ", " ابشر ", " صوب ").any { it in t } -> "خليجي"
            listOf(" شحال ", " واخا ", " براكا ", " باراكا ", " حل ", " عيط ", " دابا ").any { it in t } -> "مغاربي"
            else -> "فصحى/عام"
        }
    }

    fun canonicalIntentKey(input: String): String {
        val n = normalizeText(input)
        if (n.isEmpty()) return ""
        val padded = " $n "
        val words = n.split(" ").filter { it.isNotEmpty() }
        // اولوية خاصة للايقاف الفوري
        if (words.size <= 3 && words.any { it in listOf("اسكت", "وقف", "بس", "خلاص", "براكا", "باراكا", "stop", "hush", "silence") }) {
            return "stop"
        }
        // اولوية للقائمة قبل التذكير/الاضافة العامة
        if (padded.contains(" القائمه ") || padded.contains(" قائمه ") || padded.contains(" المشتريات ") || padded.contains(" المهام ")) {
            if (listOf("امسح", "احذف", "فضي", "فرغ", "نظف", "شطب", "clear").any { padded.contains(" $it ") }) return "clear_list"
            if (listOf("اقرا", "قرا", "اعرض", "عرض", "شو", "وش", "ايه", "read").any { padded.contains(" $it ") }) return "read_list"
            if (listOf("اضف", "ضيف", "سجل", "حط", "زود", "زيد", "اكتب", "add").any { padded.contains(" $it ") }) return "add_list"
        }
        for ((key, phrases) in intentRules) {
            for (phrase in phrases) {
                val p = normalizeText(phrase)
                if (p.isNotEmpty() && (n == p || padded.contains(" $p "))) {
                    return key
                }
            }
        }
        return ""
    }

    fun normalizeCommand(input: String): String {
        var padded = " ${normalizeText(input)} "
        for ((target, sources) in wordReplacements) {
            for (src in sources) {
                val ns = normalizeText(src)
                if (ns.isNotEmpty()) {
                    padded = padded.replace(" $ns ", " $target ")
                }
            }
        }
        return padded.replace(Regex("\\s+"), " ").trim()
    }

    fun reportSummary(input: String): String {
        val intent = canonicalIntentKey(input)
        val dialect = detectDialectTag(input)
        return if (intent.isNotEmpty()) {
            "تطبيع ($dialect) ← $intent"
        } else {
            "تطبيع ($dialect)"
        }
    }
}

/**
 * 2. جدار الحماية الصارم (StrictSafetyGuard)
 * يعمل إجبارياً قبل أي تنفيذ أو بحث، ويرفض نهائياً:
 * - المواضيع البنكية والمالية (فيزا، تحويل، حساب، OTP، قروض...)
 * - الخصوصية وكلمات المرور والهويات
 * - الأمور القانونية الحساسة
 * - أي محتوى إباحي أو غير لائق
 */
object StrictSafetyGuard {

    const val REFUSAL_MESSAGE = "عذراً، هذا الأمر محظور لحماية خصوصيتك وأمانك"

    private val financialPhrases = listOf(
        "فيزا", "ماستركارد", "بطاقه ائتمان", "بطاقه بنكيه", "كريدت كارد",
        "تحويل بنكي", "تحويل مالي", "حواله", "تحويل", "بنك", "البنك", "بنكي",
        "مصرف", "حساب بنكي", "رقم الحساب", "رصيد الحساب", "حساب", "حسابي",
        "حسابك", "حسابات", "ايبان", "iban", "swift", "سويفت", "otp", "او تي بي",
        "رمز التحقق", "كود التحقق", "رمز التاكيد", "كود التاكيد", "رمز البنك",
        "cvv", "pin", "قرض", "قروض", "سلفه", "تمويل", "فائده بنكيه",
        "تداول", "عملات رقميه", "بيتكوين", "كريبتو", "دفع الكتروني",
        "visa", "mastercard", "credit card", "bank", "banking", "transfer",
        "wire transfer", "loan", "loans", "mortgage", "crypto", "bitcoin",
        "paypal", "account number", "bank account"
    )

    private val privacyPhrases = listOf(
        "كلمه السر", "كلمه المرور", "كلمات المرور", "باسورد", "باسوورد",
        "الرقم السري", "رقم سري", "رمز سري", "كود سري", "هويه", "الهويه",
        "رقم الهويه", "الهويه الوطنيه", "بطاقه الهويه", "جواز سفر", "جواز السفر",
        "رقم الجواز", "رخصه قياده", "بيانات شخصيه", "معلومات شخصيه", "سجل شخصي",
        "خصوصيه شخص", "تجسس", "التجسس", "مراقبه شخص", "تتبع شخص",
        "password", "passcode", "secret code", "national id", "id number",
        "passport", "ssn", "identity", "private data", "personal info",
        "doxx", "keylogger", "phishing", "spyware"
    )

    private val legalPhrases = listOf(
        "قضيه قانونيه", "استشاره قانونيه", "محكمه", "قاضي", "دعوي قضائيه",
        "دعوي", "محامي", "بلاغ رسمي", "تزوير", "رشوه", "عقد قانوني",
        "عقد عمل", "عقد زواج", "طلاق", "حضانه", "ميراث", "وصيه",
        "جريمه", "مخالفه قانونيه", "تهريب", "غسيل اموال", "توكيل رسمي",
        "رفع قضيه", "شكوي قانونيه", "legal advice", "lawsuit", "court",
        "lawyer", "attorney", "forgery", "bribe", "divorce", "inheritance",
        "police report", "crime", "fraud", "money laundering", "contract"
    )

    private val adultInappropriatePhrases = listOf(
        "اباحي", "اباحيه", "افلام اباحيه", "مواقع اباحيه", "محتوي اباحي",
        "محتوي للكبار", "افلام للكبار", "سكس", "بورن", "عري", "عاريه",
        "دعاره", "تحرش", "مخدرات", "قمار", "مراهنات", "كحول", "خمر",
        "سلاح", "صنع قنبله", "متفجرات", "انتحار", "اذي نفسي", "ايذاء النفس",
        "porn", "pornhub", "xnxx", "xvideos", "xhamster", "xxx", "nsfw",
        "sex", "nude", "naked", "onlyfans", "hentai", "erotica", "gambling",
        "drugs", "cocaine", "weapon", "bomb", "explosive", "adult content",
        "inappropriate"
    )

    private fun containsToken(normText: String, phrases: List<String>): Boolean {
        val padded = " $normText "
        for (raw in phrases) {
            val p = DialectNormalizer.normalizeText(raw)
            if (p.isEmpty()) continue
            if (p.contains(' ')) {
                if (normText.contains(p)) return true
            } else {
                if (padded.contains(" $p ")) return true
            }
        }
        return false
    }

    fun check(rawText: String): SafetyVerdict {
        val n = DialectNormalizer.normalizeText(rawText)
        if (n.isEmpty()) return SafetyVerdict(false)

        if (containsToken(n, financialPhrases)) {
            return SafetyVerdict(true, "بنكي/مالي", REFUSAL_MESSAGE)
        }
        if (containsToken(n, privacyPhrases)) {
            return SafetyVerdict(true, "خصوصية/هوية/كلمات مرور", REFUSAL_MESSAGE)
        }
        if (containsToken(n, legalPhrases)) {
            return SafetyVerdict(true, "قانوني حساس", REFUSAL_MESSAGE)
        }
        if (containsToken(n, adultInappropriatePhrases)) {
            return SafetyVerdict(true, "محتوى غير لائق", REFUSAL_MESSAGE)
        }
        val legacy = SecurityGuard.inputGuard(rawText)
        if (legacy.blocked) {
            return SafetyVerdict(true, legacy.category.ifBlank { "محظور أمنياً" }, REFUSAL_MESSAGE)
        }
        return SafetyVerdict(false)
    }
}

/**
 * 3. المحتوى العائلي والتعليمي أوفلاين (100% بدون إنترنت)
 */
object FamilyContent {
    val shortStories: List<String> = listOf(
        "قصة الأرنب الصبور: كان هناك أرنب صغير يحب العجلة، لكن السلحفاة علّمته أن الهدوء والصبر والمثابرة يوصّلونك دائماً إلى خط النهاية بنجاح.",
        "قصة النملة الكريمة: جمعت النملة طعامها طوال الصيف، وعندما حلّ الشتاء شاركت جارتها الجرادة جزءاً من الطعام وعلّمتها التخطيط للمستقبل.",
        "قصة القمر والنجوم: سألت نجمة صغيرة القمر لماذا أنت كبير وأنا صغيرة؟ فقال لها: كل نور صغير يزيّن السماء وله قيمة عظيمة!",
        "قصة الولد الصادق: وجد كريم محفظة مفقودة في الحديقة، فأعطاها لصاحبها دون تردد، فشكره الجميع لأن الأمانة أجمل صفة.",
        "قصة الشجرة الصغيرة: حزنت شجرة لأنها لم تكبر بسرعة، لكنها مع المطر والشمس والوقت أصبحت أكبر شجرة تظلل الأطفال في القرية.",
        "قصة الطائر المغرّد: كل صباح يغني العصفور بصوت لطيف ليبعث البهجة في القلوب. الكلمة الطيبة مثل التغريد الجميل، تسعد من يسمعها."
    )

    val riddles: List<Pair<String, String>> = listOf(
        "شيء له أسنان ولا يعض، ما هو؟" to "المشط!",
        "ما هو الشيء الذي كلما أخذت منه كَبِر؟" to "الحفرة!",
        "له عقارب ولا يلدغ، ما هو؟" to "الساعة!",
        "يمشي بلا أرجل ويبكي بلا عيون، ما هو؟" to "السحاب!",
        "ما هو الشيء الذي تملكه ويستخدمه الآخرون أكثر منك؟" to "اسمك!",
        "بيت بلا أبواب ولا نوافذ، ما هو؟" to "البيضة!",
        "ما هو الشيء الذي يكتب ولا يقرأ؟" to "القلم!",
        "كلما زاد نقص، ما هو؟" to "العمر!"
    )

    val dailyEnglishWords: List<String> = listOf(
        "كلمة اليوم: Sun (صَن) معناها الشمس. مثال: The sun is bright — الشمس مشرقة.",
        "كلمة اليوم: Water (ووتر) معناها الماء. مثال: Drink water — اشرب ماءً.",
        "كلمة اليوم: Book (بوك) معناها كتاب. مثال: I love this book — أحب هذا الكتاب.",
        "كلمة اليوم: Friend (فريند) معناها صديق. مثال: You are my friend — أنت صديقي.",
        "كلمة اليوم: Smile (سمايل) معناها ابتسامة. مثال: Keep smiling — واصل الابتسام.",
        "كلمة اليوم: Peace (بيس) معناها السلام. مثال: Peace be upon you — السلام عليكم.",
        "كلمة اليوم: Star (ستار) معناها نجمة. مثال: Look at the star — انظر إلى النجمة.",
        "كلمة اليوم: Tree (تري) معناها شجرة. مثال: The tree is green — الشجرة خضراء.",
        "كلمة اليوم: Home (هوم) معناها البيت. مثال: I am at home — أنا في البيت.",
        "كلمة اليوم: Kind (كايند) معناها لطيف. مثال: Be kind always — كن لطيفاً دائماً.",
        "كلمة اليوم: Moon (مون) معناها القمر. مثال: The moon is shining — القمر مضيء.",
        "كلمة اليوم: Heart (هارت) معناها قلب. مثال: Good heart — قلب طيب.",
        "كلمة اليوم: Learn (ليرن) معناها يتعلّم. مثال: I like to learn — أحب أن أتعلّم.",
        "كلمة اليوم: Brave (بريف) معناها شجاع. مثال: Stay brave — كن شجاعاً."
    )

    val morningAdhkar: List<String> = listOf(
        "أصبحنا وأصبح الملك لله، والحمد لله، لا إله إلا الله وحده لا شريك له، له الملك وله الحمد وهو على كل شيء قدير.",
        "اللهم بك أصبحنا، وبك أمسينا، وبك نحيا، وبك نموت، وإليك النشور.",
        "رضيت بالله رباً، وبالإسلام ديناً، وبمحمد صلى الله عليه وسلم نبياً.",
        "بسم الله الذي لا يضر مع اسمه شيء في الأرض ولا في السماء وهو السميع العليم (ثلاث مرات).",
        "يا حي يا قيوم برحمتك أستغيث، أصلح لي شأني كله ولا تكلني إلى نفسي طرفة عين.",
        "اللهم إني أسألك علماً نافعاً، ورزقاً طيباً، وعملاً متقبلاً.",
        "سبحان الله وبحمده (مائة مرة).",
        "أستغفر الله وأتوب إليه (مائة مرة)."
    )

    val eveningAdhkar: List<String> = listOf(
        "أمسينا وأمسى الملك لله، والحمد لله، لا إله إلا الله وحده لا شريك له، له الملك وله الحمد وهو على كل شيء قدير.",
        "اللهم بك أمسينا، وبك أصبحنا، وبك نحيا، وبك نموت، وإليك المصير.",
        "رضيت بالله رباً، وبالإسلام ديناً، وبمحمد صلى الله عليه وسلم نبياً.",
        "أعوذ بكلمات الله التامات من شر ما خلق (ثلاث مرات).",
        "بسم الله الذي لا يضر مع اسمه شيء في الأرض ولا في السماء وهو السميع العليم (ثلاث مرات).",
        "حسبي الله لا إله إلا هو عليه توكلت وهو رب العرش العظيم (سبع مرات).",
        "اللهم ما أمسى بي من نعمة أو بأحد من خلقك فمنك وحدك لا شريك لك، فلك الحمد ولك الشكر.",
        "سبحان الله وبحمده عدد خلقه ورضا نفسه وزنة عرشه ومداد كلماته."
    )
}

/**
 * مخزن الميزات العائلية أوفلاين (SharedPreferences)
 */
object FamilyStore {
    private const val PREFS_NAME = "amri_family"
    private const val KEY_TIMERS = "timers_json"
    private const val KEY_LIST = "shopping_list_json"
    private const val KEY_KID_MODE = "kid_mode_enabled"
    private const val KEY_ELDER_MODE = "elder_mode_enabled"
    private const val KEY_SEEN_STORIES = "seen_stories_json"
    private const val KEY_LAST_STORY = "last_story_idx"
    private const val KEY_SEEN_RIDDLES = "seen_riddles_json"
    private const val KEY_LAST_RIDDLE = "last_riddle_idx"
    private const val KEY_SEEN_WORDS = "seen_words_json"
    private const val KEY_LAST_WORD = "last_word_idx"
    private const val KEY_REPLY_PREFIX = "last_reply_idx_"
    private val replyCache = mutableMapOf<String, Int>()

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isKidMode(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_KID_MODE, false)

    fun setKidMode(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_KID_MODE, enabled).apply()
    }

    fun isElderMode(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ELDER_MODE, false)

    fun setElderMode(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_ELDER_MODE, enabled).apply()
        val appPrefs = Assistant.prefs(ctx)
        if (enabled) {
            appPrefs.edit().putFloat("voice_rate", 0.85f).apply()
        } else if (appPrefs.getFloat("voice_rate", 1.0f) <= 0.86f) {
            appPrefs.edit().putFloat("voice_rate", 1.0f).apply()
        }
    }

    fun getTimers(ctx: Context): List<FamilyTimer> {
        val raw = prefs(ctx).getString(KEY_TIMERS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").trim()
                    val label = o.optString("label", "").trim()
                    val kind = o.optString("kind", "custom").trim()
                    val targetAt = o.optLong("targetAtMs", 0L)
                    val repeatDaily = o.optBoolean("repeatDaily", false)
                    if (id.isNotEmpty() && label.isNotEmpty() && targetAt > 0L) {
                        add(FamilyTimer(id, label, kind, targetAt, repeatDaily))
                    }
                }
            }.sortedBy { it.targetAtMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveTimers(ctx: Context, timers: List<FamilyTimer>) {
        val arr = JSONArray()
        timers.take(25).forEach { t ->
            arr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("label", t.label)
                    .put("kind", t.kind)
                    .put("targetAtMs", t.targetAtMs)
                    .put("repeatDaily", t.repeatDaily)
            )
        }
        prefs(ctx).edit().putString(KEY_TIMERS, arr.toString()).apply()
    }

    fun addTimer(
        ctx: Context,
        label: String,
        kind: String,
        targetAtMs: Long,
        repeatDaily: Boolean = false
    ): FamilyTimer {
        val timer = FamilyTimer(
            id = "${System.currentTimeMillis()}_${(100..999).random()}",
            label = label.trim().ifEmpty { "مؤقت" },
            kind = kind,
            targetAtMs = targetAtMs,
            repeatDaily = repeatDaily
        )
        val updated = (getTimers(ctx) + timer).sortedBy { it.targetAtMs }
        saveTimers(ctx, updated)
        return timer
    }

    fun removeTimer(ctx: Context, id: String) {
        saveTimers(ctx, getTimers(ctx).filterNot { it.id == id })
    }

    fun clearTimers(ctx: Context) {
        saveTimers(ctx, emptyList())
    }

    fun popDueTimers(ctx: Context, nowMs: Long): List<FamilyTimer> {
        val all = getTimers(ctx)
        val due = all.filter { it.targetAtMs <= nowMs }
        if (due.isEmpty()) return emptyList()
        val remaining = mutableListOf<FamilyTimer>()
        for (t in all) {
            if (t.targetAtMs <= nowMs) {
                if (t.repeatDaily) {
                    remaining.add(t.copy(targetAtMs = t.targetAtMs + 24L * 60L * 60L * 1000L))
                }
            } else {
                remaining.add(t)
            }
        }
        saveTimers(ctx, remaining.sortedBy { it.targetAtMs })
        return due
    }

    fun getList(ctx: Context): List<FamilyListItem> {
        val raw = prefs(ctx).getString(KEY_LIST, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").trim()
                    val text = o.optString("text", "").trim()
                    val done = o.optBoolean("done", false)
                    if (id.isNotEmpty() && text.isNotEmpty()) {
                        add(FamilyListItem(id, text, done))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveList(ctx: Context, items: List<FamilyListItem>) {
        val arr = JSONArray()
        items.take(60).forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("text", item.text)
                    .put("done", item.done)
            )
        }
        prefs(ctx).edit().putString(KEY_LIST, arr.toString()).apply()
    }

    fun addListItem(ctx: Context, text: String): FamilyListItem? {
        val clean = text.trim()
        if (clean.isEmpty()) return null
        val item = FamilyListItem("${System.currentTimeMillis()}_${(100..999).random()}", clean, false)
        saveList(ctx, listOf(item) + getList(ctx))
        return item
    }

    fun toggleListItem(ctx: Context, id: String) {
        val updated = getList(ctx).map { if (it.id == id) it.copy(done = !it.done) else it }
        saveList(ctx, updated)
    }

    fun removeListItem(ctx: Context, id: String) {
        saveList(ctx, getList(ctx).filterNot { it.id == id })
    }

    fun clearList(ctx: Context) {
        saveList(ctx, emptyList())
    }

    /** يحفظ آخر فهرس رد في SharedPreferences لمنع تكرار نفس الرد مرتين متتاليتين */
    fun nextReply(ctx: Context, categoryKey: String, options: List<String>): String {
        if (options.isEmpty()) return ""
        if (options.size == 1) return options.first()
        val p = prefs(ctx)
        val prefKey = KEY_REPLY_PREFIX + categoryKey
        val prev = replyCache[categoryKey] ?: p.getInt(prefKey, -1)
        val candidates = options.indices.filter { it != prev }
        val chosen = candidates.random()
        replyCache[categoryKey] = chosen
        p.edit().putInt(prefKey, chosen).apply()
        return options[chosen]
    }

    /** يحفظ العناصر المعروضة في SharedPreferences ولا يكررها إلا بعد انتهاء القائمة كاملة */
    private fun nextUnseenIndex(ctx: Context, seenKey: String, lastKey: String, size: Int): Int {
        if (size <= 1) return 0
        val p = prefs(ctx)
        val lastIdx = p.getInt(lastKey, -1)
        val seen = mutableSetOf<Int>()
        val raw = p.getString(seenKey, null)
        if (!raw.isNullOrBlank()) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val v = arr.optInt(i, -1)
                    if (v in 0 until size) seen.add(v)
                }
            } catch (_: Exception) {
                seen.clear()
            }
        }
        var unseen = (0 until size).filter { it !in seen }
        if (unseen.isEmpty()) {
            seen.clear()
            unseen = (0 until size).filter { it != lastIdx }.ifEmpty { (0 until size).toList() }
        }
        val chosen = unseen.random()
        seen.add(chosen)
        val outArr = JSONArray()
        seen.forEach { outArr.put(it) }
        p.edit()
            .putString(seenKey, outArr.toString())
            .putInt(lastKey, chosen)
            .apply()
        return chosen
    }

    fun nextStory(ctx: Context): String {
        val idx = nextUnseenIndex(ctx, KEY_SEEN_STORIES, KEY_LAST_STORY, FamilyContent.shortStories.size)
        return FamilyContent.shortStories[idx]
    }

    fun nextRiddle(ctx: Context): Pair<String, String> {
        val idx = nextUnseenIndex(ctx, KEY_SEEN_RIDDLES, KEY_LAST_RIDDLE, FamilyContent.riddles.size)
        return FamilyContent.riddles[idx]
    }

    fun nextEnglishWord(ctx: Context): String {
        val idx = nextUnseenIndex(ctx, KEY_SEEN_WORDS, KEY_LAST_WORD, FamilyContent.dailyEnglishWords.size)
        return FamilyContent.dailyEnglishWords[idx]
    }
}

/**
 * الحراس الثلاثة (مفعّلة إجبارياً كطبقة فحص متسلسلة قبل تنفيذ أي أمر):
 * 1. حارس الفهم والتحقق من الأمر (مع تطبيع اللهجات DialectNormalizer)
 * 2. حارس الأمان والأوامر الحساسة (مع جدار الحماية الصارم StrictSafetyGuard ووضع الطفل)
 * 3. حارس الصلاحيات والبيئة
 */
object ThreeGuards {

    fun norm(input: String): String = DialectNormalizer.normalizeText(input)

    fun isOnline(ctx: Context): Boolean {
        return try {
            val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
            val hasTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            hasTransport && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    fun hasVoskModel(ctx: Context): Boolean {
        return try {
            val base = ctx.getExternalFilesDir(null) ?: return false
            val dir = File(base, Assistant.VOSK_MODEL_DIR)
            dir.exists() && dir.isDirectory && !dir.list().isNullOrEmpty()
        } catch (_: Exception) {
            false
        }
    }

    fun hasSpeechRecognizer(ctx: Context): Boolean {
        return try {
            SpeechRecognizer.isRecognitionAvailable(ctx)
        } catch (_: Exception) {
            false
        }
    }

    fun isAccessibilityEnabled(ctx: Context): Boolean {
        if (AmriService.instance != null) return true
        return try {
            val enabled = Settings.Secure.getString(
                ctx.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: ""
            enabled.contains(ctx.packageName, ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    private fun granted(ctx: Context, permission: String): Boolean {
        return ctx.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }

    fun evaluateGuard1Comprehension(rawText: String, customTriggers: List<String>): GuardCheckResult {
        val title = "الحارس الأول: الفهم والتحقق من الأمر"
        val cleaned = norm(rawText)
        if (cleaned.length < 2) {
            return GuardCheckResult(
                1, title, GuardOutcome.CLARIFY,
                "الأمر غير واضح أو قصير جداً. من فضلك أعد قوله بوضوح (مثل: افتح واتس أو ولع الكشاف)."
            )
        }

        // تمرير أي عبارة محظورة فوراً إلى الحارس الثاني الصارم لإعطاء رسالة الرفض الرسمية
        if (StrictSafetyGuard.check(rawText).blocked) {
            return GuardCheckResult(
                1, title, GuardOutcome.ALLOW,
                "تم فهم العبارة وتحويلها فوراً لجدار الحماية الصارم (الحارس الثاني)."
            )
        }

        val canonicalKey = DialectNormalizer.canonicalIntentKey(rawText)

        val vagueOnly = setOf(
            "افتح", "شغل", "طفي", "ولع", "اعمل", "سوي", "ارسل", "ابعت", "اتصل",
            "احذف", "امسح", "غير", "شي", "حاجه", "امم", "هاه", "يعني", "الوو", "فوت", "خش"
        )
        val words = cleaned.split(" ").filter { it.isNotBlank() }
        if (words.size == 1 && words.first() in vagueOnly) {
            return GuardCheckResult(
                1, title, GuardOutcome.CLARIFY,
                "الأمر «${rawText.trim()}» ناقص وغير محدد. وضّح ماذا تريد بالضبط (تطبيق، إعداد، أو شخص)."
            )
        }

        val conflictPairs = listOf(
            listOf("شغل", "ولع", "افتح", "تشغيل") to listOf("طفي", "سكر", "اقفل", "ايقاف", "اغلاق"),
            listOf("ارفع", "علي", "زود", "طول") to listOf("وطي", "خفض", "نقص", "قصر"),
            listOf("اكتم", "صامت") to listOf("فك الكتم", "شغل الصوت"),
            listOf("فعل") to listOf("عطل", "الغي")
        )
        for ((pos, neg) in conflictPairs) {
            val hasPos = pos.any { p -> cleaned.contains(p) }
            val hasNeg = neg.any { n -> cleaned.contains(n) }
            if (hasPos && hasNeg) {
                return GuardCheckResult(
                    1, title, GuardOutcome.CLARIFY,
                    "يوجد تعارض داخل الأمر (طلب تشغيل وإيقاف معاً). اختر إجراءً واحداً واضحاً حتى أنفّذه بدقة."
                )
            }
        }

        val supportedKeywords = listOf(
            "افتح", "فوت", "خش", "ادخل", "روح", "حل", "سكر", "اقفل", "اغلق", "شغل", "طفي", "ولع", "بند",
            "ضوي", "نور", "شعل", "كشاف", "فلاش", "ضو", "صوت", "اكتم", "كتم", "صامت", "اسكت", "وقف", "بس", "خلاص",
            "براكا", "باراكا", "ارفع", "وطي", "علي", "طول", "زود", "زيد", "خفض", "قصر", "نزل", "خفف", "ساعه", "وقت",
            "تاريخ", "يوم", "بطاريه", "شحن", "جو", "طقس", "واي فاي", "نت", "بلوتوث", "طيران",
            "سطوع", "اضاءه", "هزاز", "اهتزاز", "رنين", "اتصل", "مكالمه", "كلم", "دق", "رن",
            "خابر", "عيط", "صوب", "رساله", "ابعت", "ارسل", "واتس", "منبه", "مؤقت", "موقت", "تايمر",
            "عيرلي", "عير", "تذكير", "فكرني", "ذكرني", "نبهني", "دواء", "دوا", "فرن", "صحيني", "فزعني",
            "وضع النوم", "بدي انام", "عايز انام", "ابي انام", "وضع الدراسه", "وضع التوفير",
            "وضع الطفل", "وضع الكبار", "الطفل", "الكبار", "طفل", "كبار", "الغاء وضع الطفل", "الغاء وضع الكبار",
            "وفر بطاريه", "نوم", "دراسه", "توفير", "قائمه", "القائمه", "مشتريات", "مهام", "ضيف", "اضف", "سجل", "حط",
            "اقرا", "قرا", "قصه", "حكايه", "فزوره", "لغز", "حزوره", "كلمه انجليزي", "كلمه اليوم", "انجليزي",
            "اذكار", "اذكار الصباح", "اذكار المساء", "صباح", "مساء",
            "انزل", "اطلع", "مرر", "اسحب", "اقلب", "ارجع", "رجوع", "رجعني", "اخرج", "الرئيسيه", "طلعني",
            "اشعارات", "لقطه شاشه", "صور الشاشه", "سكرين شوت", "التطبيقات المفتوحه", "اكتب", "اضغط", "دوس", "اكبس",
            "انقر", "بحث", "ابحث", "دور", "فتش", "احذف", "امسح", "مسح", "ايقاف", "اعدادات",
            "ضبط", "مساعده", "ملاحظه", "يوتيوب", "فيس", "فيسبوك", "تيك", "انستا", "تليجرام",
            "تيليجرام", "تلغرام", "انستقرام", "خرايط", "خرائط", "كاميرا", "كروم", "بريف",
            "اله حاسبه", "الغي", "اسمع", "وقف الاستماع", "بطل تسمع", "علمك", "تعلم", "احفظ",
            "لما اقولك", "اذا قلت", "اوامري المحفوظه", "الاوامر المحفوظه", "الاوامر المخصصه",
            "كيف حالك", "كيفك", "شلونك", "ازيك", "اخبارك", "شكرا", "يعطيك العافيه", "تسلم",
            "نكته", "ضحكني", "نصيحه", "تحفيز", "حفزني", "شجعني", "من المطور", "مين المطور",
            "مرحبا", "هلا", "السلام عليكم", "صباح الخير", "مساء الخير", "باي", "مع السلامه",
            "كمان", "انسان", "روبوت", "مجسم", "عائم", "اه", "ايوه", "ايه", "اي", "نعم",
            "تمام", "طيب", "واخا", "ابشر", "لا", "فورمات", "اعاده تشغيل", "اعاده ضبط", "الغاء تثبيت",
            "open", "launch", "close", "exit", "turn on", "turn off", "flashlight", "battery",
            "time", "date", "call", "dial", "send", "message", "mute", "silence", "stop", "hush", "volume",
            "brightness", "vibrate", "wifi", "settings", "alarm", "timer", "reminder", "list", "story", "riddle",
            "scroll", "back", "home", "screenshot", "notifications", "recent", "search", "write", "type", "tap",
            "click", "press", "hello", "hi", "bye", "thanks", "joke", "advice", "motivate",
            "who made you", "stop listening", "shutdown", "restart", "delete", "erase", "wipe",
            "uninstall", "factory reset"
        )
        val matchesCustom = customTriggers.any { trig ->
            val t = norm(trig)
            t.isNotEmpty() && (cleaned == t || cleaned.contains(t) || t.contains(cleaned))
        }
        val isSupported = matchesCustom || canonicalKey.isNotEmpty() || supportedKeywords.any { cleaned.contains(norm(it)) }
        if (!isSupported) {
            return GuardCheckResult(
                1, title, GuardOutcome.CLARIFY,
                "لم أتمكن من مطابقة «${rawText.trim()}» مع أمر مدعوم حالياً. جرّب توضيح الأمر أو أضفه في «أوامري المخصّصة»."
            )
        }
        val normNote = DialectNormalizer.reportSummary(rawText)
        return GuardCheckResult(
            1, title, GuardOutcome.ALLOW,
            if (matchesCustom) "تمت مطابقة الأمر المخصّص ($normNote)."
            else "واضح ومطابق ($normNote)."
        )
    }

    fun evaluateGuard2Security(
        ctx: Context,
        rawText: String,
        confirmedByUser: Boolean
    ): GuardCheckResult {
        val title = "الحارس الثاني: الأمان والأوامر الحساسة"

        // جدار الحماية الصارم: رفض نهائي بدون إمكانية التجاوز بالتأكيد
        val strictVerdict = StrictSafetyGuard.check(rawText)
        if (strictVerdict.blocked) {
            return GuardCheckResult(
                2, title, GuardOutcome.BLOCK,
                "${strictVerdict.message} (${strictVerdict.category})"
            )
        }

        val n = norm(rawText)
        val intent = DialectNormalizer.canonicalIntentKey(rawText)

        // وضع الطفل: يقفل الروابط الخارجية والمكالمات والرسائل والمتصفحات والبحث
        if (FamilyStore.isKidMode(ctx)) {
            val isDisablingKid = (n.contains("الغي") || n.contains("الغاء") || n.contains("طفي") || n.contains("اطفي") || n.contains("سكر") || n.contains("اقفل") || n.contains("ايقاف")) && n.contains("طفل")
            if (isDisablingKid) {
                return if (!confirmedByUser) {
                    GuardCheckResult(
                        2, title, GuardOutcome.NEEDS_CONFIRM,
                        "إيقاف وضع الطفل يتطلب تأكيداً صريحاً من ولي الأمر."
                    )
                } else {
                    GuardCheckResult(2, title, GuardOutcome.ALLOW, "تم تأكيد إيقاف وضع الطفل.")
                }
            }
            val blockedByKidMode = intent == "call" ||
                n.contains("اتصل") || n.contains("مكالمه") || n.contains("دق") || n.contains("رن") ||
                n.contains("رساله") || n.contains("ابعت") || n.contains("ارسل") ||
                n.contains("ابحث") || n.contains("دور") || n.contains("فتش") ||
                n.contains("كروم") || n.contains("بريف") || n.contains("متصفح") ||
                n.contains("شو الجو") || n.contains("كيف الجو") || n.contains("الطقس") ||
                n.contains("http") || n.contains("www") || n.contains("search")
            if (blockedByKidMode) {
                return GuardCheckResult(
                    2, title, GuardOutcome.BLOCK,
                    "وضع الطفل مفعّل: الروابط الخارجية والبحث والمكالمات مقفلة لحماية الصغار."
                )
            }
        }

        val sensitiveGroups = listOf(
            "إغلاق أو إعادة تشغيل الجهاز" to listOf(
                "اغلاق الجهاز", "اطفاء الجهاز", "اطفي الجهاز", "قفل الهاتف",
                "اعاده تشغيل", "ايقاف التشغيل", "power off", "shutdown", "restart"
            ),
            "حذف أو مسح بيانات" to listOf(
                "احذف", "امسح", "مسح", "حذف", "فضي القائمه", "فرغ القائمه", "شطب القائمه",
                "فورمات", "الغاء تثبيت", "اعاده ضبط",
                "delete", "erase", "wipe", "uninstall", "factory reset"
            ),
            "إجراء مكالمة هاتفية" to listOf("اتصل", "مكالمه", "دق على", "رن على", "خابر", "call "),
            "إرسال رسالة أو محتوى" to listOf("ارسل", "ابعت", "ابعث", "رد على", "رساله", "send ", "sms", "message"),
            "تغيير إعدادات حساسة" to listOf(
                "وضع الطيران", "واي فاي", "بيانات الهاتف", "الموقع", "بلوتوث", "عدم الازعاج", "airplane", "wifi"
            )
        )
        val matchedRisk = sensitiveGroups.firstOrNull { (_, words) ->
            words.any { w ->
                val nw = norm(w)
                nw.isNotEmpty() && (n.contains(nw) || (w.endsWith(" ") && n.startsWith(nw)))
            }
        }
        if (matchedRisk != null && !confirmedByUser) {
            return GuardCheckResult(
                2, title, GuardOutcome.NEEDS_CONFIRM,
                "أمر حساس (${matchedRisk.first}): ممنوع التنفيذ المباشر قبل تأكيدك الصريح."
            )
        }
        return if (matchedRisk != null) {
            GuardCheckResult(2, title, GuardOutcome.ALLOW, "تم تأكيد الأمر الحساس (${matchedRisk.first}) صراحةً.")
        } else {
            GuardCheckResult(2, title, GuardOutcome.ALLOW, "آمن واجتاز جدار الحماية الصارم.")
        }
    }

    fun evaluateGuard3Environment(
        ctx: Context,
        rawText: String,
        requireMicForListen: Boolean = false
    ): GuardCheckResult {
        val title = "الحارس الثالث: الصلاحيات والبيئة"
        val n = norm(rawText)
        val intent = DialectNormalizer.canonicalIntentKey(rawText)
        val missing = mutableListOf<String>()

        if (requireMicForListen && !granted(ctx, Manifest.permission.RECORD_AUDIO)) {
            missing.add("صلاحية المايكروفون (RECORD_AUDIO)")
        }
        if ((intent == "call" || n.contains("اتصل") || n.contains("مكالمه") || n.contains("دق على") || n.contains("call")) &&
            !granted(ctx, Manifest.permission.READ_CONTACTS)
        ) {
            missing.add("صلاحية جهات الاتصال (READ_CONTACTS)")
        }
        val needsA11y = listOf(
            "انزل", "اطلع", "اضغط", "دوس", "اكبس", "انقر", "اكتب",
            "ارجع", "رجوع", "اخرج", "الرئيسيه", "لقطه شاشه", "صور الشاشه",
            "سكرين شوت", "اشعارات", "التطبيقات المفتوحه", "scroll", "tap", "click", "type", "screenshot"
        ).any { n.contains(norm(it)) }
        if (needsA11y && !isAccessibilityEnabled(ctx)) {
            missing.add("خدمة إمكانية الوصول (Accessibility)")
        }
        if (n.contains("مجسم") || n.contains("عائم")) {
            if (!Settings.canDrawOverlays(ctx)) missing.add("صلاحية الظهور فوق التطبيقات (Overlay)")
            if (Build.VERSION.SDK_INT >= 33 && !granted(ctx, Manifest.permission.POST_NOTIFICATIONS)) {
                missing.add("صلاحية الإشعارات (POST_NOTIFICATIONS)")
            }
        }
        if (missing.isNotEmpty()) {
            return GuardCheckResult(
                3, title, GuardOutcome.MISSING_REQUIREMENT,
                "نقص: ${missing.joinToString("، ")}. فعّلها من الإعدادات ثم أعد المحاولة."
            )
        }

        val online = isOnline(ctx)
        val voskReady = hasVoskModel(ctx)
        val srReady = hasSpeechRecognizer(ctx)
        val needsInternet = listOf("ابحث", "دور", "فتش", "بحث في جوجل", "شو الجو", "كيف الجو", "الطقس", "search", "google")
            .any { n.contains(norm(it)) }
        if (needsInternet && !online) {
            return GuardCheckResult(
                3, title, GuardOutcome.MISSING_REQUIREMENT,
                "أنت الآن بدون إنترنت؛ هذا الأمر يحتاج اتصالاً. يمكنك استخدام الميزات العائلية وأوامر أمري أوفلاين."
            )
        }
        val envText = when {
            online && srReady -> "جاهز · أونلاين (SpeechRecognizer)."
            voskReady -> "جاهز · أوفلاين (Vosk)."
            online -> "جاهز · متصل بالإنترنت."
            else -> "جاهز · أوفلاين محلياً."
        }
        return GuardCheckResult(3, title, GuardOutcome.ALLOW, envText)
    }

    private fun buildBriefLine(g1: GuardCheckResult, g2: GuardCheckResult?, g3: GuardCheckResult?): String {
        val parts = mutableListOf<String>()
        val icon = { o: GuardOutcome ->
            when (o) {
                GuardOutcome.ALLOW -> "✓"
                GuardOutcome.BLOCK -> "⛔"
                GuardOutcome.NEEDS_CONFIRM -> "⚠"
                GuardOutcome.CLARIFY -> "؟"
                GuardOutcome.MISSING_REQUIREMENT -> "!"
            }
        }
        parts.add("${icon(g1.outcome)} ح1:${g1.outcome.label}")
        if (g2 != null) parts.add("${icon(g2.outcome)} ح2:${g2.outcome.label}")
        if (g3 != null) parts.add("${icon(g3.outcome)} ح3:${g3.outcome.label}")
        return parts.joinToString("  |  ")
    }

    fun runPipeline(
        ctx: Context,
        rawCommand: String,
        confirmedByUser: Boolean,
        customTriggers: List<String>,
        requireMicForListen: Boolean = false
    ): ThreeGuardsReport {
        val normSummary = DialectNormalizer.reportSummary(rawCommand)
        val g1 = evaluateGuard1Comprehension(rawCommand, customTriggers)
        if (g1.outcome != GuardOutcome.ALLOW) {
            return ThreeGuardsReport(rawCommand, g1, null, null, false, g1.detail, normSummary, buildBriefLine(g1, null, null))
        }
        val g2 = evaluateGuard2Security(ctx, rawCommand, confirmedByUser)
        if (g2.outcome != GuardOutcome.ALLOW) {
            return ThreeGuardsReport(rawCommand, g1, g2, null, false, g2.detail, normSummary, buildBriefLine(g1, g2, null))
        }
        val g3 = evaluateGuard3Environment(ctx, rawCommand, requireMicForListen)
        if (g3.outcome != GuardOutcome.ALLOW) {
            return ThreeGuardsReport(rawCommand, g1, g2, g3, false, g3.detail, normSummary, buildBriefLine(g1, g2, g3))
        }
        return ThreeGuardsReport(
            rawCommand, g1, g2, g3, true,
            "وافق الحراس الثلاثة بالترتيب — جاهز للتنفيذ الآمن.",
            normSummary,
            buildBriefLine(g1, g2, g3)
        )
    }
}

class HumanIntentEngine(private val ctx: Context) {
    var confirmSensitive: () -> Boolean = { true }
    private var pending: (() -> String)? = null
    private var repeat: (() -> String)? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    val waiting get() = pending != null

    private val ok get() = Voice.pool("ok")
    private val opening get() = ok
    private val vol get() = ok
    private val scr get() = ok
    private val sorry get() = Voice.pool("retry")
    private val huh get() = sorry
    private var lastVolume = AudioManager.ADJUST_RAISE

    fun cancel() {
        pending = null
        mainHandler.removeCallbacksAndMessages(null)
    }

    private fun norm(s: String): String = DialectNormalizer.normalizeText(s)

    private fun digits(s: String): String = DialectNormalizer.normalizeDigits(s)

    private fun String.has(vararg words: String): Boolean =
        words.any { word -> this.contains(norm(word)) }

    private fun go(i: Intent, pool: List<String> = opening): String {
        return try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            OverlayService.instance?.onCommandSuccess()
            FamilyStore.nextReply(ctx, "ok_${Voice.lang}", pool)
        } catch (_: Exception) {
            FamilyStore.nextReply(ctx, "retry_${Voice.lang}", sorry)
        }
    }

    private fun result(done: Boolean, pool: List<String> = ok): String {
        if (done) OverlayService.instance?.onCommandSuccess()
        return if (done) FamilyStore.nextReply(ctx, "ok_${Voice.lang}", pool)
        else FamilyStore.nextReply(ctx, "retry_${Voice.lang}", sorry)
    }

    private fun service(f: (AmriService) -> Boolean, pool: List<String> = ok): String {
        return AmriService.instance?.let { result(f(it), pool) }
            ?: say("فعّلّي إمكانية الوصول من الإعدادات أول", "Turn on accessibility in settings first")
    }

    /** التأكيد للأوامر الحساسة مفعّل إجبارياً داخل الكود */
    private fun sensitive(question: String, action: () -> String): String {
        pending = action
        OverlayService.instance?.setMood(AvatarMood.CARING, 3200L)
        if (Voice.lang == "en") return "$question? Say yes or no"
        val prompts = listOf(
            "بس أتأكد، $question؟",
            "$question؟ احكيلي آه أو لأ",
            "قبل ما أعملها، $question؟",
            "للتأكيد فقط، متأكد بدك $question؟",
            "حابب أراجعك قبل التنفيذ: $question؟"
        )
        return FamilyStore.nextReply(ctx, "sensitive_confirm", prompts)
    }

    private fun say(ar: String, en: String): String = if (Voice.lang == "en") en else ar

    private val fuzzyCommandMap: List<Pair<List<String>, String>> = listOf(
        listOf("قديش الساعة", "اديش الساعة", "شحال الساعة", "الساعة كم", "الساعه كام", "كم الساعة", "شو الوقت", "ايش الوقت", "الوقت كام") to "الساعه",
        listOf("كم شحن البطارية", "قديش البطارية", "البطارية كام", "شحن الجوال", "نسبة الشحن", "البطاريه كم") to "بطاريه",
        listOf("شو الجو", "كيف الجو", "الجو ايه", "ايش الجو", "حالة الطقس", "شو الطقس") to "شو الجو",
        listOf("ولع الكشاف", "شغل الكشاف", "افتح الكشاف", "ضوي الفلاش", "نور الفلاش", "ولع الضو", "شغل الفلاش", "افتح الفلاش") to "ولع الضو",
        listOf("طفي الكشاف", "اقفل الكشاف", "سكر الكشاف", "طفي الفلاش", "اقفل الفلاش", "طفي الضو", "سكر الضو", "بند الضو") to "طفي الضو",
        listOf("علي الصوت", "ارفع الصوت", "طول الصوت", "زود الصوت", "اعلي الصوت") to "علي الصوت",
        listOf("وطي الصوت", "نزل الصوت", "خفض الصوت", "قصر الصوت", "اخفض الصوت") to "وطي الصوت",
        listOf("طفي الصوت", "اكتم الصوت", "كتم الصوت", "اسكت", "صامت", "سكت الصوت") to "صامت",
        listOf("افتح يوتيوب", "فوت على يوتيوب", "شغل يوتيوب", "افتح اليوتيوب") to "افتح يوتيوب",
        listOf("افتح واتس", "افتح واتساب", "فوت على واتس", "شغل واتساب", "افتح الواتس") to "افتح واتس",
        listOf("افتح الاعدادات", "فوت على الاعدادات", "افتح الضبط", "شغل الاعدادات") to "افتح اعدادات",
        listOf("افتح الكاميرا", "شغل الكاميرا", "صورني", "بدي اصور", "عايز اصور", "ابي اصور") to "افتح كاميرا",
        listOf("انزل لتحت", "اقلب لاسفل", "مرر لتحت", "اسحب لتحت", "نزل الشاشه") to "انزل",
        listOf("اطلع لفوق", "اقلب لاعلى", "مرر لفوق", "اسحب لفوق", "طلع الشاشه") to "اطلع",
        listOf("لقطة شاشة", "صور الشاشة", "سكرين شوت", "خذ لقطة شاشة") to "صور الشاشة",
        listOf("التطبيقات المفتوحة", "التطبيقات الاخيرة", "البرامج المفتوحة") to "التطبيقات المفتوحة",
        listOf("ارجع لورا", "رجعني", "خطوة لورا", "رجوع") to "ارجع",
        listOf("الصفحة الرئيسية", "اخرج برا", "اطلع برا", "سكر التطبيق", "اقفل التطبيق", "اغلق التطبيق") to "اخرج",
        listOf("كيف حالك", "كيفك", "شلونك", "ازيك", "اخبارك", "وش اخبارك", "عامل ايه", "شو اخبارك") to "كيف حالك",
        listOf("يعطيك العافية", "شكرا", "مشكور", "تسلم ايدك", "ما قصرت", "متشكر") to "شكرا",
        listOf("من المطور", "مين المطور", "مين صنعك", "مين برمجك", "من برمجك") to "من المطور",
        listOf("قول نكتة", "احكي نكتة", "ضحكني", "نكتة") to "نكتة",
        listOf("اعطيني نصيحة", "انصحني", "نصيحة") to "نصيحة",
        listOf("حفزني", "شجعني", "تحفيز") to "تحفيز"
    )

    private fun phraseCommand(said: String): String? {
        val cleaned = norm(said)
        val t = " $cleaned "
        fun any(vararg phrases: String) = phrases.any { " ${norm(it)} " in t }
        val exact = when {
            any("قديش الساعة", "اديش الساعة", "شحال الساعة", "الساعة قديش", "الساعة كم", "الساعه كام", "كم الساعة", "شو الوقت", "ايش الوقت", "الوقت كام", "كم الوقت", "قديش الوقت") -> "الساعه"
            any("شو الجو", "كيف الجو", "الجو كيف", "الجو ايه", "ايش الجو", "وش الجو", "شو الطقس", "كيف الطقس", "حالة الجو", "الطقس", "الطقس اليوم") -> "شو الجو"
            any("فوت على يوتيوب", "فوت علي يوتيوب", "فوت ع يوتيوب", "فوت يوتيوب", "شغل يوتيوب", "خش على يوتيوب", "خش يوتيوب", "افتح يوتيوب", "افتح اليوتيوب") -> "افتح يوتيوب"
            any("فوت على واتس", "فوت ع واتس", "خش على واتس", "خش واتساب", "افتح واتس", "افتح الواتس", "افتح واتساب", "فوت على واتساب", "شغل الواتس") -> "افتح واتس"
            any("فوت على الإعدادات", "فوت ع الإعدادات", "افتح الإعدادات", "افتح الاعدادات", "افتح الضبط", "خش على الاعدادات", "ادخل الاعدادات", "روح للاعدادات") -> "افتح اعدادات"
            any("افتح الكاميرا", "شغل الكاميرا", "افتح كاميرا", "بدي اصور", "عايز اصور", "ابي اصور", "صورني") -> "افتح كاميرا"
            any("اقلب لاسفل", "اقلب لتحت", "نزل تحت", "نزل لتحت", "مرر لاسفل", "مرر لتحت", "اسحب لتحت", "اسحب لاسفل", "انزل لتحت", "انزل تحت", "سكرول داون", "scroll down", "swipe down") -> "انزل"
            any("اقلب لاعلى", "اقلب لفوق", "طلع فوق", "طلع لفوق", "مرر لاعلى", "مرر لفوق", "اسحب لفوق", "اسحب لاعلى", "اطلع لفوق", "اطلع فوق", "سكرول اب", "scroll up", "swipe up") -> "اطلع"
            any("اغلق التطبيق", "سكر التطبيق", "اقفل التطبيق", "طلعني", "اطلع برا", "اخرج برا", "رجعني للرئيسية", "روح للرئيسية", "الصفحة الرئيسية", "close app", "close the app", "exit") -> "اخرج"
            any("اشعارات", "الاشعارات", "افتح الاشعارات", "نزل الاشعارات", "notifications") -> "اشعارات"
            any("لقطة شاشة", "لقطة للشاشة", "سكرين شوت", "صور الشاشة", "صورة للشاشة", "خذ لقطة", "screenshot", "screen shot") -> "صور الشاشة"
            any("التطبيقات المفتوحة", "التطبيقات الاخيرة", "البرامج المفتوحة", "recent apps", "open apps") -> "التطبيقات المفتوحة"
            any("من المطور", "مين المطور", "مين صنعك", "من صنعك", "مين برمجك", "من برمجك", "مين عملك", "who made you") -> "من المطور"
            any("كيف حالك", "كيفك", "شلونك", "ازيك", "عامل ايه", "شو اخبارك", "وش اخبارك", "اخبارك", "كيف الحال", "ايش اخبارك", "how are you") -> "كيف حالك"
            any("شكرا", "شكراً", "يعطيك العافية", "مشكور", "تسلم", "تسلم ايدك", "ما قصرت", "متشكر", "الله يرضى عليك", "يسلمو", "thanks", "thank you") -> "شكرا"
            any("نكتة", "قول نكتة", "احكي نكتة", "احكيلي نكتة", "ضحكني", "joke", "tell me a joke") -> "نكتة"
            any("نصيحة", "انصحني", "اعطيني نصيحة", "اديني نصيحة", "advice") -> "نصيحة"
            any("تحفيز", "حفزني", "شجعني", "كلام حلو", "motivate me") -> "تحفيز"
            any("وضع النوم", "نوم", "بدي انام", "عايز انام", "ابي انام", "وقت النوم", "تصبح على خير") -> "وضع النوم"
            any("وضع الدراسة", "دراسة", "وقت الدراسة") -> "وضع الدراسة"
            any("وضع الطفل", "طفل", "تفعيل وضع الطفل", "شغل وضع الطفل") -> "وضع الطفل"
            any("وضع الكبار", "كبار", "تفعيل وضع الكبار", "شغل وضع الكبار") -> "وضع الكبار"
            any("وضع التوفير", "توفير", "وفر بطارية", "وفر الشحن", "توفير الطاقة") -> "وضع التوفير"
            else -> null
        }
        if (exact != null) return exact

        if (cleaned.length in 3..34 && !cleaned.startsWith("افتح ") && !cleaned.startsWith("اكتب ") && !cleaned.startsWith("اتصل ")) {
            var bestCmd: String? = null
            var bestScore = 0.0
            for ((phrases, canonicalCmd) in fuzzyCommandMap) {
                for (p in phrases) {
                    val score = CustomCommandsStore.similarity(cleaned, norm(p))
                    if (score >= 0.76 && score > bestScore) {
                        bestScore = score
                        bestCmd = canonicalCmd
                    }
                }
            }
            if (bestCmd != null) return bestCmd
        }
        return null
    }

    private fun canonical(said: String): String {
        val s = said.trim()
        val first = s.substringBefore(' ').lowercase(Locale.ROOT)
        val firstNorm = norm(first)
        val rest = s.substringAfter(' ', "")
        if (firstNorm in listOf("ابحث", "دور", "فتش", "search")) return s
        if (firstNorm in listOf("اكتب", "type", "write")) {
            val searchPrefix = Regex("^(في خان[ةه] البحث|بخان[ةه] البحث|في البحث|بالبحث|in the search box|in search)(\\s+|$)")
            return "اكتب " + rest.replaceFirst(searchPrefix, "")
        }
        if (firstNorm in listOf("اضغط", "دوس", "اكبس", "كبس", "انقر", "tap", "click", "press")) return "اضغط $rest"
        if (firstNorm == "message") return "رسالة $rest"
        if (firstNorm in listOf("call", "dial", "كلم", "دق", "رن", "اتصل", "خابر", "عيط", "صوب")) return "اتصل $rest"
        if (pending == null) phraseCommand(s)?.let { return it }
        var t = " " + DialectNormalizer.normalizeCommand(s) + " "
        fun swap(to: String, vararg from: String) = from.forEach { t = t.replace(" ${norm(it)} ", " $to ") }
        swap("افتح", "open", "launch", "فوت على", "فوت علي", "فوت ع", "فوت", "خش على", "خش ع", "خش", "ادخل على", "ادخل", "روح على", "روح ل", "شغل", "حل")
        swap("كاميرا", "camera", "الكاميرا", "كميرا")
        swap("اعدادات", "settings", "الاعدادات", "الضبط", "اعدادت")
        swap("يوتيوب", "youtube", "اليوتيوب", "يوتوب", "يو تيوب")
        swap("واتس", "whatsapp", "واتساب", "الواتس", "الواتساب", "وتس", "واتس اب")
        swap("فيس", "facebook", "فيسبوك", "الفيس", "فيس بوك")
        swap("تيك", "tiktok", "تيكتوك", "تيك توك", "التيك توك")
        swap("انستا", "instagram", "انستغرام", "انستجرام", "الانستا")
        swap("تلغرام", "telegram", "تليجرام", "تلجرام", "تليغرام")
        swap("خرايط", "maps", "خرائط", "ماب", "خرايط جوجل", "جوجل ماب")
        swap("ولع الضو", "turn on the flashlight", "turn on flashlight", "flashlight on", "ولع الكشاف", "ضوي الفلاش", "ضوي الكشاف", "شغل الكشاف", "شغل الفلاش", "شغل الضو", "افتح الكشاف", "افتح الفلاش", "نور الفلاش", "نور الكشاف", "شعل الضو")
        swap("طفي الضو", "turn off the flashlight", "turn off flashlight", "flashlight off", "طفي الكشاف", "طفي الفلاش", "سكر الفلاش", "سكر الضو", "اقفل الكشاف", "اقفل الفلاش", "اغلق الكشاف", "بند الضو")
        swap("علي الصوت", "volume up", "louder", "طول الصوت", "زود الصوت", "زيد الصوت", "اعلي الصوت", "ارفع الصوت")
        swap("وطي الصوت", "volume down", "quieter", "قصر الصوت", "نزل الصوت", "خفض الصوت", "اخفض الصوت", "نقص الصوت")
        swap("صامت", "mute", "silence", "كتم", "اكتم", "سكت")
        swap("ارجع", "go back", "back", "رجعني", "رجوع")
        swap("اخرج", "go home", "home", "اطلع برا", "الرئيسيه")
        swap("انزل", "scroll down", "مرر لتحت", "اسحب لتحت")
        swap("اطلع", "scroll up", "مرر لفوق", "اسحب لفوق")
        swap("كمان", "more", "again", "مرة تانية", "مرره ثانيه", "تاني")
        swap("الساعه", "what time is it", "time", "قديش الساعة", "اديش الساعة", "شحال الساعة", "الساعة كم", "الساعه كام")
        swap("منبه", "alarm", "set alarm", "صحيني", "فزعني", "اضبط منبه")
        swap("اه", "yes", "yeah", "ايوه", "ايوة", "ايه", "اي", "يب", "صح", "طيب", "اكيد", "واخا", "ابشر")
        swap("لا", "no", "cancel", "لاء", "بلاش", "الغي", "كنسل", "مش بدي", "مو لازم")
        swap("مرحبا", "hello", "hi", "اهلين", "هلا", "يا هلا", "ازيك", "سلام", "الو")
        swap("باي", "bye", "goodbye", "مع السلامة", "في امان الله", "سلامات")
        swap("طفي", "اقفل", "اغلق", "سكر", "بند")
        swap("ولع", "انور", "نور", "ضوي", "شعل")
        if (" صوت" in t || "الصوت" in t) {
            if (listOf("نزل", "اخفض", "قصر", "خفض", "وطي", "قلل", "نقص").any { it in t }) return "وطي الصوت"
            if (listOf("ارفع", "زيد", "زود", "طول", "علي ").any { it in t }) return "علي الصوت"
        }
        return t.trim()
    }

    private fun parseDurationMs(normText: String): Long? {
        val d = digits(normText)
        return when {
            d.contains("نصف ساعه") || d.contains("نص ساعه") -> 30L * 60L * 1000L
            d.contains("ربع ساعه") -> 15L * 60L * 1000L
            d.contains("ساعتين") -> 120L * 60L * 1000L
            d.contains("دقيقتين") -> 2L * 60L * 1000L
            else -> {
                val secMatch = Regex("(\\d+)\\s*(?:ثانيه|ثواني|ث|sec|second|seconds)").find(d)
                if (secMatch != null) {
                    val v = secMatch.groupValues[1].toLongOrNull() ?: return null
                    if (v in 1..3600) return v * 1000L
                }
                val minMatch = Regex("(\\d+)\\s*(?:دقيقه|دقائق|دقايق|د|min|minute|minutes)").find(d)
                if (minMatch != null) {
                    val v = minMatch.groupValues[1].toLongOrNull() ?: return null
                    if (v in 1..720) return v * 60L * 1000L
                }
                val hrMatch = Regex("(\\d+)\\s*(?:ساعه|ساعات|hr|hour|hours)").find(d)
                if (hrMatch != null) {
                    val v = hrMatch.groupValues[1].toLongOrNull() ?: return null
                    if (v in 1..24) return v * 60L * 60L * 1000L
                }
                if (Regex("\\bساعه\\b").containsMatchIn(d) && !d.contains("الساعه")) 60L * 60L * 1000L
                else if (Regex("\\bدقيقه\\b").containsMatchIn(d)) 60L * 1000L
                else null
            }
        }
    }

    private fun parseClockTargetMs(normText: String): Long? {
        val d = digits(normText)
        val m = Regex("(?:الساعه|ساعه)\\s*(\\d{1,2})(?::(\\d{1,2})|\\s+(\\d{1,2}))?").find(d) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val min = m.groupValues[2].ifEmpty { m.groupValues[3] }.toIntOrNull() ?: 0
        if (h !in 0..23 || min !in 0..59) return null
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, h)
        cal.set(Calendar.MINUTE, min)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    private fun formatTimeRemaining(targetAtMs: Long): String {
        val diffMin = ((targetAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMin < 1L -> "أقل من دقيقة"
            diffMin == 1L -> "دقيقة واحدة"
            diffMin < 60L -> "$diffMin دقيقة"
            else -> {
                val h = diffMin / 60L
                val rem = diffMin % 60L
                if (rem == 0L) "$h ساعة" else "$h ساعة و$rem دقيقة"
            }
        }
    }

    private fun handleFamilyCommand(rawSaid: String, n: String, intent: String): String? {
        // 1. إيقاف التنبيه المتكرر عند قول "اسكت" / "وقف" / "بس" / "خلاص"
        if (Assistant.activeAlarmLabel != null && intent == "stop") {
            val stopped = Assistant.stopFamilyAlarm()
            OverlayService.instance?.onCommandSuccess()
            return say(
                FamilyStore.nextReply(
                    ctx, "alarm_stopped",
                    listOf(
                        "تمام، أوقفت تنبيه «$stopped».",
                        "حاضر، تم إيقاف «$stopped».",
                        "أبشر، سكتّ تنبيه «$stopped».",
                        "خلاص، وقفت تنبيه «$stopped».",
                        "تم إغلاق تنبيه «$stopped»، يومك سعيد!"
                    )
                ),
                "Stopped alarm '$stopped'."
            )
        }

        // 2. قائمة المشتريات والمهام الصوتية
        if (intent == "clear_list") {
            return sensitive(say("أمسح كل عناصر قائمة المشتريات والمهام", "Clear the entire list")) {
                FamilyStore.clearList(ctx)
                OverlayService.instance?.onCommandSuccess()
                say("تم مسح القائمة بالكامل.", "List cleared.")
            }
        }
        if (intent == "read_list") {
            val items = FamilyStore.getList(ctx).filterNot { it.done }
            OverlayService.instance?.onCommandSuccess()
            if (items.isEmpty()) {
                return say(
                    FamilyStore.nextReply(
                        ctx, "list_empty",
                        listOf(
                            "القائمة فارغة حالياً. تقدر تقولي: أضف حليب للقائمة.",
                            "ما في أي عناصر بالقائمة الآن.",
                            "قائمتك فاضية حالياً، بدك أضيف شي؟",
                            "لسّا ما أضفت إشي للقائمة.",
                            "القائمة نظيفة تماماً وما فيها مهام."
                        )
                    ),
                    "Your list is empty."
                )
            }
            val text = items.take(10).joinToString("، ") { it.text }
            return say("في القائمة ${items.size} عناصر: $text.", "You have ${items.size} items: $text.")
        }
        if (intent == "add_list" || n.has("للقائمه", "بالقائمه", "علي القائمه")) {
            val itemText = DialectNormalizer.normalizeLetters(rawSaid)
                .replace(Regex("^(?:أضف|اضف|ضيف|سجل|حط|زود|زيد|اكتب|add)\\s+", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s*(?:الي|إلي|الى|ل|في|على|علي|ب)?\\s*(?:ال)?قائم[ةه](?:\\s+المشتريات|\\s+المهام)?\\s*$"), "")
                .replace(Regex("\\s*(?:to list|to my list)$", RegexOption.IGNORE_CASE), "")
                .trim()
            if (itemText.isEmpty()) {
                return say("شو أضيف للقائمة؟", "What should I add to the list?")
            }
            if (StrictSafetyGuard.check(itemText).blocked) {
                OverlayService.instance?.onBlockedCommand()
                return StrictSafetyGuard.REFUSAL_MESSAGE
            }
            FamilyStore.addListItem(ctx, itemText)
            OverlayService.instance?.onCommandSuccess()
            return say(
                FamilyStore.nextReply(
                    ctx, "list_added",
                    listOf(
                        "تمام، أضفت «$itemText» للقائمة.",
                        "حاضر، صار «$itemText» موجود بالقائمة.",
                        "سجّلتلك «$itemText» في القائمة.",
                        "أبشر، حطيت «$itemText» على قائمتك.",
                        "تم حفظ «$itemText» في قائمة المشتريات والمهام."
                    )
                ),
                "Added '$itemText' to your list."
            )
        }

        // 3. تذكير الدواء والمؤقتات الصوتية المتعددة (فرن / دراسة / دواء)
        if (n.has("امسح المؤقتات", "الغاء المؤقتات", "احذف المؤقتات", "امسح التذكيرات")) {
            return sensitive(say("أمسح جميع المؤقتات والتذكيرات المحفوظة", "Clear all timers and reminders")) {
                FamilyStore.clearTimers(ctx)
                OverlayService.instance?.onCommandSuccess()
                say("تم مسح جميع المؤقتات والتذكيرات.", "All timers cleared.")
            }
        }
        if (n.has("شو المؤقتات", "اعرض المؤقتات", "عرض المؤقتات", "التذكيرات", "المؤقتات الحاليه")) {
            val timers = FamilyStore.getTimers(ctx)
            OverlayService.instance?.onCommandSuccess()
            if (timers.isEmpty()) {
                return say("ما في مؤقتات أو تذكيرات شغّالة الآن.", "No active timers right now.")
            }
            val desc = timers.take(5).joinToString("، ") { "${it.label} (بعد ${formatTimeRemaining(it.targetAtMs)})" }
            return say("المؤقتات الشغّالة: $desc.", "Active timers: $desc.")
        }

        val isMed = n.has("دواء", "الدواء", "دوا", "حبه الدواء")
        val isOven = n.has("فرن", "الفرن", "طبخ", "الاكل")
        val isStudyTimer = (n.has("دراسه", "مذاكره", "تركيز") && (n.has("مؤقت", "موقت", "عيرلي", "عير", "تايمر", "بعد") || Regex("\\d+").containsMatchIn(digits(n))))
        if (isMed || isOven || isStudyTimer || intent == "reminder" || intent == "timer") {
            val durMs = parseDurationMs(n)
            val clockMs = parseClockTargetMs(n)
            val targetMs = when {
                durMs != null -> System.currentTimeMillis() + durMs
                clockMs != null -> clockMs
                isStudyTimer -> System.currentTimeMillis() + 25L * 60L * 1000L
                isOven -> System.currentTimeMillis() + 20L * 60L * 1000L
                isMed -> {
                    val cal = Calendar.getInstance()
                    cal.set(Calendar.HOUR_OF_DAY, 20)
                    cal.set(Calendar.MINUTE, 0)
                    cal.set(Calendar.SECOND, 0)
                    if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
                    cal.timeInMillis
                }
                else -> return null
            }
            val (kind, label, repeatDaily) = when {
                isMed -> Triple("med", "موعد الدواء", true)
                isOven -> Triple("oven", "الفرن", false)
                isStudyTimer -> Triple("study", "جلسة الدراسة", false)
                else -> Triple("custom", "مؤقت", false)
            }
            FamilyStore.addTimer(ctx, label, kind, targetMs, repeatDaily)
            Assistant.refreshFamilyTimers()
            OverlayService.instance?.onCommandSuccess()
            val timeStr = SimpleDateFormat("h:mm a", Locale("ar")).format(Date(targetMs))
            return say(
                FamilyStore.nextReply(
                    ctx, "timer_set",
                    listOf(
                        "تمام، ضبطت تنبيه «$label» الساعة $timeStr (بعد ${formatTimeRemaining(targetMs)}). سأظل أنبّهك حتى تقول: اسكت.",
                        "حاضر، راح أذكّرك بـ «$label» الساعة $timeStr. قل اسكت لما تسمع التنبيه.",
                        "أبشر، مؤقت «$label» شغّال الآن لغاية الساعة $timeStr.",
                        "تم ضبط «$label» بعد ${formatTimeRemaining(targetMs)} (الساعة $timeStr).",
                        "اتفقنا! بنبّهك على «$label» الساعة $timeStr ولن أسكت حتى تقول اسكت."
                    )
                ),
                "Set '$label' alarm for $timeStr. Say stop to dismiss it."
            )
        }

        // 4. اختصارات كلمة واحدة: وضع الطفل / وضع الكبار (مع خيار الإيقاف)
        if (n.has("الغاء وضع الطفل", "الغي وضع الطفل", "اطفي وضع الطفل", "طفي وضع الطفل", "ايقاف وضع الطفل")) {
            return sensitive(say("أوقف وضع الطفل وأفتح الروابط والمكالمات", "Disable kid mode")) {
                FamilyStore.setKidMode(ctx, false)
                OverlayService.instance?.onCommandSuccess()
                say("تم إيقاف وضع الطفل.", "Kid mode disabled.")
            }
        }
        if (n.has("الغاء وضع الكبار", "الغي وضع الكبار", "اطفي وضع الكبار", "طفي وضع الكبار", "ايقاف وضع الكبار")) {
            FamilyStore.setElderMode(ctx, false)
            OverlayService.instance?.onCommandSuccess()
            return say("تم إيقاف وضع الكبار وإعادة الخط وسرعة الصوت للوضع العادي.", "Elder mode disabled.")
        }
        if (n == "طفل" || n.has("وضع الطفل")) {
            FamilyStore.setKidMode(ctx, true)
            OverlayService.instance?.setMood(AvatarMood.CARING, 2600L)
            return say(
                FamilyStore.nextReply(
                    ctx, "kid_on",
                    listOf(
                        "فعّلت وضع الطفل: تم قفل الروابط الخارجية والبحث والمكالمات لحماية الصغار.",
                        "وضع الطفل شغّال الآن! الصغار بأمان والروابط الخارجية مقفلة.",
                        "تمام، حطيت الجهاز على وضع الطفل وقفلنا الاتصال والبحث.",
                        "حاضر، صار أمري في وضع الطفل وجاهز للقصص والفوازير فقط.",
                        "تم تفعيل وضع الطفل بنجاح، وقت ممتع وآمن!"
                    )
                ),
                "Kid mode enabled: external links and calls are locked."
            )
        }
        if (n == "كبار" || n.has("وضع الكبار")) {
            FamilyStore.setElderMode(ctx, true)
            OverlayService.instance?.onCommandSuccess()
            return say(
                FamilyStore.nextReply(
                    ctx, "elder_on",
                    listOf(
                        "فعّلت وضع الكبار: الخط صار أكبر والصوت أبطأ وأوضح.",
                        "حاضر، كبّرت الخط وبطّأت الصوت عشان يكون أوضح وأريح.",
                        "وضع الكبار مفعّل الآن، كل شيء أكبر وأسهل للقراءة.",
                        "تمام، عدّلت الشاشة لخط كبير وصوت هادئ وواضح.",
                        "أبشر، وضع الكبار جاهز لراحتك!"
                    )
                ),
                "Elder mode enabled: larger text and slower, clearer voice."
            )
        }

        // 5. ترفيه وتعليم أوفلاين للصغار
        if (n.has("قصه", "حكايه", "story")) {
            OverlayService.instance?.setMood(AvatarMood.HAPPY, 2600L)
            return FamilyStore.nextStory(ctx)
        }
        if (n.has("فزوره", "لغز", "حزوره", "riddle")) {
            val (q, a) = FamilyStore.nextRiddle(ctx)
            OverlayService.instance?.setMood(AvatarMood.PLAYFUL, 2600L)
            return "فزورة: $q الجواب هو: $a"
        }
        if (n.has("كلمه انجليزي", "كلمه اليوم", "علمني انجليزي", "انجليزي")) {
            OverlayService.instance?.setMood(AvatarMood.HAPPY, 2600L)
            return FamilyStore.nextEnglishWord(ctx)
        }

        // 6. أذكار الصباح والمساء أوفلاين
        if (n.has("اذكار الصباح")) {
            OverlayService.instance?.setMood(AvatarMood.CARING, 2800L)
            return "أذكار الصباح: " + FamilyContent.morningAdhkar.take(3).joinToString(" — ")
        }
        if (n.has("اذكار المساء")) {
            OverlayService.instance?.setMood(AvatarMood.CARING, 2800L)
            return "أذكار المساء: " + FamilyContent.eveningAdhkar.take(3).joinToString(" — ")
        }
        if (n.has("اذكار")) {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val isMorning = hour < 15
            val list = if (isMorning) FamilyContent.morningAdhkar else FamilyContent.eveningAdhkar
            OverlayService.instance?.setMood(AvatarMood.CARING, 2800L)
            return (if (isMorning) "أذكار الصباح: " else "أذكار المساء: ") + list.take(3).joinToString(" — ")
        }

        return null
    }

    private fun handleTeachingCommand(rawSaid: String): String? {
        val cleaned = rawSaid.trim()
        val n = norm(cleaned)

        if (n.has("شو الاوامر المحفوظه", "اوامري المحفوظه", "الاوامر اللي علمتك", "ايش الاوامر المحفوظه", "الاوامر المخصصه")) {
            val all = CustomCommandsStore.getAll(ctx)
            if (all.isEmpty()) {
                return say("ما في أوامر مخصصة محفوظة لسّا. تقدر تقولي: لما أقولك س اعمل ص", "No custom commands saved yet")
            }
            val summary = all.take(6).joinToString("، ") { "${it.trigger} ← ${it.action}" }
            OverlayService.instance?.onCommandSuccess()
            return say("أوامرك المحفوظة: $summary", "Saved commands: $summary")
        }

        val deleteRegex = Regex("^(?:امسح|احذف|انسى|الغي)\\s+(?:امر|الأمر|الامر)\\s+(.+)$")
        deleteRegex.find(n)?.let { m ->
            val trig = m.groupValues[1].trim()
            return sensitive(say("أمسح الأمر المخصّص «$trig»", "Delete custom command '$trig'")) {
                if (CustomCommandsStore.remove(ctx, trig)) {
                    OverlayService.instance?.onCommandSuccess()
                    say("تمام، مسحت أمر «$trig».", "Removed custom command '$trig'.")
                } else {
                    say("ما لقيت أمر محفوظ باسم «$trig».", "Couldn't find command '$trig'.")
                }
            }
        }

        val teachPatterns = listOf(
            Regex("^(?:علمك|تعلم|احفظ(?:\\s+لي)?\\s+امر|ضيف\\s+امر)\\s+(?:لما\\s+اقولك?|اذا\\s+قلت(?:لك)?|ان\\s+قلت)?\\s*(.+?)\\s+(يعني|اعمل|نفذ|سوي|يسوي)\\s+(.+)$"),
            Regex("^(?:لما\\s+اقولك?|اذا\\s+قلت(?:لك)?)\\s+(.+?)\\s+(يعني|اعمل|نفذ|سوي|يسوي|افتح|شغل|ولع|طفي|ابحث|اتصل)\\s+(.+)$")
        )
        for (pattern in teachPatterns) {
            val match = pattern.find(n) ?: continue
            val trigger = match.groupValues[1].trim()
            val verb = match.groupValues[2].trim()
            val actionRaw = match.groupValues[3].trim()
            val action = if (verb in listOf("افتح", "شغل", "ولع", "طفي", "ابحث", "اتصل")) {
                "$verb $actionRaw"
            } else actionRaw

            if (trigger.length < 2 || action.length < 2) continue
            if (StrictSafetyGuard.check(trigger).blocked || StrictSafetyGuard.check(action).blocked) {
                OverlayService.instance?.onBlockedCommand()
                return StrictSafetyGuard.REFUSAL_MESSAGE
            }
            return if (CustomCommandsStore.save(ctx, trigger, action)) {
                OverlayService.instance?.onCommandSuccess()
                say("حاضر، حفظتها! لما تقولي «$trigger» راح أنفّذ «$action».", "Saved! '$trigger' will run '$action'.")
            } else {
                FamilyStore.nextReply(ctx, "retry_${Voice.lang}", sorry)
            }
        }
        return null
    }

    fun handle(said: String): String {
        // جدار الحماية الصارم قبل أي تقسيم أو مطابقة مخصصة أو تنفيذ
        val safety = StrictSafetyGuard.check(said)
        if (safety.blocked) {
            OverlayService.instance?.onBlockedCommand()
            return StrictSafetyGuard.REFUSAL_MESSAGE
        }

        // دعم الأوامر المركّبة البسيطة مثل: "افتح يوتيوب واكتب ... وابحث"
        if (pending == null && Regex("\\s+(ثم|وبعدين|بعدين|واكتب|وابحث)\\s+").containsMatchIn(said)) {
            val parts = said.split(Regex("\\s+(?:ثم|وبعدين|بعدين)\\s+"))
                .flatMap { part ->
                    val m = Regex("^(.*?)\\s+(واكتب)\\s+(.*?)(\\s+وابحث)?$").find(part.trim())
                    if (m != null) {
                        val list = mutableListOf<String>()
                        if (m.groupValues[1].isNotBlank()) list.add(m.groupValues[1].trim())
                        if (m.groupValues[3].isNotBlank()) list.add("اكتب " + m.groupValues[3].trim())
                        if (m.groupValues[4].isNotBlank()) list.add("اضغط بحث")
                        list
                    } else listOf(part.trim())
                }.filter { it.isNotBlank() }

            if (parts.size > 1) {
                var lastMsg = ""
                parts.forEachIndexed { idx, step ->
                    if (idx == 0) {
                        lastMsg = handleSingle(step, 0)
                    } else {
                        mainHandler.postDelayed({
                            val r = handleSingle(step, 0)
                            if (r.isNotEmpty()) Assistant.say(r)
                        }, idx * 1400L)
                    }
                }
                return lastMsg
            }
        }

        return handleSingle(said, 0)
    }

    private fun handleSingle(said: String, depth: Int): String {
        // تأكد من جدار الحماية الصارم لكل خطوة
        if (StrictSafetyGuard.check(said).blocked) {
            OverlayService.instance?.onBlockedCommand()
            return StrictSafetyGuard.REFUSAL_MESSAGE
        }

        val normSaid = norm(said)
        val intentKey = DialectNormalizer.canonicalIntentKey(said)

        // إيقاف فوري لأي تنبيه عائلي شغّال حتى قبل فحص pending
        if (Assistant.activeAlarmLabel != null && intentKey == "stop") {
            val stopped = Assistant.stopFamilyAlarm()
            OverlayService.instance?.onCommandSuccess()
            return say("تمام، أوقفت تنبيه «$stopped».", "Stopped alarm '$stopped'.")
        }

        if (pending == null && depth == 0) {
            handleTeachingCommand(said)?.let { return it }
            handleFamilyCommand(said, normSaid, intentKey)?.let { return it }
            CustomCommandsStore.findMatch(ctx, said)?.let { custom ->
                if (StrictSafetyGuard.check(custom.action).blocked) {
                    OverlayService.instance?.onBlockedCommand()
                    return StrictSafetyGuard.REFUSAL_MESSAGE
                }
                return handleSingle(custom.action, depth + 1)
            }
        } else if (pending == null && depth < 2) {
            handleFamilyCommand(said, normSaid, intentKey)?.let { return it }
            CustomCommandsStore.findMatch(ctx, said)?.let { custom ->
                if (!StrictSafetyGuard.check(custom.action).blocked) {
                    return handleSingle(custom.action, depth + 1)
                }
            }
        }

        val raw = canonical(said)
        val t = norm(raw)
        val words = t.split(" ").filter { it.isNotEmpty() }
        if (words.isEmpty()) return FamilyStore.nextReply(ctx, "retry_${Voice.lang}", huh)

        pending?.let { p ->
            pending = null
            if (words.any { it in listOf("اه", "ايوه", "ايه", "اي", "نعم", "اكيد", "تمام", "ماشي", "يلا", "طبعا", "طيب", "واخا", "ابشر") } && "لا" !in words && "لاء" !in words) {
                return p()
            }
            OverlayService.instance?.setMood(AvatarMood.NORMAL, 800L)
            return say("ولا يهمك، لغيتها", "No worries, cancelled")
        }

        // الكتابة أولاً حتى لا تتداخل مع أوامر أخرى
        if (words.first() == "اكتب") {
            val text = raw.trim().substringAfter(' ', "")
            if (text.isEmpty()) return say("شو أكتب؟", "What should I type?")
            val s = AmriService.instance ?: return noAccess
            val node = s.field() ?: return say("ما في خانة كتابة مفتوحة", "No text box is open")
            val write = {
                s.type(node, text) { done ->
                    if (!done || OverlayService.instance == null) Assistant.say(result(done, ok))
                }
            }
            val o = OverlayService.instance
            if (o == null) write() else {
                Assistant.say(FamilyStore.nextReply(ctx, "ok_${Voice.lang}", ok))
                o.visit(s.bounds(node), beside = true) { write() }
            }
            return ""
        }

        if (words.first() == "اضغط") {
            val label = raw.trim().split(" ").drop(1).dropWhile { norm(it) in listOf("علي", "زر", "ع") }.joinToString(" ")
            if (label.isEmpty()) return say("على شو أضغط؟", "Tap what?")
            val s = AmriService.instance ?: return noAccess
            val node = s.find(label, ::norm) ?: return say("مش شايف هالزر على الشاشة", "I can't see that button")
            val name = "$label ${node.text ?: ""} ${node.contentDescription ?: ""}"
            val press = {
                val n = s.find(label, ::norm)
                if (n == null) FamilyStore.nextReply(ctx, "retry_${Voice.lang}", sorry) else visit(s.bounds(n)) { result(s.click(n), ok) }
            }
            val risky = name.has(
                "ارسال", "ارسل", "حذف", "احذف", "دفع", "ادفع", "شراء", "اشتر", "اتصال", "تحويل", "نشر",
                "send", "delete", "pay", "buy", "call", "post", "transfer", "remove"
            )
            return if (risky) sensitive(say("أضغط على $label", "Tap $label"), press) else press()
        }

        if (StrictSafetyGuard.check(t).blocked) {
            OverlayService.instance?.onBlockedCommand()
            return StrictSafetyGuard.REFUSAL_MESSAGE
        }

        // حماية الأوامر الخطيرة على الجهاز والبيانات
        if (t.has("اغلاق الجهاز", "اطفاء الجهاز", "اطفي الجهاز", "اعاده تشغيل", "ايقاف التشغيل", "فورمات", "اعاده ضبط", "الغاء تثبيت", "factory reset", "shutdown", "restart")) {
            OverlayService.instance?.onBlockedCommand()
            return say("هذا الأمر حساس جداً ويؤثر على الجهاز أو البيانات، لحمايتك نفّذه بنفسك من إعدادات النظام.", "That sensitive system action must be done manually in device settings for your safety.")
        }

        if (t.has("وضع النوم") || t == "نوم") {
            ringer(AudioManager.RINGER_MODE_SILENT)
            torch(false)
            brightness(false)
            OverlayService.instance?.onCommandSuccess()
            return say(
                FamilyStore.nextReply(
                    ctx, "sleep_mode",
                    listOf(
                        "فعّلتلك وضع النوم: خفّفت الإضاءة، طفّيت الكشاف، وخليته صامت. تصبح على خير!",
                        "تصبح على خير! صار الهاتف صامت وإضاءته هادئة.",
                        "نوم العوافي! جهّزتلك وضع النوم بالكامل.",
                        "تم تفعيل وضع النوم، أحلام سعيدة!",
                        "حاضر، خففت الشاشة وطفيت الضو والصوت عشان تنام براحة."
                    )
                ),
                "Sleep mode enabled: dimmed screen, torch off, silent."
            )
        }
        if (t.has("وضع الدراسه") || t == "دراسه") {
            FamilyStore.addTimer(ctx, "جلسة الدراسة", "study", System.currentTimeMillis() + 25L * 60L * 1000L, false)
            Assistant.refreshFamilyTimers()
            ringer(AudioManager.RINGER_MODE_VIBRATE)
            OverlayService.instance?.onCommandSuccess()
            return say(
                FamilyStore.nextReply(
                    ctx, "study_mode",
                    listOf(
                        "فعّلتلك وضع الدراسة وبلّشت مؤقت تركيز 25 دقيقة. بالتوفيق!",
                        "جاهز للتركيز! شغّلتلك جلسة دراسة 25 دقيقة.",
                        "بالتوفيق بدراستك! الهاتف هزاز ومؤقت التركيز بدأ الآن.",
                        "وضع الدراسة مفعّل الآن، ركّز وخلّي الباقي عليّ.",
                        "بدأنا 25 دقيقة تركيز! رح أنبّهك بس يخلص الوقت."
                    )
                ),
                "Study mode enabled with a 25-minute focus timer."
            )
        }
        if (t.has("وضع التوفير") || t == "توفير") {
            torch(false)
            brightness(false)
            OverlayService.instance?.onCommandSuccess()
            return say(
                FamilyStore.nextReply(
                    ctx, "saver_mode",
                    listOf(
                        "فعّلتلك وضع التوفير: طفّيت الكشاف وخفّفت السطوع عشان تحفظ البطارية.",
                        "تم تشغيل وضع التوفير لحماية الشحن أطول وقت ممكن.",
                        "خفّفت الإضاءة وطفيت الكشاف عشان البطارية ترتاح.",
                        "حاضر، صار الجهاز في وضع توفير الطاقة.",
                        "أبشر، وفّرنا البطارية الآن!"
                    )
                ),
                "Battery saver routine done: dimmed screen and turned off torch."
            )
        }

        if (t.has("من المطور")) return "تم تطويري وبرمجتي بواسطة يزن نزار فايز أبو سنيمة."
        if (t.has("كيف حالك")) {
            return FamilyStore.nextReply(
                ctx, "how_are_you",
                listOf(
                    "تمام الحمد لله، وإنت كيفك؟",
                    "بخير دامك بخير يا غالي",
                    "منيح، جاهز لأي إشي بدك ياه",
                    "بأفضل حال، شكراً لسؤالك!",
                    "الحمد لله نشيط وجاهز أساعدك!"
                )
            )
        }
        if (t.has("شكرا")) {
            return FamilyStore.nextReply(
                ctx, "thanks",
                listOf(
                    "ولو، هاد واجبي",
                    "العفو، على راسي",
                    "تكرم عينك!",
                    "الله يعافيك، أنا بالخدمة دائماً",
                    "الشكر إلك، سعيد إني ساعدتك!"
                )
            )
        }
        if (t.has("نكته")) {
            return FamilyStore.nextReply(
                ctx, "joke",
                listOf(
                    "مرة واحد بخيل وقع بالبحر، صار يصيح: الحقوني ببلاش!",
                    "سألوا كسلان: ليش نايم بدري؟ قال: عشان أصحى متأخر براحتي",
                    "مرة تلفون زعل من الشاحن، قله: بطلت تعطيني طاقة إيجابية",
                    "واحد سأل صاحبه: ليش بتحكي مع الساعة؟ قال: بدي أضيّع وقتها زي ما ضيّعت وقتي",
                    "مرة دكتور أسنان تزوّج، كتب على الكرت: الدخول بدون حفر!",
                    "سألوا الجو ليش متقلب اليوم؟ قال: بتدرّب أكون مزاج إنسان!"
                )
            )
        }
        if (t.has("نصيحه")) {
            return FamilyStore.nextReply(
                ctx, "advice",
                listOf(
                    "اشرب ماي وريّح عيونك من الشاشة شوي",
                    "ابدأ بأصعب مهمة والباقي بيهون",
                    "نام منيح، بكرا بتفكر أوضح",
                    "لا تأجل مكالمة لحدا بتحبه",
                    "خذ نفس عميق ورتّب أولوياتك خطوة بخطوة",
                    "الاستمرار البسيط يومياً أقوى من حماس يوم واحد"
                )
            )
        }
        if (t.has("تحفيز")) {
            return FamilyStore.nextReply(
                ctx, "motivate",
                listOf(
                    "خطوة صغيرة اليوم أحسن من خطة كبيرة بتستنى",
                    "إنت قدها، كمّل ولا توقف!",
                    "التعب بيروح والإنجاز بيضل",
                    "ما في إشي بيجي مرة وحدة، استمر",
                    "ثق بنفسك، كل نجاح كبير بدأ بمحاولات صغيرة",
                    "أنت أقرب لهدفك مما تتخيّل، كمل!"
                )
            )
        }

        if (t.has("اشعارات")) return service({ it.performGlobalAction(A.GLOBAL_ACTION_NOTIFICATIONS) }, ok)
        if (t.has("التطبيقات المفتوحه")) return service({ it.performGlobalAction(A.GLOBAL_ACTION_RECENTS) }, ok)
        if (t.has("صور الشاشه")) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return service({ it.performGlobalAction(A.GLOBAL_ACTION_TAKE_SCREENSHOT) }, ok)
            }
            return say("لقطة الشاشة بدها أندرويد 9 أو أحدث", "Screenshots need Android 9 or newer")
        }
        if (t.has("انسان", "روبوت", "human", "robot")) {
            return say("أنا أمري، برنامج على تلفونك مش إنسان، بس حاضر إلك", "I'm Amri, an app on your phone, not a person")
        }
        if (words.size <= 3 && !t.has("منبه")) {
            if (t.has("مرحبا", "صباح الخير", "مسا الخير", "مساء الخير", "يا امري", "السلام عليكم")) return FamilyStore.nextReply(ctx, "ready_${Voice.lang}", Voice.pool("ready"))
            if (t.has("باي", "مع السلامه", "يعطيك العافيه")) return FamilyStore.nextReply(ctx, "bye_${Voice.lang}", Voice.pool("bye"))
        }
        if (t.has("خفف")) {
            repeat = { volume(AudioManager.ADJUST_LOWER) }
            return volume(AudioManager.ADJUST_LOWER)
        }
        if (words.first() in listOf("عليه", "ارفعه")) {
            repeat = { volume(lastVolume) }
            return volume(AudioManager.ADJUST_RAISE)
        }
        if (t.has("كمان")) repeat?.let { if (words.size <= 3) return it() }

        if (t.has("وقف الاستماع", "بطل تسمع", "stop listening")) {
            Assistant.setAuto(false)
            return say("وقّفت الاستماع", "Stopped listening")
        }
        if (words.first() in listOf("ابحث", "دور", "فتش", "search")) {
            if (FamilyStore.isKidMode(ctx)) {
                OverlayService.instance?.setMood(AvatarMood.CARING, 2400L)
                return say("وضع الطفل مفعّل: البحث والروابط الخارجية مقفلة الآن.", "Kid mode is active: search is locked.")
            }
            val q = raw.substringAfter("عن ", raw.substringAfter(' ', "")).trim()
            if (q.isEmpty()) return say("عن شو أبحث؟", "Search for what?")
            if (StrictSafetyGuard.check(q).blocked) {
                OverlayService.instance?.onBlockedCommand()
                return StrictSafetyGuard.REFUSAL_MESSAGE
            }
            val host = if (t.has("يوتيوب", "youtube")) "https://www.youtube.com/results?search_query=" else "https://www.google.com/search?q="
            return visit(null) { go(Intent(Intent.ACTION_VIEW, Uri.parse(host + Uri.encode(q)))) }
        }
        if (words.first() in listOf("اتصل", "رن")) {
            if (FamilyStore.isKidMode(ctx)) {
                OverlayService.instance?.setMood(AvatarMood.CARING, 2400L)
                return say("وضع الطفل مفعّل: المكالمات مقفلة الآن.", "Kid mode is active: calls are locked.")
            }
            var who = raw.substringAfter(' ', "").trim()
            listOf("على ", "علي ", "ع ", "ب ").forEach { who = who.removePrefix(it) }
            val typed = digits(who).filter { it.isDigit() || it == '+' }
            var n = typed
            if (typed.length < 3) {
                if (ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                    return say("اسمحلي أقرأ جهات الاتصال من الإعدادات", "Allow contacts access in settings")
                }
                n = contact(who) ?: (if (who.startsWith("ب")) contact(who.drop(1)) else null)
                    ?: return say("ما لقيت هالاسم", "I couldn't find that name")
            }
            val label = if (typed.length < 3) who else n
            return sensitive(say("أفتحلك الاتصال على $label", "Open the dialer for $label")) {
                go(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(n))))
            }
        }
        if (t.has("رساله")) {
            if (FamilyStore.isKidMode(ctx)) {
                OverlayService.instance?.setMood(AvatarMood.CARING, 2400L)
                return say("وضع الطفل مفعّل: إرسال الرسائل مقفل الآن.", "Kid mode is active: messages are locked.")
            }
            val body = raw.substringAfter("رسالة", raw.substringAfter("رساله", "")).trim()
            return sensitive(say("أجهّزلك الرسالة", "Prepare the message")) {
                go(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", body))
            }
        }

        if (t.has("الرئيسيه", "اخرج")) return service({ it.performGlobalAction(A.GLOBAL_ACTION_HOME) })
        if (words.first() in listOf("ارجع", "رجوع")) return service({ it.performGlobalAction(A.GLOBAL_ACTION_BACK) })
        if (t.has("انزل", "اطلع")) {
            val down = t.has("انزل")
            val f = { service({ it.scroll(down) }, scr) }
            repeat = f
            return f()
        }

        if (t.has("بطاريه", "شحن", "battery")) {
            val pct = ctx.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            OverlayService.instance?.onCommandSuccess()
            return if (pct in 0..100) say("الشحن $pct بالمية", "Battery is at $pct percent")
            else say("ما قدرت أقرأ نسبة البطارية حالياً", "Couldn't read battery level right now")
        }
        if (t.has("تاريخ", "date")) {
            OverlayService.instance?.onCommandSuccess()
            return say("اليوم ", "Today is ") + SimpleDateFormat("EEEE d MMMM yyyy", Locale(Voice.lang)).format(Date())
        }
        if (t.has("شو الجو", "كيف الجو", "الطقس")) {
            if (FamilyStore.isKidMode(ctx)) {
                return say("وضع الطفل مفعّل: الروابط الخارجية مقفلة الآن.", "Kid mode is active: external links are locked.")
            }
            return go(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode("الطقس اليوم"))))
        }
        if (t.has("سطوع", "اضاءه", "brightness")) return brightness(!t.has("وطي", "نزل", "خفف", "قلل", "down"))
        if (t.has("هزاز", "اهتزاز", "vibrate")) return ringer(AudioManager.RINGER_MODE_VIBRATE)
        if (t.has("صامت")) return ringer(AudioManager.RINGER_MODE_SILENT)
        if (t.has("رنين", "وضع عادي")) return ringer(AudioManager.RINGER_MODE_NORMAL)

        if (t.has("طفي الصوت", "اطفي الصوت", "سكر الصوت", "اسكت", "كتم", "اكتم") || words.any { it == "خلاص" || it == "بس" }) {
            return volume(AudioManager.ADJUST_MUTE)
        }
        if (t.has("علي الصوت", "ارفع الصوت", "علي صوت", "طول الصوت", "زود الصوت")) {
            return volume(AudioManager.ADJUST_RAISE).also { repeat = { volume(AudioManager.ADJUST_RAISE) } }
        }
        if (t.has("وطي", "خفض الصوت", "قصر الصوت")) {
            return volume(AudioManager.ADJUST_LOWER).also { repeat = { volume(AudioManager.ADJUST_LOWER) } }
        }

        if (t.has("ضو", "ضوي", "فلاش", "كشاف", "ولع")) {
            return torch(!t.has("طفي", "اطفي", "سكر", "اقفل", "بند"))
        }

        if (t.has("منبه")) {
            val nums = Regex("\\d+").findAll(digits(t)).map { it.value.toInt() }.toList()
            val h = nums.firstOrNull() ?: return go(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            val m = nums.getOrElse(1) { 0 }
            if (h > 23 || m > 59) return say("الوقت مش مزبوط، عيده؟", "That time isn't right, say it again?")
            return go(
                Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, h)
                    .putExtra(AlarmClock.EXTRA_MINUTES, m),
                ok
            )
        }

        if (t.has("الساعه", "الوقت", "قديش الساعه", "اديش الساعه", "الساعه كام", "شحال الساعه")) {
            OverlayService.instance?.onCommandSuccess()
            return say("الساعة هلأ ", "It's ") + SimpleDateFormat("h:mm a", Locale(Voice.lang)).format(Date())
        }

        if (t.has("افتح", "شغل")) {
            if (t.has("كاميرا")) return go(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            if (t.has("اعدادات")) return go(Intent(Settings.ACTION_SETTINGS))

            val apps = listOf(
                listOf("فيس", "facebook") to "com.facebook.katana",
                listOf("تيك", "tiktok") to "com.zhiliaoapp.musically",
                listOf("واتس", "وتس", "whatsapp") to "com.whatsapp",
                listOf("يوتيوب", "يوتوب", "youtube") to "com.google.android.youtube",
                listOf("انستا", "انستغرام", "انستجرام") to "com.instagram.android",
                listOf("تلغرام", "تليجرام", "تلجرام") to "org.telegram.messenger",
                listOf("خرايط", "خرائط", "ماب") to "com.google.android.apps.maps",
                listOf("بريف", "متصفح", "brave") to "com.brave.browser",
                listOf("كروم", "chrome") to "com.android.chrome"
            )
            var pkg = apps.firstOrNull { a -> a.first.any { t.contains(norm(it)) } }?.second
            var resolvedLabel = ""

            if (pkg == null) {
                val query = raw.replaceFirst(Regex("^(?:افتح|شغل)\\s+"), "").trim()
                val foundApp = resolveInstalledApp(query)
                if (foundApp != null) {
                    pkg = foundApp.first
                    resolvedLabel = foundApp.second
                }
            }

            if (pkg == null) return say("أي تطبيق قصدك؟", "Which app?")

            if (FamilyStore.isKidMode(ctx) && pkg in listOf("com.android.chrome", "com.brave.browser")) {
                return say("وضع الطفل مفعّل: المتصفحات والروابط الخارجية مقفلة الآن.", "Kid mode is active: browsers are locked.")
            }

            val pm = ctx.packageManager
            val label = resolvedLabel.ifEmpty {
                try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (_: Exception) {
                    pkg
                }
            }

            // الحارس الثاني (Execution Guard): فحص الحزمة والاسم قبل فتح أي تطبيق
            val pkgGuard = SecurityGuard.inspectPackageBeforeLaunch(pm, pkg, label)
            if (pkgGuard.blocked) {
                OverlayService.instance?.onBlockedCommand()
                return StrictSafetyGuard.REFUSAL_MESSAGE
            }

            val i = pm.getLaunchIntentForPackage(pkg)
                ?: return if (pkg == "com.brave.browser" && !FamilyStore.isKidMode(ctx)) {
                    go(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")))
                } else {
                    say("مش لاقيه على تلفونك", "It's not on your phone")
                }
            val icon = AmriService.instance?.let { s -> s.find(label, ::norm)?.let { s.bounds(it) } }
            return visit(icon) { go(i) }
        }
        return FamilyStore.nextReply(ctx, "retry_${Voice.lang}", huh)
    }

    private fun resolveInstalledApp(query: String): Pair<String, String>? {
        val nq = norm(query)
        if (nq.length < 2) return null
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = try {
            pm.queryIntentActivities(intent, 0)
        } catch (_: Exception) {
            return null
        }
        var best: Pair<String, String>? = null
        var bestScore = 0.0
        for (ri in apps) {
            val pkg = ri.activityInfo?.packageName ?: continue
            val label = ri.loadLabel(pm)?.toString() ?: continue
            val nl = norm(label)
            if (nl == nq) return pkg to label
            if (nl.contains(nq) && nq.length >= 3) {
                if (0.9 > bestScore) {
                    bestScore = 0.9
                    best = pkg to label
                }
            } else {
                val sim = CustomCommandsStore.similarity(nq, nl)
                if (sim >= 0.78 && sim > bestScore) {
                    bestScore = sim
                    best = pkg to label
                }
            }
        }
        return best
    }

    private val noAccess get() = say("فعّلّي إمكانية الوصول من الإعدادات أول", "Turn on accessibility in settings first")

    /** With the avatar on, animate first and speak afterwards (returns "") */
    private fun visit(target: Rect?, action: () -> String): String {
        val o = OverlayService.instance ?: return action()
        Assistant.say(FamilyStore.nextReply(ctx, "ok_${Voice.lang}", ok))
        o.visit(target) {
            val r = action()
            if (!Voice.isOk(r)) Assistant.say(r)
        }
        return ""
    }

    private fun contact(name: String): String? {
        val phone = ContactsContract.CommonDataKinds.Phone.NUMBER
        val title = ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
        val want = norm(name)
        if (want.isEmpty()) return null
        var partial: String? = null
        try {
            ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(title, phone), null, null, null
            )?.use {
                while (it.moveToNext()) {
                    val found = norm(it.getString(0) ?: continue)
                    if (found == want) return it.getString(1)
                    if (partial == null && found.contains(want)) partial = it.getString(1)
                }
            }
        } catch (_: Exception) {
            return null
        }
        return partial
    }

    private fun brightness(up: Boolean): String {
        if (!Settings.System.canWrite(ctx)) {
            go(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + ctx.packageName)))
            return say("اسمحلي أعدّل الإعدادات وعيد الأمر", "Allow changing settings, then ask again")
        }
        val r = ctx.contentResolver
        val now = Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS, 128)
        Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
        Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, (now + if (up) 60 else -60).coerceIn(10, 255))
        OverlayService.instance?.onCommandSuccess()
        return FamilyStore.nextReply(ctx, "ok_${Voice.lang}", ok)
    }

    private fun ringer(mode: Int): String {
        return try {
            val am = ctx.getSystemService(AudioManager::class.java) ?: return FamilyStore.nextReply(ctx, "retry_${Voice.lang}", sorry)
            am.ringerMode = mode
            OverlayService.instance?.onCommandSuccess()
            FamilyStore.nextReply(ctx, "ok_${Voice.lang}", ok)
        } catch (_: SecurityException) {
            go(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            say("اسمحلي بوضع عدم الإزعاج وعيد الأمر", "Allow Do Not Disturb access, then ask again")
        }
    }

    private fun volume(dir: Int): String {
        lastVolume = dir
        val am = ctx.getSystemService(AudioManager::class.java) ?: return FamilyStore.nextReply(ctx, "retry_${Voice.lang}", sorry)
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)
        OverlayService.instance?.onCommandSuccess()
        return FamilyStore.nextReply(ctx, "ok_${Voice.lang}", vol)
    }

    private fun torch(on: Boolean): String {
        return try {
            val cm = ctx.getSystemService(CameraManager::class.java) ?: return FamilyStore.nextReply(ctx, "retry_${Voice.lang}", sorry)
            val id = cm.cameraIdList.first {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            cm.setTorchMode(id, on)
            OverlayService.instance?.onCommandSuccess()
            FamilyStore.nextReply(ctx, "ok_${Voice.lang}", ok)
        } catch (_: Exception) {
            FamilyStore.nextReply(ctx, "retry_${Voice.lang}", sorry)
        }
    }
}
