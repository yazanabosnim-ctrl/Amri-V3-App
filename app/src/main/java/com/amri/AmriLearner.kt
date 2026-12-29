package com.amri.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.abs

/**
 * AmriLearner — ذاكرة تعلّم محلية مقيّدة بأسوار الحماية مع دعم تغيّر الروتين (Time Decay)
 * - تعمل أوفلاين 100% داخل مساحة التطبيق الخاصة (MODE_PRIVATE).
 * - تتعلّم فقط من الأوامر المعتمدة من الحراس الثلاثة والموجودة ضمن القائمة البيضاء.
 * - تتكيّف تلقائياً مع الروتين الجديد خلال أيام عبر التلاشي الزمني وسقف التكرار.
 */
object AmriLearner {
    private const val PREFS = "amri_learner_sandbox"
    private const val KEY_EVENTS = "routine_events_json"
    private const val MAX_EVENTS = 250
    private const val MAX_COUNT_CAP = 15 // سقف يمنع الروتين القديم من السيطرة للأبد
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    private val ALLOWED_WHITELIST = setOf(
        "وضع النوم",
        "وضع الدراسة",
        "وضع التوفير",
        "وضع الكبار",
        "اقرأ القائمة",
        "أذكار الصباح",
        "أذكار المساء",
        "قصة",
        "فزورة",
        "كلمة إنجليزي",
        "قديش الساعة",
        "كم شحن البطارية",
        "ولع الكشاف",
        "طفي الضو",
        "طفي الصوت"
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun recordApprovedCommand(ctx: Context, command: String, report: ThreeGuardsReport) {
        if (!report.approved) return
        val clean = command.trim()
        if (clean !in ALLOWED_WHITELIST) return

        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val day = cal.get(Calendar.DAY_OF_WEEK)

        val arr = loadArray(ctx)
        val updated = JSONArray()
        var found = false

        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val lastAt = o.optLong("lastAt", now)
            // حذف السجلات القديمة جداً (أكثر من 30 يوماً بدون استخدام)
            if (now - lastAt > 30L * DAY_MS) continue

            if (o.optString("cmd") == clean && o.optInt("hour") == hour && o.optInt("day") == day) {
                val newCount = (o.optInt("count", 1) + 1).coerceAtMost(MAX_COUNT_CAP)
                o.put("count", newCount)
                o.put("lastAt", now)
                found = true
            }
            updated.put(o)
        }

        if (!found) {
            updated.put(
                JSONObject()
                    .put("cmd", clean)
                    .put("hour", hour)
                    .put("day", day)
                    .put("count", 1)
                    .put("lastAt", now)
            )
        }

        val trimmed = JSONArray()
        val start = (updated.length() - MAX_EVENTS).coerceAtLeast(0)
        for (i in start until updated.length()) trimmed.put(updated.get(i))

        prefs(ctx).edit().putString(KEY_EVENTS, trimmed.toString()).apply()
    }

    /**
     * يرجع أفضل 3 اقتراحات بناءً على: حداثة الاستخدام (الأهم) + توافق الساعة + توافق اليوم
     */
    fun getSmartSuggestions(ctx: Context, limit: Int = 3): List<String> {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        val nowHour = cal.get(Calendar.HOUR_OF_DAY)
        val nowDay = cal.get(Calendar.DAY_OF_WEEK)
        val arr = loadArray(ctx)

        val scores = mutableMapOf<String, Double>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val cmd = o.optString("cmd", "")
            if (cmd !in ALLOWED_WHITELIST) continue

            val lastAt = o.optLong("lastAt", now)
            val ageDays = ((now - lastAt).coerceAtLeast(0L)).toDouble() / DAY_MS.toDouble()
            if (ageDays > 30.0) continue

            val hour = o.optInt("hour", -1)
            val day = o.optInt("day", -1)
            val count = o.optInt("count", 1).coerceAtMost(MAX_COUNT_CAP)

            // معامل التلاشي الزمني: الحديث = 1.0، بعد أسبوعين = 0.5، بعد 3 أسابيع = 0.25
            val recencyMultiplier = when {
                ageDays <= 3.0 -> 1.25
                ageDays <= 7.0 -> 1.0
                ageDays <= 14.0 -> 0.65
                else -> 0.35
            }

            val hourBonus = if (hour == nowHour) 5.0 else if (abs(hour - nowHour) == 1) 2.0 else 0.0
            val dayBonus = if (day == nowDay) 2.0 else 0.0
            val total = (count.toDouble() + hourBonus + dayBonus) * recencyMultiplier
            scores[cmd] = (scores[cmd] ?: 0.0) + total
        }

        return scores.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
    }

    fun clearMemory(ctx: Context) {
        prefs(ctx).edit().remove(KEY_EVENTS).apply()
    }

    private fun loadArray(ctx: Context): JSONArray {
        val raw = prefs(ctx).getString(KEY_EVENTS, null) ?: return JSONArray()
        return try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
    }
}
