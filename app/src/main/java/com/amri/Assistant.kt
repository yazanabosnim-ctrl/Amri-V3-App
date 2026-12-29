package com.amri.app

/*
 * Amri (أَمْرِي) - Hybrid Voice Assistant Controller (SpeechRecognizer + Offline Vosk + Three Guards)
 * تطوير: يزن نزار فايز أبو سنيمة © 2026
 */

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener as VoskRecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors

enum class Mode { READY, LISTENING, WORKING, SPEAKING }

@SuppressLint("StaticFieldLeak") // holds application context only
object Assistant {
    var mode by mutableStateOf(Mode.READY)
    var heard by mutableStateOf("")
    var reply by mutableStateOf("اضغط للتحدث أو جاهز للاستماع")
    var autoListen by mutableStateOf(true)
    var level by mutableStateOf(0f) // mic loudness 0..1
    var lastGuardReport by mutableStateOf<ThreeGuardsReport?>(null)
    var activeAlarmLabel by mutableStateOf<String?>(null)
    var familyTimersVersion by mutableIntStateOf(0)
    var visible = false

    const val VOSK_MODEL_DIR = "vosk-model-ar"

    private lateinit var ctx: Context
    private lateinit var engine: HumanIntentEngine
    private lateinit var player: HumanVoicePlayer
    private lateinit var lastIntent: Intent

    private var rec: SpeechRecognizer? = null
    private var recLocal = false
    private var voskModel: Model? = null
    private var voskRecognizer: Recognizer? = null
    private var voskService: SpeechService? = null
    private var voskLoading = false
    private val bgExecutor = Executors.newSingleThreadExecutor()

    private var session = false
    private var silent = 0
    private var muted = false
    private var usingOffline = false

    // منع تكرار الأوامر المتطابقة خلال 3 ثوانٍ + منع التقاط صدى صوت المساعد
    private var lastExecutedNormCmd = ""
    private var lastExecutedAtMs = 0L
    private var lastSpeechEndedAtMs = 0L
    private const val COMMAND_DEDUP_WINDOW_MS = 3000L
    private const val ECHO_COOLDOWN_MS = 700L

    private val main = Handler(Looper.getMainLooper())
    private val unmute: Runnable = Runnable { setBeepMuted(false) }
    private var alarmTone: ToneGenerator? = null
    private val timerTick: Runnable = object : Runnable {
        override fun run() {
            if (!::ctx.isInitialized) return
            val now = System.currentTimeMillis()
            val due = FamilyStore.popDueTimers(ctx, now)
            if (due.isNotEmpty()) {
                familyTimersVersion++
                val first = due.first()
                startFamilyAlarm(first.label)
            }
            if (FamilyStore.getTimers(ctx).isNotEmpty()) {
                main.postDelayed(this, 1000L)
            }
        }
    }
    private val alarmLoop: Runnable = object : Runnable {
        override fun run() {
            val label = activeAlarmLabel ?: return
            playAlarmChime()
            val msg = "تنبيه! حان وقت $label. قل اسكت لإيقاف التنبيه"
            reply = msg
            mode = Mode.SPEAKING
            OverlayService.instance?.setMood(AvatarMood.ANGRY, 2200L)
            OverlayService.instance?.showBubble(msg, 3500L)
            if (::player.isInitialized) {
                player.speak(msg) {
                    main.post {
                        if (activeAlarmLabel != null) {
                            mode = Mode.READY
                            main.removeCallbacks(alarmLoop)
                            main.postDelayed(alarmLoop, 3200L)
                        } else {
                            mode = Mode.READY
                        }
                    }
                }
            } else {
                main.postDelayed(this, 3600L)
            }
        }
    }

    private const val VOSK_SAMPLE_RATE = 16000.0f
    private const val MISSING_OFFLINE_MSG = "أنت بدون إنترنت، أضف حزمة الصوت أوفلاين من الإعدادات"

