package com.amri.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.*
import android.speech.*
import androidx.compose.runtime.*

enum class Mode { READY, LISTENING, WORKING, SPEAKING }

@SuppressLint("StaticFieldLeak") // holds application context only
object Assistant {
    var mode by mutableStateOf(Mode.READY)
    var heard by mutableStateOf("")
    var reply by mutableStateOf("اكبس على الدائرة واحكي")
    private lateinit var ctx: Context
    private lateinit var engine: HumanIntentEngine
    private lateinit var player: HumanVoicePlayer
    private var rec: SpeechRecognizer? = null
    private var recLocal = false
    private lateinit var lastIntent: Intent
    var autoListen by mutableStateOf(true)
    var level by mutableStateOf(0f) // mic loudness 0..1
    var visible = false
    private var session = false
    private var silent = 0
    private var muted = false
    private val unmute: Runnable = Runnable { setBeepMuted(false) }

    /** Mutes the media stream (where the recognizer beeps). Never undoes the user's own mute. */
    private fun setBeepMuted(mute: Boolean) {
        val audio = ctx.getSystemService(AudioManager::class.java)
        main.removeCallbacks(unmute)
        if (mute) {
            if (!muted && audio.isStreamMute(AudioManager.STREAM_MUSIC)) return
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
            muted = true
            main.postDelayed(unmute, 15000) // safety net if no callback arrives
        } else if (muted) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            muted = false
        }
    }
    private val relisten = object : Runnable {
        override fun run() {
            if (!autoListen || !session || !(visible || OverlayService.on)) return
            if (mode != Mode.READY || OverlayService.instance?.busy == true) main.postDelayed(this, 500) else listen(auto = true)
        }
    }

    private fun next() { main.removeCallbacks(relisten); main.postDelayed(relisten, 2500) }

    fun setAuto(value: Boolean) {
        autoListen = value
        prefs(ctx).edit().putBoolean("auto", value).apply()
        if (!value) stopListening()
    }

    fun stopListening() {
        session = false
        main.removeCallbacks(relisten)
        if (mode == Mode.LISTENING) { rec?.destroy(); rec = null; mode = Mode.READY; level = 0f }
        if (::ctx.isInitialized) setBeepMuted(false)
    }

    /** Quick chips: run a typed command */
    fun command(text: String) {
        stopListening()
        player.stop()
        engine.cancel()
        heard = text
        Voice.lang = "ar"
        val answer = engine.handle(text)
        if (answer.isNotEmpty()) say(answer)
    }
    private val main = Handler(Looper.getMainLooper())

    fun prefs(c: Context) = c.getSharedPreferences("amri", Context.MODE_PRIVATE)

    fun init(c: Context) {
        if (::ctx.isInitialized) return
        ctx = c.applicationContext
        // Inside the service, keep its context so apps can open from the background
        engine = HumanIntentEngine(c).apply { confirmSensitive = { prefs(ctx).getBoolean("confirm", true) } }
        player = HumanVoicePlayer(ctx)
        autoListen = prefs(ctx).getBoolean("auto", true)
    }

    fun say(text: String) {
        main.removeCallbacks(relisten)
        if (mode == Mode.LISTENING) { rec?.destroy(); rec = null; level = 0f }
        setBeepMuted(false)
        val line = player.prepare(text)
        reply = line
        mode = Mode.SPEAKING
        if (Voice.isOk(line)) player.ui(true)
        OverlayService.instance?.showBubble(line)
        player.speak(line) { mode = Mode.READY; if (engine.waiting) listen(auto = true) else next() }
    }

    fun listen(auto: Boolean = false) {
        if (mode == Mode.LISTENING) return
        if (auto && mode == Mode.SPEAKING) return // never record our own voice
        main.removeCallbacks(relisten)
        if (!auto) silent = 0
        if (RemoteConfig.blocked) { reply = "لازم تحدّث التطبيق أول"; return }
        val pref = prefs(ctx).getString("lang", "auto")
        val dictation = pref == "other"
        // Android 12+ uses the on-device engine when present, older phones use the system one
        val local = !dictation && Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)
        if (!local && !SpeechRecognizer.isRecognitionAvailable(ctx)) { say("ما في خدمة تعرّف على الصوت بتلفونك"); return }
        session = true
        player.stop()
        if (auto) setBeepMuted(true) else { setBeepMuted(false); player.ui(false) }
        lastIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE,
                if (dictation) java.util.Locale.getDefault().toLanguageTag() else if (pref == "en") "en-US" else "ar-SA")
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 5000L)
            // Offline preferred; "dictation in phone language" stays online
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, !dictation)
        if (pref == "auto" && Build.VERSION.SDK_INT >= 34) {
            val both = arrayListOf("ar-SA", "en-US")
            lastIntent.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                .putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
                .putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, both)
                .putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, both)
        }
        // Reuse the recognizer so listening starts faster
        if (rec == null || recLocal != local) {
            rec?.destroy()
            rec = create(local)
            recLocal = local
        }
        mode = Mode.LISTENING
        rec?.startListening(lastIntent)
    }

    private fun create(local: Boolean): SpeechRecognizer {
        val r = if (local && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
            else SpeechRecognizer.createSpeechRecognizer(ctx)
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(b: Bundle) {
                val text = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                setBeepMuted(false) // before the command, so "mute" still works
                level = 0f
                if (text.isNullOrBlank()) { mode = Mode.READY; next(); return }
                silent = 0
                heard = text
                mode = Mode.WORKING
                val dictation = prefs(ctx).getString("lang", "auto") == "other"
                Voice.lang = if (dictation || text.any { it in '\u0600'..'\u06FF' }) "ar" else "en"
                // Execute immediately, no artificial delay
                val answer = engine.handle(if (dictation && !engine.waiting) "اكتب $text" else text)
                if (answer.isNotEmpty()) say(answer) else if (mode == Mode.WORKING) { mode = Mode.READY; next() }
            }

            override fun onError(e: Int) {
                main.removeCallbacks(unmute)
                main.postDelayed(unmute, 700) // let the closing beep pass silently
                engine.cancel()
                if (e == 13 && Build.VERSION.SDK_INT >= 33) r.triggerModelDownload(lastIntent)
                // Start fresh next time, a failed recognizer can stay busy
                r.destroy()
                if (rec === r) rec = null
                level = 0f
                // Silence: retry quietly, and pause after 2 in a row
                if (autoListen && (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                    mode = Mode.READY
                    if (++silent < 2) next() else { silent = 0; session = false; reply = "وقّفت الاستماع، اكبس لما بدك" }
                    return
                }
                if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS || e == 12 || e == 13) session = false
                say(when (e) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "لازم تسمح بالمايك لأمري ولتطبيق Google"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "النت ضعيف، جرّب كمان مرة"
                    12, 13 -> "لازم تنزّل حزمة اللغة العربية للتعرّف على الصوت"
                    else -> "ما سمعتك منيح"
                })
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
}
