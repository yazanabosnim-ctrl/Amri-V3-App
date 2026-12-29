/*
 * Amri (أَمْرِي) - Android Voice Assistant
 * Copyright © 2026 يزن نزار فايز أبو سنيمة (Yazan Nizar Fayez Abo Snima)
 * All rights reserved. جميع الحقوق محفوظة.
 */
package com.amri.app

import android.accessibilityservice.AccessibilityService as A
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.provider.ContactsContract
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HumanIntentEngine(private val ctx: Context) {
    var confirmSensitive: () -> Boolean = { true }
    private var pending: (() -> String)? = null
    private var repeat: (() -> String)? = null
    val waiting get() = pending != null

    private val ok get() = Voice.pool("ok")
    private val opening get() = ok
    private val vol get() = ok
    private val scr get() = ok
    private val sorry get() = Voice.pool("retry")
    private val huh get() = sorry
    private var lastVolume = AudioManager.ADJUST_RAISE
    fun cancel() { pending = null }

    private fun norm(s: String): String {
        return s.replace(Regex("[\\u064B-\\u0652\\u0640]"), "")
            .replace(Regex("[\u0623\u0625\u0622]"), "\u0627")
            .replace('\u0629', '\u0647')
            .replace('\u0649', '\u064A')
            .lowercase().trim()
    }

    private fun digits(s: String): String {
        return s.map { c -> if (c in '\u0660'..'\u0669') '0' + (c - '\u0660') else c }.joinToString("")
    }

    private fun String.has(vararg words: String): Boolean {
        return words.any { word -> this.contains(norm(word)) }
    }
    private fun go(i: Intent, pool: List<String> = opening) = try {
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); pool.random()
    } catch (e: Exception) { sorry.random() }
    private fun result(done: Boolean, pool: List<String> = ok) = if (done) pool.random() else sorry.random()
    private fun service(f: (AmriService) -> Boolean, pool: List<String> = ok) =
        AmriService.instance?.let { result(f(it), pool) } ?: say("فعّلّي إمكانية الوصول من الإعدادات أول", "Turn on accessibility in settings first")

    private fun sensitive(question: String, action: () -> String): String {
        if (!confirmSensitive()) return action()
        pending = action
        if (Voice.lang == "en") return "$question? Say yes or no"
        return listOf("بس أتأكد، $question؟", "$question؟ احكيلي آه أو لأ", "قبل ما أعملها، $question؟").random()
    }

    private fun say(ar: String, en: String) = if (Voice.lang == "en") en else ar

    private fun phraseCommand(said: String): String? {
        val t = " " + norm(said) + " "
        fun any(vararg phrases: String) = phrases.any { " ${norm(it)} " in t }
        return when {
            any("اقلب لاسفل", "اقلب لتحت", "نزل تحت", "نزل لتحت", "مرر لاسفل", "مرر لتحت", "اسحب لتحت", "اسحب لاسفل", "انزل لتحت", "scroll down", "swipe down") -> "انزل"
            any("اقلب لاعلى", "اقلب لفوق", "طلع فوق", "طلع لفوق", "مرر لاعلى", "مرر لفوق", "اسحب لفوق", "اسحب لاعلى", "اطلع لفوق", "scroll up", "swipe up") -> "اطلع"
            any("اغلق التطبيق", "سكر التطبيق", "اقفل التطبيق", "طلعني", "close app", "close the app", "exit") -> "اخرج"
            any("اشعارات", "الاشعارات", "notifications") -> "اشعارات"
            any("لقطة شاشة", "لقطة للشاشة", "سكرين شوت", "صور الشاشة", "صورة للشاشة", "screenshot", "screen shot") -> "صور الشاشة"
            any("التطبيقات المفتوحة", "التطبيقات الاخيرة", "recent apps", "open apps") -> "التطبيقات المفتوحة"
            any("من المطور", "مين المطور", "مين صنعك", "من صنعك", "مين برمجك", "من برمجك", "who made you") -> "من المطور"
            any("كيف حالك", "كيفك", "شلونك", "ازيك", "كيف الحال", "how are you") -> "كيف حالك"
            any("شكرا", "شكراً", "يعطيك العافية", "مشكور", "تسلم", "thanks", "thank you") -> "شكرا"
            any("نكتة", "joke", "tell me a joke") -> "نكتة"
            any("نصيحة", "انصحني", "advice") -> "نصيحة"
            any("تحفيز", "حفزني", "شجعني", "motivate me") -> "تحفيز"
            else -> null
        }
    }

    /** Maps English and dialect synonyms to one canonical Arabic command */
    private fun canonical(said: String): String {
        val s = said.trim()
        val first = s.substringBefore(' ').lowercase()
        val rest = s.substringAfter(' ', "")
        if (first in listOf("ابحث", "دور", "search")) return s
        if (first in listOf("اكتب", "type", "write")) {
            val searchPrefix = Regex("^(في خان[ةه] البحث|بخان[ةه] البحث|في البحث|بالبحث|in the search box|in search)(\\s+|$)")
            return "اكتب " + rest.replaceFirst(searchPrefix, "")
        }
        if (first in listOf("اضغط", "دوس", "tap", "click", "press")) return "اضغط $rest"
        if (first == "message") return "رسالة $rest"
        if (first in listOf("call", "dial", "كلم", "كلّم", "دق", "رن", "اتصل")) return "اتصل $rest"
        // Skipped while waiting for yes/no, so the answer is not replaced
        if (pending == null) phraseCommand(s)?.let { return it }
        var t = " " + norm(s) + " "
        fun swap(to: String, vararg from: String) = from.forEach { t = t.replace(" ${norm(it)} ", " $to ") }
        swap("افتح", "open", "launch"); swap("كاميرا", "camera"); swap("اعدادات", "settings")
        swap("يوتيوب", "youtube"); swap("واتس", "whatsapp"); swap("فيس", "facebook"); swap("تيك", "tiktok")
        swap("انستا", "instagram"); swap("تلغرام", "telegram"); swap("خرايط", "maps")
        swap("ولع الضو", "turn on the flashlight", "turn on flashlight", "flashlight on")
        swap("طفي الضو", "turn off the flashlight", "turn off flashlight", "flashlight off")
        swap("علي الصوت", "volume up", "louder"); swap("وطي الصوت", "volume down", "quieter"); swap("صامت", "mute", "silence")
        swap("ارجع", "go back", "back"); swap("اخرج", "go home", "home"); swap("انزل", "scroll down"); swap("اطلع", "scroll up")
        swap("كمان", "more", "again"); swap("الساعه", "what time is it", "time"); swap("منبه", "alarm", "set alarm")
        swap("اه", "yes", "yeah"); swap("لا", "no", "cancel"); swap("مرحبا", "hello", "hi"); swap("باي", "bye", "goodbye")
        swap("طفي", "اقفل", "اغلق", "سكر"); swap("ولع", "انور", "نور", "شغل الضو")
        if (" صوت" in t || "الصوت" in t) {
            if (listOf("نزل", "اخفض", "قصر", "خفض").any { it in t }) return "وطي الصوت"
            if (listOf("ارفع", "زيد", "علي ").any { it in t }) return "علي الصوت"
        }
        return t.trim()
    }

    fun handle(said: String): String {
        if (SecurityGuard.isBlockedCommand(said)) return say("هاي ما بقدر أساعدك فيها", "I can't help with that")
        val raw = canonical(said)
        val t = norm(raw)
        val words = t.split(" ")
        pending?.let { p ->
            pending = null
            if (words.any { it in listOf("اه", "نعم", "ايوه", "اكيد", "تمام", "ماشي", "يلا", "طبعا") } && "لا" !in words && "لاء" !in words) return p()
            return say("ولا يهمك، لغيتها", "No worries, cancelled")
        }
        // Typing comes first: dictated text must not trigger other commands
        if (words.first() == "اكتب") {
            val text = raw.trim().substringAfter(' ', "")
            if (text.isEmpty()) return say("شو أكتب؟", "What should I type?")
            val s = AmriService.instance ?: return noAccess
            val node = s.field() ?: return say("ما في خانة كتابة مفتوحة", "No text box is open")
            val write = { s.type(node, text) { done -> if (!done || OverlayService.instance == null) Assistant.say(result(done, ok)) } }
            val o = OverlayService.instance
            if (o == null) write() else { Assistant.say(ok.random()); o.visit(s.bounds(node), beside = true) { write() } }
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
                if (n == null) sorry.random() else visit(s.bounds(n)) { result(s.click(n), ok) }
            }
            val risky = name.has("ارسال", "ارسل", "حذف", "احذف", "دفع", "ادفع", "شراء", "اشتر", "اتصال", "تحويل", "نشر",
                "send", "delete", "pay", "buy", "call", "post", "transfer", "remove")
            return if (risky) sensitive(say("أضغط على $label", "Tap $label"), press) else press()
        }
        if (t.has("hack", "spy on", "bomb", "weapon", "steal", "تجسس", "اخترق", "تهكير", "هكر", "قنبله", "سلاح", "اسرق", "ابتز", "كلمه سر"))
            return say("هاي ما بقدر أساعدك فيها، بس بأي إشي تاني أنا حاضر", "I can't help with that one, but I'm here for anything else")
        if (t.has("من المطور")) return "تم تطويري وبرمجتي بواسطة يزن نزار فايز أبو سنيمة."
        if (t.has("كيف حالك")) return listOf("تمام الحمد لله، وإنت كيفك؟", "بخير دامك بخير", "منيح، جاهز لأي إشي بدك ياه", "بأفضل حال، شكراً لسؤالك").random()
        if (t.has("شكرا")) return listOf("ولو، هاد واجبي", "العفو، على راسي", "تكرم عينك", "الله يعافيك، أنا بالخدمة").random()
        if (t.has("نكته")) return listOf(
            "مرة واحد بخيل وقع بالبحر، صار يصيح: الحقوني ببلاش!",
            "سألوا كسلان: ليش نايم بدري؟ قال: عشان أصحى متأخر براحتي",
            "مرة تلفون زعل من الشاحن، قله: بطلت تعطيني طاقة إيجابية",
            "واحد سأل صاحبه: ليش بتحكي مع الساعة؟ قال: بدي أضيّع وقتها زي ما ضيّعت وقتي").random()
        if (t.has("نصيحه")) return listOf("اشرب ماي وريّح عيونك من الشاشة شوي", "ابدأ بأصعب مهمة والباقي بيهون", "نام منيح، بكرا بتفكر أوضح", "لا تأجل مكالمة لحدا بتحبه").random()
        if (t.has("تحفيز")) return listOf("خطوة صغيرة اليوم أحسن من خطة كبيرة بتستنى", "إنت قدها، كمّل", "التعب بيروح والإنجاز بيضل", "ما في إشي بيجي مرة وحدة، استمر").random()
        if (t.has("اشعارات")) return service({ it.performGlobalAction(A.GLOBAL_ACTION_NOTIFICATIONS) }, ok)
        if (t.has("التطبيقات المفتوحه")) return service({ it.performGlobalAction(A.GLOBAL_ACTION_RECENTS) }, ok)
        if (t.has("صور الشاشه")) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                return service({ it.performGlobalAction(A.GLOBAL_ACTION_TAKE_SCREENSHOT) }, ok)
            return say("لقطة الشاشة بدها أندرويد 9 أو أحدث", "Screenshots need Android 9 or newer")
        }
        if (t.has("انسان", "روبوت", "human", "robot")) return say("أنا أمري، برنامج على تلفونك مش إنسان، بس حاضر إلك", "I'm Amri, an app on your phone, not a person")
        if (words.size <= 3 && !t.has("منبه")) {
            if (t.has("مرحبا", "صباح الخير", "مسا الخير", "مساء الخير", "يا امري", "السلام عليكم")) return Voice.pool("ready").random()
            if (t.has("باي", "مع السلامه", "يعطيك العافيه")) return Voice.pool("bye").first()
        }
        if (t.has("خفف")) { repeat = { volume(AudioManager.ADJUST_LOWER) }; return volume(AudioManager.ADJUST_LOWER) }
        if (words.first() in listOf("عليه", "ارفعه")) { repeat = { volume(lastVolume) }; return volume(AudioManager.ADJUST_RAISE) }
        if (t.has("كمان")) repeat?.let { if (words.size <= 3) return it() }

        if (t.has("وقف الاستماع", "بطل تسمع", "stop listening")) { Assistant.setAuto(false); return say("وقّفت الاستماع", "Stopped listening") }
        if (words.first() in listOf("ابحث", "دور", "search")) {
            val q = raw.substringAfter("عن ", raw.substringAfter(' ', "")).trim()
            if (q.isEmpty()) return say("عن شو أبحث؟", "Search for what?")
            val host = if (t.has("يوتيوب", "youtube")) "https://www.youtube.com/results?search_query=" else "https://www.google.com/search?q="
            return visit(null) { go(Intent(Intent.ACTION_VIEW, Uri.parse(host + Uri.encode(q)))) }
        }
        if (words.first() in listOf("اتصل", "رن")) {
            var who = raw.substringAfter(' ', "").trim()
            listOf("على ", "علي ", "ع ", "ب ").forEach { who = who.removePrefix(it) }
            val typed = digits(who).filter { it.isDigit() || it == '+' }
            var n = typed
            if (typed.length < 3) {
                if (ctx.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
                    return say("اسمحلي أقرأ جهات الاتصال من الإعدادات", "Allow contacts access in settings")
                n = contact(who) ?: (if (who.startsWith("ب")) contact(who.drop(1)) else null)
                    ?: return say("ما لقيت هالاسم", "I couldn't find that name")
            }
            val label = if (typed.length < 3) who else n
            return sensitive(say("أفتحلك الاتصال على $label", "Open the dialer for $label")) {
                go(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(n))))
            }
        }
        if (t.has("رساله")) {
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
            repeat = f; return f()
        }

        if (t.has("بطاريه", "شحن", "battery")) {
            val pct = ctx.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            return say("الشحن $pct بالمية", "Battery is at $pct percent")
        }
        if (t.has("تاريخ", "date")) return say("اليوم ", "Today is ") + SimpleDateFormat("EEEE d MMMM yyyy", Locale(Voice.lang)).format(Date())
        if (t.has("سطوع", "اضاءه", "brightness")) return brightness(!t.has("وطي", "نزل", "خفف", "قلل", "down"))
        if (t.has("هزاز", "اهتزاز", "vibrate")) return ringer(AudioManager.RINGER_MODE_VIBRATE)
        if (t.has("صامت")) return ringer(AudioManager.RINGER_MODE_SILENT)
        if (t.has("رنين", "وضع عادي")) return ringer(AudioManager.RINGER_MODE_NORMAL)
        if (t.has("اسكت", "كتم", "اكتم")) return volume(AudioManager.ADJUST_MUTE)
        if (t.has("علي الصوت", "ارفع الصوت", "علي صوت")) return volume(AudioManager.ADJUST_RAISE).also { repeat = { volume(AudioManager.ADJUST_RAISE) } }
        if (t.has("وطي", "خفض الصوت")) return volume(AudioManager.ADJUST_LOWER).also { repeat = { volume(AudioManager.ADJUST_LOWER) } }

        if (t.has("ضو", "فلاش", "كشاف", "ولع")) return torch(!t.has("طفي", "اطفي", "سكر"))
        if (t.has("منبه")) {
            val nums = Regex("\\d+").findAll(digits(t)).map { it.value.toInt() }.toList()
            val h = nums.firstOrNull() ?: return go(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            val m = nums.getOrElse(1) { 0 }
            if (h > 23 || m > 59) return say("الوقت مش مزبوط، عيده؟", "That time isn't right, say it again?")
            return go(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h)
                .putExtra(AlarmClock.EXTRA_MINUTES, m), ok)
        }
        if (t.has("الساعه", "الوقت")) return say("الساعة هلأ ", "It's ") + SimpleDateFormat("h:mm a", Locale(Voice.lang)).format(Date())

        if (t.has("افتح", "شغل")) {
            if (t.has("كاميرا")) return go(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            if (t.has("اعدادات")) return go(Intent(Settings.ACTION_SETTINGS))
            val apps = listOf(
                listOf("فيس", "facebook") to "com.facebook.katana",
                listOf("تيك", "tiktok") to "com.zhiliaoapp.musically",
                listOf("واتس", "وتس", "whatsapp") to "com.whatsapp",
                listOf("يوتيوب", "يوتوب", "youtube") to "com.google.android.youtube",
                listOf("انستا", "انستغرام") to "com.instagram.android",
                listOf("تلغرام", "تليجرام", "تلجرام") to "org.telegram.messenger",
                listOf("خرايط", "خرائط", "ماب") to "com.google.android.apps.maps",
                listOf("بريف", "متصفح", "brave") to "com.brave.browser")
            val pkg = apps.firstOrNull { a -> a.first.any { t.contains(norm(it)) } }?.second
                ?: return say("أي تطبيق قصدك؟", "Which app?")
            val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
                ?: return if (pkg == "com.brave.browser") go(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")))
                else say("مش لاقيه على تلفونك", "It's not on your phone")
            val name = ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString()
            val icon = AmriService.instance?.let { s -> s.find(name, ::norm)?.let { s.bounds(it) } }
            return visit(icon) { go(i) }
        }
        return huh.random()
    }

    private val noAccess get() = say("فعّلّي إمكانية الوصول من الإعدادات أول", "Turn on accessibility in settings first")

    /** With the avatar on, animate first and speak afterwards (returns "") */
    private fun visit(target: Rect?, action: () -> String): String {
        val o = OverlayService.instance ?: return action()
        Assistant.say(ok.random()) // voice first, then the robot moves
        o.visit(target) { val r = action(); if (!Voice.isOk(r)) Assistant.say(r) }
        return ""
    }

    private fun contact(name: String): String? {
        val phone = ContactsContract.CommonDataKinds.Phone.NUMBER
        val title = ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
        val want = norm(name)
        if (want.isEmpty()) return null
        var partial: String? = null
        ctx.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(title, phone), null, null, null)?.use {
            while (it.moveToNext()) {
                val found = norm(it.getString(0) ?: continue)
                if (found == want) return it.getString(1)
                if (partial == null && found.contains(want)) partial = it.getString(1)
            }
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
        return ok.random()
    }

    private fun ringer(mode: Int): String = try {
        ctx.getSystemService(AudioManager::class.java).ringerMode = mode
        ok.random()
    } catch (e: SecurityException) {
        go(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        say("اسمحلي بوضع عدم الإزعاج وعيد الأمر", "Allow Do Not Disturb access, then ask again")
    }

    private fun volume(dir: Int): String {
        lastVolume = dir
        ctx.getSystemService(AudioManager::class.java)
            .adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)
        return vol.random()
    }

    private fun torch(on: Boolean) = try {
        val cm = ctx.getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.first { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        cm.setTorchMode(id, on); ok.random()
    } catch (e: Exception) { sorry.random() }
}