    // قائمة Grammar شاملة للهجة الفلسطينية والمصرية والخليجية واللبنانية والفصحى أوفلاين
    private const val VOSK_GRAMMAR = """[
        "ولع الكشاف", "ضوي الفلاش", "ضوي الكشاف", "شغل الكشاف", "ولع الضو", "شغل الفلاش", "افتح الكشاف", "افتح الفلاش", "نور الفلاش",
        "طفي الضو", "طفي الكشاف", "سكر الفلاش", "سكر الضو", "اقفل الكشاف", "اقفل الفلاش",
        "فوت على يوتيوب", "فوت ع يوتيوب", "افتح يوتيوب", "شغل يوتيوب", "خش على يوتيوب",
        "افتح واتس", "افتح واتساب", "فوت على واتس", "افتح الواتس", "خش واتساب",
        "افتح الإعدادات", "افتح الاعدادات", "فوت على الإعدادات", "افتح الضبط", "روح للاعدادات",
        "افتح الكاميرا", "شغل الكاميرا", "بدي اصور", "عايز اصور", "ابي اصور",
        "طفي الصوت", "اسكت", "خلاص", "وقف", "اكتم الصوت", "كتم الصوت", "صامت", "سكت الصوت",
        "ارفع الصوت", "علي الصوت", "طول الصوت", "زود الصوت",
        "وطي الصوت", "نزل الصوت", "خفض الصوت", "قصر الصوت",
        "قديش الساعة", "اديش الساعة", "الساعة كم", "الساعه كام", "كم الساعة", "شو الوقت", "ايش الوقت",
        "شو الجو", "كيف الجو", "الجو ايه", "ايش الجو", "شو الطقس", "كيف الطقس",
        "البطارية كم", "كم الشحن", "كم شحن البطارية", "قديش البطارية", "البطارية كام",
        "وضع النوم", "بدي انام", "وضع الدراسة", "دراسة", "وضع التوفير", "وفر بطارية",
        "وضع الطفل", "طفل", "وضع الكبار", "كبار",
        "فكرني بالدواء", "تذكير الدواء", "عيرلي مؤقت", "مؤقت فرن", "مؤقت دراسة",
        "اضف للقائمة", "ضيف للقائمة", "اقرا القائمة", "امسح القائمة", "قائمة المشتريات",
        "قصة", "احكيلي قصة", "فزورة", "لغز", "كلمة انجليزي", "كلمة اليوم",
        "اذكار الصباح", "اذكار المساء", "اذكار",
        "لقطة شاشة", "صور الشاشة", "سكرين شوت", "التطبيقات المفتوحة",
        "انزل لتحت", "اطلع لفوق", "رجعني", "ارجع", "الصفحة الرئيسية", "اخرج برا",
        "كيف حالك", "كيفك", "شلونك", "ازيك", "شكرا", "يعطيك العافية", "قول نكتة", "نصيحة", "تحفيز", "من المطور",
        "شو الاوامر المحفوظة", "اوامري المحفوظة",
        "اه", "ايوه", "ايه", "اي", "نعم", "تمام", "طيب", "لا", "الغاء", "بس",
        "[unk]"
    ]"""

    private val relisten = object : Runnable {
        override fun run() {
            if (!autoListen || !session || !(visible || OverlayService.on)) return
            if (mode != Mode.READY || OverlayService.instance?.busy == true) {
                main.postDelayed(this, 500)
            } else {
                listen(auto = true)
            }
        }
    }

    private fun next() {
        main.removeCallbacks(relisten)
        val sinceSpeech = System.currentTimeMillis() - lastSpeechEndedAtMs
        val waitMs = maxOf(2500L, ECHO_COOLDOWN_MS - sinceSpeech)
        main.postDelayed(relisten, waitMs)
    }

    private fun pauseListeningForSpeech() {
        main.removeCallbacks(relisten)
        stopOnlineRecognizer()
        stopVoskService()
        usingOffline = false
        level = 0f
        setBeepMuted(false)
    }

