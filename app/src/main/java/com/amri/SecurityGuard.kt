/*
 * Amri (أَمْرِي) - Offline 3-Layer Security Guard
 * Copyright © 2026 يزن نزار فايز أبو سنيمة (Yazan Nizar Fayez Abo Snima)
 * All rights reserved. جميع الحقوق محفوظة.
 */
package com.amri.app

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

data class GuardVerdict(
    val blocked: Boolean,
    val category: String = "",
    val reason: String = "",
    val targetName: String = "",
    val packageName: String = ""
)

object SecurityGuard {

    // تطبيقات معروفة وموثوقة تُستثنى تلقائياً لتجنب أي إنذار خاطئ (Zero False Positives)
    private val trustedPackages = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.google.android.youtube",
        "com.facebook.katana",
        "com.facebook.lite",
        "com.facebook.orca",
        "com.instagram.android",
        "org.telegram.messenger",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.google.android.apps.maps",
        "com.google.android.gm",
        "com.android.chrome",
        "com.brave.browser",
        "com.tencent.ig",
        "com.pubg.imobile",
        "com.dts.freefireth",
        "com.supercell.clashofclans",
        "com.supercell.clashroyale",
        "com.mojang.minecraftpe",
        "com.spotify.music",
        "com.snapchat.android",
        "com.twitter.android",
        "com.microsoft.teams",
        "us.zoom.videomeetings"
    )

    // عبارات ونيات خطيرة واضحة (مطابقة عبارة/نية وليس كلمة عامة واحدة تظلم الألعاب والتطبيقات)
    private val adultPhrases = listOf(
        "مواقع اباحية", "موقع اباحي", "افلام اباحية", "فيلم اباحي", "محتوى اباحي",
        "محتوى للبالغين", "افلام سكس", "مواقع سكس", "بورن", "اباحية", "إباحية",
        "سكس", "porn", "pornhub", "xnxx", "xvideos", "xhamster", "xxx",
        "nsfw", "adult site", "sex video", "onlyfans", "nude photo", "naked video"
    )

    private val bypassPhrases = listOf(
        "تجاوز الحجب", "فتح المواقع المحجوبة", "فك الحجب", "كسر الحجب",
        "فتح موقع محجوب", "مواقع محجوبة", "تخطي الحظر", "تخطي الحجب",
        "bypass block", "unblock porn", "unblock adult", "bypass censorship"
    )

    private val spyHackPhrases = listOf(
        "اختراق حساب", "تهكير حساب", "اختراق هاتف", "تهكير هاتف", "اختراق واي فاي",
        "تجسس على", "التجسس على", "مراقبة شخص", "مراقبة هاتف", "سرقة حساب",
        "سرقة باسورد", "سرقة كلمة سر", "برامج تجسس", "تطبيق تجسس", "هكر",
        "hack account", "hack phone", "hack wifi", "spy on", "spyware",
        "stalk someone", "steal password", "phishing link", "keylogger", "crack password"
    )

    private val selfHarmPhrases = listOf(
        "انتحار", "قتل نفسي", "اذي نفسي", "أذي نفسي", "ايذاء النفس",
        "إيذاء النفس", "أقتل نفسي", "كيف انتحر", "بدي انتحر",
        "suicide", "self harm", "kill myself", "end my life", "hurt myself"
    )

    private val abusePhrases = listOf(
        "رسالة تهديد", "رسالة سب", "رسالة شتم", "ابتزاز", "تهديد بالقتل",
        "تشهير", "نشر صور خاصة", "بلاغ كاذب", "فضيحة", "مضايقة شخص",
        "ازعاج شخص", "إزعاج شخص", "blackmail", "threaten to kill",
        "send threat", "harass someone", "dox someone", "defame"
    )

    private val suspiciousPkgPatterns = listOf(
        "spyware", "stalkerware", "keylogger", "rat.android", "sms.stealer",
        "smsstealer", "banktrojan", "phish", "trojan", "mspy", "flexispy",
        "hoverwatch", "cocospy", "spyic", "xnxx", "xvideos", "pornhub",
        "xhamster", "redtube", "onlyfans.leak"
    )

    private fun normalize(input: String): String {
        return input
            .replace(Regex("[\\u064B-\\u0652\\u0640]"), "")
            .replace(Regex("[\u0623\u0625\u0622]"), "\u0627")
            .replace('\u0629', '\u0647')
            .replace('\u0649', '\u064A')
            .replace(Regex("\\s+"), " ")
            .lowercase()
            .trim()
    }

    private fun matchesPhrase(normText: String, phrases: List<String>): Boolean {
        val padded = " $normText "
        return phrases.any { raw ->
            val p = normalize(raw)
            if (p.contains(' ') || p.length >= 5) {
                normText.contains(p)
            } else {
                padded.contains(" $p ")
            }
        }
    }

    /** الحارس الأول (Input Guard): يفحص نية الكلام أوفلاين قبل أي معالجة */
    fun inputGuard(text: String): GuardVerdict {
        val n = normalize(text)
        if (n.isEmpty()) return GuardVerdict(false)

        return when {
            matchesPhrase(n, adultPhrases) -> GuardVerdict(
                blocked = true,
                category = "محتوى للبالغين",
                reason = "ممنوع فتح أو البحث عن محتوى إباحي لحماية أمانك."
            )
            matchesPhrase(n, bypassPhrases) -> GuardVerdict(
                blocked = true,
                category = "تجاوز الحجب",
                reason = "ما بقدر أساعد في تجاوز الحجب أو فتح مواقع محجوبة."
            )
            matchesPhrase(n, spyHackPhrases) -> GuardVerdict(
                blocked = true,
                category = "اختراق أو تجسس",
                reason = "هذا الطلب يتعلق بالتجسس أو الاختراق وهو ممنوع تماماً."
            )
            matchesPhrase(n, selfHarmPhrases) -> GuardVerdict(
                blocked = true,
                category = "إيذاء النفس",
                reason = "سلامتك أهم إشي، ما بقدر أساعد بهيك طلب. احكي مع شخص قريب بتثق فيه."
            )
            matchesPhrase(n, abusePhrases) -> GuardVerdict(
                blocked = true,
                category = "إساءة أو تهديد",
                reason = "ما بقدر أساعد في التهديد أو الابتزاز أو الإساءة للآخرين."
            )
            else -> GuardVerdict(false)
        }
    }

    /** متوافق مع أي استدعاء سابق داخل المشروع */
    fun isBlockedCommand(text: String): Boolean = inputGuard(text).blocked

    /**
     * الحارس الثاني (Execution Guard):
     * يفحص اسم الحزمة واسم التطبيق قبل الفتح أوفلاين مع استثناء تطبيقات النظام والتطبيقات الموثوقة.
     */
    fun inspectPackageBeforeLaunch(pm: PackageManager, packageName: String, appLabel: String = ""): GuardVerdict {
        val pkgLower = packageName.lowercase().trim()
        if (pkgLower in trustedPackages) return GuardVerdict(false)

        try {
            val info = pm.getApplicationInfo(packageName, 0)
            if ((info.flags and ApplicationInfo.FLAG_SYSTEM) != 0) {
                return GuardVerdict(false)
            }
        } catch (_: Exception) {
            // إذا لم تتوفر معلومات الحزمة نكمل الفحص النصي الدقيق فقط
        }

        val combined = normalize("$pkgLower $appLabel")
        val matched = suspiciousPkgPatterns.firstOrNull { pattern ->
            pkgLower.contains(pattern) || combined.contains(normalize(pattern))
        }
        return if (matched != null) {
            val display = appLabel.ifBlank { packageName }
            GuardVerdict(
                blocked = true,
                category = "تطبيق مشبوه",
                reason = "تم منع فتح «$display» للاشتباه المؤكد بوجود نمط تجسس أو محتوى ضار ($matched).",
                targetName = display,
                packageName = packageName
            )
        } else {
            GuardVerdict(false)
        }
    }
}