    fun resetDedup() {
        lastExecutedNormCmd = ""
        lastExecutedAtMs = 0L
    }

    private fun isDuplicateCommand(text: String, confirmedByUser: Boolean): Boolean {
        if (confirmedByUser) return false
        if (activeAlarmLabel != null && DialectNormalizer.canonicalIntentKey(text) == "stop") return false
        val normCmd = DialectNormalizer.normalizeText(text)
        if (normCmd.isEmpty()) return false
        val now = System.currentTimeMillis()
        return normCmd == lastExecutedNormCmd && (now - lastExecutedAtMs) < COMMAND_DEDUP_WINDOW_MS
    }

    private fun recordExecutedCommand(text: String) {
        val normCmd = DialectNormalizer.normalizeText(text)
        if (normCmd.isNotEmpty()) {
            lastExecutedNormCmd = normCmd
            lastExecutedAtMs = System.currentTimeMillis()
        }
    }

    fun isOnline(): Boolean {
        if (!::ctx.isInitialized) return false
        return ThreeGuards.isOnline(ctx)
    }

    fun hasVoskModel(): Boolean {
        if (!::ctx.isInitialized) return false
        return ThreeGuards.hasVoskModel(ctx)
    }

    /** Mutes the media stream (where the recognizer beeps). Never undoes the user's own mute. */
    private fun setBeepMuted(mute: Boolean) {
        if (!::ctx.isInitialized) return
        val audio = ctx.getSystemService(AudioManager::class.java) ?: return
        main.removeCallbacks(unmute)
        if (mute) {
            if (!muted && audio.isStreamMute(AudioManager.STREAM_MUSIC)) return
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
            muted = true
            main.postDelayed(unmute, 15000L)
        } else if (muted) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            muted = false
        }
    }

    fun setAuto(value: Boolean) {
        autoListen = value
        if (::ctx.isInitialized) prefs(ctx).edit().putBoolean("auto", value).apply()
        if (!value) stopListening()
    }

    fun stopListening() {
        session = false
        main.removeCallbacks(relisten)
        stopOnlineRecognizer()
        stopVoskService()
        usingOffline = false
        if (mode == Mode.LISTENING) {
            mode = Mode.READY
            level = 0f
        }
        if (::ctx.isInitialized) setBeepMuted(false)
    }

    /** تحرير كامل للموارد والرام (مهم لهاتف Redmi 9A) */
    fun shutdown() {
        stopListening()
        main.removeCallbacks(timerTick)
        main.removeCallbacks(alarmLoop)
        releaseAlarmTone()
        releaseVoskModel()
        if (::player.isInitialized) player.stop()
        if (::engine.isInitialized) engine.cancel()
    }

    private fun playAlarmChime() {
        try {
            if (alarmTone == null) {
                alarmTone = ToneGenerator(AudioManager.STREAM_ALARM, 90)
            }
            alarmTone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 420)
        } catch (_: Exception) {
        }
    }

    private fun releaseAlarmTone() {
        try {
            alarmTone?.release()
        } catch (_: Exception) {
        }
        alarmTone = null
    }

    fun refreshFamilyTimers() {
        if (!::ctx.isInitialized) return
        familyTimersVersion++
        main.removeCallbacks(timerTick)
        if (FamilyStore.getTimers(ctx).isNotEmpty()) {
            main.postDelayed(timerTick, 1000L)
        }
    }

    fun startFamilyAlarm(label: String) {
        val clean = label.trim().ifEmpty { "التذكير" }
        activeAlarmLabel = clean
        stopListening()
        if (::player.isInitialized) player.stop()
        main.removeCallbacks(alarmLoop)
        main.post(alarmLoop)
    }

    fun stopFamilyAlarm(): String {
        val prev = activeAlarmLabel ?: ""
        activeAlarmLabel = null
        main.removeCallbacks(alarmLoop)
        releaseAlarmTone()
        if (::player.isInitialized) player.stop()
        mode = Mode.READY
        if (prev.isNotEmpty()) {
            reply = "تم إيقاف تنبيه «$prev»."
            OverlayService.instance?.setMood(AvatarMood.HAPPY, 1800L)
        }
        return prev
    }

    private fun stopOnlineRecognizer() {
        try {
            rec?.cancel()
            rec?.destroy()
        } catch (_: Exception) {
        }
        rec = null
    }

    private fun stopVoskService() {
        try {
            voskService?.stop()
            voskService?.shutdown()
        } catch (_: Exception) {
        }
        voskService = null
        try {
            voskRecognizer?.close()
        } catch (_: Exception) {
        }
        voskRecognizer = null
    }

    private fun releaseVoskModel() {
        stopVoskService()
        try {
            voskModel?.close()
        } catch (_: Exception) {
        }
        voskModel = null
    }

    /** Quick chips / routines: run a command through the mandatory Three Guards pipeline */
    fun command(text: String) {
        command(text, confirmed = false)
    }

    fun command(text: String, confirmed: Boolean) {
        if (!::ctx.isInitialized) return
        if (isDuplicateCommand(text, confirmed)) return
        stopListening()
        player.stop()
        engine.cancel()
        heard = text
        Voice.lang = if (text.any { it in '\u0600'..'\u06FF' }) "ar" else "en"
        executeThroughThreeGuards(text, confirmedByUser = confirmed, isVoiceInput = false)
    }

    fun prefs(c: Context) = c.getSharedPreferences("amri", Context.MODE_PRIVATE)

    fun init(c: Context) {
        if (::ctx.isInitialized) return
        ctx = c.applicationContext
        engine = HumanIntentEngine(ctx).apply {
            confirmSensitive = { true } // حماية إجبارية دائماً
        }
        player = HumanVoicePlayer(ctx).apply {
            onSpeakingChanged = { speaking ->
                if (speaking) {
                    main.post { pauseListeningForSpeech() }
                } else {
                    lastSpeechEndedAtMs = System.currentTimeMillis()
                }
            }
        }
        autoListen = prefs(ctx).getBoolean("auto", true)
        refreshFamilyTimers()
    }

    fun say(text: String) {
        if (!::player.isInitialized) {
            reply = text
            return
        }
        pauseListeningForSpeech()
        val line = player.prepare(text)
        reply = line
        mode = Mode.SPEAKING
        if (Voice.isOk(line)) player.ui(true)
        OverlayService.instance?.showBubble(line)
        player.speak(line) {
            main.post {
                lastSpeechEndedAtMs = System.currentTimeMillis()
                mode = Mode.READY
                if (engine.waiting) {
                    main.postDelayed({ if (!player.isSpeaking && engine.waiting) listen(auto = true) }, ECHO_COOLDOWN_MS)
                } else {
                    next()
                }
            }
        }
    }

    fun listen(auto: Boolean = false) {
        if (!::ctx.isInitialized) return
        if (mode == Mode.LISTENING) return
        // منع فتح المايكروفون أثناء نطق المساعد لتجنّب التقاط الصدى
        if (::player.isInitialized && player.isSpeaking) {
            if (auto) return
            player.stop()
        }
        if (auto && (mode == Mode.SPEAKING || System.currentTimeMillis() - lastSpeechEndedAtMs < ECHO_COOLDOWN_MS)) return
        main.removeCallbacks(relisten)
        if (!auto) silent = 0
        if (RemoteConfig.blocked) {
            reply = "لازم تحدّث التطبيق أول"
            return
        }
        // الحارس الثالث: التحقق من صلاحية المايكروفون قبل فتح التسجيل
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            val g3Report = ThreeGuards.runPipeline(
                ctx = ctx,
                rawCommand = "اسمع",
                confirmedByUser = false,
                customTriggers = emptyList(),
                requireMicForListen = true
            )
            lastGuardReport = g3Report
            session = false
            mode = Mode.READY
            level = 0f
            reply = g3Report.summary
            OverlayService.instance?.setMood(AvatarMood.SAD, 2600L)
            OverlayService.instance?.showBubble(g3Report.summary, 3000L)
            return
        }

        session = true
        player.stop()

        if (isOnline()) {
            startOnlineListening(auto)
        } else {
            startOfflineVoskListening(auto)
        }
    }

    /** وضع الأونلاين: Android SpeechRecognizer بدون إجبار أوفلاين، والافتراضي فلسطيني ar-PS */
    private fun startOnlineListening(auto: Boolean) {
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            startOfflineVoskListening(auto)
            return
        }
        stopVoskService()
        usingOffline = false

        val pref = prefs(ctx).getString("lang", "auto") ?: "auto"
        val dialectRaw = prefs(ctx).getString("dialect", "ar-PS") ?: "ar-PS"
        val dialect = if (dialectRaw == "ar-JO") "ar-PS" else dialectRaw
        val dictation = pref == "other"
        val local = false

        if (auto) setBeepMuted(true) else {
            setBeepMuted(false)
            player.ui(false)
        }

        lastIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
            .putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                when {
                    dictation -> Locale.getDefault().toLanguageTag()
                    pref == "en" -> "en-US"
                    else -> dialect
                }
            )
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 5000L)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)

        if (pref == "auto" && Build.VERSION.SDK_INT >= 34) {
            val both = arrayListOf(dialect, "en-US")
            lastIntent.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                .putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
                .putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, both)
                .putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, both)
        }

        try {
            if (rec == null || recLocal != local) {
                stopOnlineRecognizer()
                rec = createOnlineRecognizer()
                recLocal = local
            }
            mode = Mode.LISTENING
            rec?.startListening(lastIntent)
        } catch (_: Exception) {
            mode = Mode.READY
            startOfflineVoskListening(auto = true)
        }
    }

    private fun createOnlineRecognizer(): SpeechRecognizer {
        val r = SpeechRecognizer.createSpeechRecognizer(ctx)
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(b: Bundle?) {
                val text = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                setBeepMuted(false)
                level = 0f
                if (text.isNullOrBlank()) {
                    handleSilentAttempt()
                    return
                }
                handleRecognizedText(text)
            }

            override fun onError(e: Int) {
                main.removeCallbacks(unmute)
                main.postDelayed(unmute, 700L)
                engine.cancel()
                try {
                    r.destroy()
                } catch (_: Exception) {
                }
                if (rec === r) rec = null
                level = 0f

                if (e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
                    mode = Mode.READY
                    startOfflineVoskListening(auto = true)
                    return
                }

                if (autoListen && (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                    handleSilentAttempt()
                    return
                }

                if (e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                    e == SpeechRecognizer.ERROR_CLIENT ||
                    e == SpeechRecognizer.ERROR_AUDIO
                ) {
                    mode = Mode.READY
                    if (autoListen && session) next()
                    return
                }

                if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) session = false
                say(
                    when (e) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "لازم تسمح بالمايك لأمري ولتطبيق Google"
                        else -> "ما سمعتك منيح"
                    }
                )
            }

            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) { level = ((v + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(b: Bundle?) {}
            override fun onEvent(t: Int, b: Bundle?) {}
        })
        return r
    }

    /** وضع الأوفلاين: Vosk مع Grammar عربي فلسطيني/شامي/مصري/خليجي */
    private fun startOfflineVoskListening(auto: Boolean) {
        stopOnlineRecognizer()
        setBeepMuted(false)
        if (!auto) player.ui(false)

        val base = ctx.getExternalFilesDir(null)
        val modelDir = if (base != null) File(base, VOSK_MODEL_DIR) else null
        if (modelDir == null || !modelDir.exists() || !modelDir.isDirectory || modelDir.list().isNullOrEmpty()) {
            session = false
            mode = Mode.READY
            level = 0f
            reply = MISSING_OFFLINE_MSG
            OverlayService.instance?.showBubble(MISSING_OFFLINE_MSG, 3200L)
            return
        }

        val readyModel = voskModel
        if (readyModel != null) {
            beginVoskSession(readyModel)
            return
        }

        if (voskLoading) return
        voskLoading = true
        mode = Mode.WORKING
        reply = "لحظة، أجهّز وضع الصوت أوفلاين..."

        bgExecutor.execute {
            try {
                val loaded = Model(modelDir.absolutePath)
                main.post {
                    voskLoading = false
                    voskModel = loaded
                    if (session) beginVoskSession(loaded) else mode = Mode.READY
                }
            } catch (_: Exception) {
                main.post {
                    voskLoading = false
                    session = false
                    mode = Mode.READY
                    level = 0f
                    reply = MISSING_OFFLINE_MSG
                }
            }
        }
    }

    private fun beginVoskSession(model: Model) {
        stopVoskService()
        usingOffline = true
        try {
            val recognizer = Recognizer(model, VOSK_SAMPLE_RATE, VOSK_GRAMMAR)
            val service = SpeechService(recognizer, VOSK_SAMPLE_RATE)
            voskRecognizer = recognizer
            voskService = service
            mode = Mode.LISTENING
            level = 0.25f

            service.startListening(object : VoskRecognitionListener {
                override fun onPartialResult(hypothesis: String?) {
                    main.post {
                        if (mode == Mode.LISTENING) {
                            level = if (extractVoskText(hypothesis).isNotEmpty()) 0.65f else 0.2f
                        }
                    }
                }

                override fun onResult(hypothesis: String?) {
                    val text = extractVoskText(hypothesis)
                    if (text.isEmpty()) return
                    main.post {
                        stopVoskService()
                        usingOffline = false
                        level = 0f
                        handleRecognizedText(text)
                    }
                }

                override fun onFinalResult(hypothesis: String?) {
                    val text = extractVoskText(hypothesis)
                    main.post {
                        stopVoskService()
                        usingOffline = false
                        level = 0f
                        if (text.isNotEmpty()) handleRecognizedText(text) else handleSilentAttempt()
                    }
                }

                override fun onError(exception: Exception?) {
                    main.post {
                        stopVoskService()
                        usingOffline = false
                        level = 0f
                        mode = Mode.READY
                        reply = "تعذّر تشغيل المايك أوفلاين، جرّب مرة ثانية"
                    }
                }

                override fun onTimeout() {
                    main.post {
                        stopVoskService()
                        usingOffline = false
                        level = 0f
                        handleSilentAttempt()
                    }
                }
            }, 8000)
        } catch (_: Exception) {
            stopVoskService()
            usingOffline = false
            mode = Mode.READY
            level = 0f
            reply = "تعذّر تشغيل حزمة الصوت أوفلاين"
        }
    }

    private fun extractVoskText(json: String?): String {
        if (json.isNullOrBlank()) return ""
        return try {
            val raw = JSONObject(json).optString("text", "")
            raw.replace("[unk]", "").replace(Regex("\\s+"), " ").trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun handleRecognizedText(text: String) {
        silent = 0
        heard = text
        mode = Mode.WORKING
        val dictation = prefs(ctx).getString("lang", "auto") == "other"
        Voice.lang = if (dictation || text.any { it in '\u0600'..'\u06FF' }) "ar" else "en"
        val effectiveText = if (dictation && !engine.waiting) "اكتب $text" else text
        executeThroughThreeGuards(effectiveText, confirmedByUser = false, isVoiceInput = true)
    }

    private fun executeThroughThreeGuards(
        effectiveText: String,
        confirmedByUser: Boolean,
        isVoiceInput: Boolean
    ) {
        // إذا كان هناك تنبيه دواء/فرن/مؤقت يرن الآن وقال المستخدم "اسكت"/"وقف"/"بس"/"خلاص"
        if (activeAlarmLabel != null && DialectNormalizer.canonicalIntentKey(effectiveText) == "stop") {
            val stopped = stopFamilyAlarm()
            val triggers = CustomCommandsStore.getAll(ctx).map { it.trigger }
            lastGuardReport = ThreeGuards.runPipeline(ctx, effectiveText, true, triggers)
            recordExecutedCommand(effectiveText)
            say(
                FamilyStore.nextReply(
                    ctx, "alarm_stopped",
                    listOf(
                        "تمام، أوقفت تنبيه «$stopped».",
                        "حاضر، تم إيقاف «$stopped».",
                        "أبشر، سكتّ تنبيه «$stopped».",
                        "خلاص، وقفت تنبيه «$stopped».",
                        "تم إغلاق تنبيه «$stopped»، يومك سعيد!"
                    )
                )
            )
            return
        }

        // تجاهل أي أمر مطابق تماماً لآخر أمر نُفّذ خلال آخر 3 ثوانٍ (Debounce / Deduplication)
        if (!engine.waiting && isDuplicateCommand(effectiveText, confirmedByUser)) {
            if (mode == Mode.WORKING) mode = Mode.READY
            if (isVoiceInput) next()
            return
        }

        // عند انتظار تأكيد صريح (آه / لأ) من الحارس الثاني، نمّرره مباشرة لإتمام أو إلغاء الأمر المعلّق
        if (engine.waiting && !confirmedByUser) {
            val answer = engine.handle(effectiveText)
            if (answer.isNotEmpty()) say(answer) else if (mode == Mode.WORKING) {
                mode = Mode.READY
                if (isVoiceInput) next()
            }
            return
        }

        recordExecutedCommand(effectiveText)

        val triggers = CustomCommandsStore.getAll(ctx).map { it.trigger }
        val report = ThreeGuards.runPipeline(
            ctx = ctx,
            rawCommand = effectiveText,
            confirmedByUser = confirmedByUser,
            customTriggers = triggers,
            requireMicForListen = false
        )
        lastGuardReport = report

        val g2 = report.guard2
        val g3 = report.guard3
        when {
            report.approved -> {
                val answer = engine.handle(effectiveText)
                if (answer.isNotEmpty()) say(answer) else if (mode == Mode.WORKING) {
                    mode = Mode.READY
                    if (isVoiceInput) next()
                }
            }
            report.guard1.outcome != GuardOutcome.ALLOW -> {
                OverlayService.instance?.setMood(AvatarMood.CARING, 2400L)
                say(report.guard1.detail)
            }
            g2 != null && g2.outcome == GuardOutcome.BLOCK -> {
                OverlayService.instance?.onBlockedCommand()
                val spoken = if (g2.detail.startsWith(StrictSafetyGuard.REFUSAL_MESSAGE)) {
                    StrictSafetyGuard.REFUSAL_MESSAGE
                } else g2.detail
                say(spoken)
            }
            g2 != null && g2.outcome == GuardOutcome.NEEDS_CONFIRM -> {
                OverlayService.instance?.setMood(AvatarMood.CARING, 3200L)
                // إن كان هناك مسار تأكيد صوتي داخل المحرك (اتصال/رسالة/أمر حساس) نستخدمه مباشرة
                val answer = engine.handle(effectiveText)
                if (engine.waiting && answer.isNotEmpty()) {
                    say(answer)
                } else {
                    say(g2.detail)
                }
            }
            g3 != null && g3.outcome != GuardOutcome.ALLOW -> {
                OverlayService.instance?.setMood(AvatarMood.SAD, 2600L)
                say(g3.detail)
            }
            else -> {
                OverlayService.instance?.setMood(AvatarMood.SAD, 2600L)
                say(report.summary.ifBlank { "تعذّر التنفيذ حالياً، جرّب مرة ثانية." })
            }
        }
    }

    private fun handleSilentAttempt() {
        mode = Mode.READY
        if (++silent < 2 && autoListen && session) {
            next()
        } else {
            silent = 0
            session = false
            reply = "وقّفت الاستماع، اضغط لما بدك"
        }
    }
}
