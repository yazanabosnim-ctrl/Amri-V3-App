package com.amri.app

/*
 * Amri (أَمْرِي) - Voice Player, Localized TTS Engine & Anti-Repetition Pool (100% Offline Friendly)
 * تطوير: يزن نزار فايز أبو سنيمة © 2026
 */

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Calendar
import java.util.Locale

object Voice {
    /** file in res/raw -> exact sentence to record */
    var lang = "ar" // set from the script of what was heard
    private val lastReplyIndex = mutableMapOf<String, Int>()

    val clips = mapOf(
        "ar_ready_1" to "هلا وغلا، شو بدك؟",
        "ar_ready_2" to "تفضل، أنا سامعك",
        "ar_ready_3" to "أهلاً بك، آمرني",
        "ar_ready_4" to "حاضر معاك، شو بتحب أعملك؟",
        "ar_ready_5" to "يا هلا، جاهز لأي أمر",
        "ar_ok_1" to "أبشر، من عيوني",
        "ar_ok_2" to "على راسي",
        "ar_ok_3" to "تمام، سوّيتها إلك",
        "ar_ok_4" to "تم، ولا يهمك",
        "ar_ok_5" to "حاضر، نفّذتها فوراً",
        "ar_retry_1" to "ما مشي الحال، جرّب كمان مرة",
        "ar_retry_2" to "عيدها لي لو سمحت؟",
        "ar_retry_3" to "ما وصلتني منيح، احكيها كمان مرة",
        "ar_retry_4" to "آسف ما التقطت الأمر، ممكن تعيده؟",
        "ar_retry_5" to "جرّب تقولها بصوت أوضح شوي",
        "ar_bye_1" to "يلا، الله معك",
        "ar_bye_2" to "مع السلامة، دير بالك على حالك",
        "ar_bye_3" to "في أمان الله، أنا هنا متى ما احتجتني",
        "ar_bye_4" to "بشوفك على خير يا غالي",
        "ar_bye_5" to "الله يسعدك، إلى اللقاء",
        "en_ready_1" to "Hey, what do you need?",
        "en_ready_2" to "Go ahead, I'm listening",
        "en_ready_3" to "Ready whenever you are",
        "en_ready_4" to "Yes, how can I help?",
        "en_ready_5" to "I'm here, tell me what to do",
        "en_ok_1" to "You got it",
        "en_ok_2" to "Sure thing",
        "en_ok_3" to "All done for you",
        "en_ok_4" to "Done",
        "en_ok_5" to "Taken care of",
        "en_retry_1" to "That didn't work, try again",
        "en_retry_2" to "Say that again, please?",
        "en_retry_3" to "I missed that, could you repeat?",
        "en_retry_4" to "Try saying it once more",
        "en_retry_5" to "Sorry, didn't catch that clearly",
        "en_bye_1" to "See you!",
        "en_bye_2" to "Take care, bye!",
        "en_bye_3" to "Catch you later!",
        "en_bye_4" to "Goodbye, I'm here anytime",
        "en_bye_5" to "Stay safe, bye!"
    )

    fun hour(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

    fun pool(kind: String): List<String> {
        val prefix = "${lang}_${kind}_"
        val items = clips.entries
            .filter { it.key.startsWith(prefix) }
            .sortedBy { it.key }
            .map { it.value }
        return if (items.isNotEmpty()) items else listOf(clips.getValue("ar_ok_1"))
    }

    /** يختار رداً مختلفاً مع حفظ lastReplyIndex لمنع تكرار نفس الرد مرتين متتاليتين */
    fun pick(kind: String): String {
        val options = pool(kind)
        return pickFrom("${lang}_$kind", options)
    }

    fun pickFrom(categoryKey: String, options: List<String>): String {
        if (options.isEmpty()) return ""
        if (options.size == 1) return options.first()
        val prev = lastReplyIndex[categoryKey] ?: -1
        val candidates = options.indices.filter { it != prev }
        val chosen = candidates.random()
        lastReplyIndex[categoryKey] = chosen
        return options[chosen]
    }

    fun isOk(text: String): Boolean = clips.any { it.key.contains("_ok_") && it.value == text }
}

class HumanVoicePlayer(private val ctx: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val prefs = ctx.getSharedPreferences("amri", Context.MODE_PRIVATE)
    private val pool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
    private val tapId = pool.load(ctx, R.raw.ui_tap, 1)
    private val doneId = pool.load(ctx, R.raw.ui_done, 1)
    private var media: MediaPlayer? = null
    private var onDone: (() -> Unit)? = null
    private var last = ""
    private var turn = 0
    private var ttsReady = false
    private lateinit var tts: TextToSpeech

    @Volatile
    var isSpeaking: Boolean = false
        private set

    var onSpeakingChanged: ((Boolean) -> Unit)? = null

    init {
        tts = TextToSpeech(ctx) { status ->
            if (status != TextToSpeech.SUCCESS) return@TextToSpeech
            ttsReady = true
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) {
                main.post { if (id == turn.toString()) finish() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                onDone(id)
            }
        })
    }

    private fun isVoiceEnabled(): Boolean = prefs.getBoolean("voice_enabled", true)

    private fun configuredRate(): Float {
        val saved = prefs.getFloat("voice_rate", 1.0f)
        return saved.coerceIn(0.85f, 1.25f)
    }

    private fun configuredDialect(): String {
        val saved = prefs.getString("dialect", "ar-PS") ?: "ar-PS"
        return if (saved == "ar-JO") "ar-PS" else saved
    }

    private fun setSpeakingState(speaking: Boolean) {
        if (isSpeaking != speaking) {
            isSpeaking = speaking
            onSpeakingChanged?.invoke(speaking)
        }
    }

    fun ui(done: Boolean) {
        if (!isVoiceEnabled()) return
        try {
            pool.play(if (done) doneId else tapId, 0.25f, 0.25f, 1, 0, 1f)
        } catch (_: Exception) {
        }
    }

    /** يمنع تكرار نفس الجملة مرتين متتاليتين عبر التبديل التلقائي ضمن مجموعة الردود */
    fun prepare(text: String): String {
        var out = text
        if (text == last) {
            val matchedKey = Voice.clips.entries.firstOrNull { it.value == text }?.key
            val kind = matchedKey?.substringBeforeLast('_')
            if (kind != null) {
                val alternatives = Voice.clips.filter { it.key.startsWith(kind) && it.value != text }.values.toList()
                if (alternatives.isNotEmpty()) {
                    out = Voice.pickFrom("clip_$kind", alternatives)
                }
            }
        }
        last = out
        return out
    }

    fun speak(text: String, done: () -> Unit) {
        stop()
        onDone = done
        val mine = turn

        if (!isVoiceEnabled() || text.isBlank()) {
            main.postDelayed({ if (mine == turn) finish() }, 180L)
            return
        }

        setSpeakingState(true)
        main.postDelayed({
            if (mine != turn) return@postDelayed
            val name = Voice.clips.entries.firstOrNull { it.value == text }?.key
            val res = if (name == null) 0 else ctx.resources.getIdentifier(name, "raw", ctx.packageName)
            media = if (res != 0) try { MediaPlayer.create(ctx, res) } catch (_: Exception) { null } else null
            val m = media
            if (m != null) {
                try {
                    m.setOnCompletionListener { finish() }
                    m.setOnErrorListener { _, _, _ -> finish(); true }
                    m.start()
                } catch (_: Exception) {
                    finish()
                }
            } else {
                speakWithOfflineTts(text, mine)
            }
        }, 0L)
    }

    private fun speakWithOfflineTts(text: String, mine: Int) {
        if (!ttsReady) {
            finish()
            return
        }
        try {
            val rate = configuredRate()
            tts.setSpeechRate(rate)
            val dialectTag = configuredDialect().lowercase(Locale.ROOT)
            val targetLang = Voice.lang.lowercase(Locale.ROOT)
            val offlineVoices = tts.voices?.filter { !it.isNetworkConnectionRequired }.orEmpty()
            val selectedVoice = if (targetLang == "ar") {
                offlineVoices.firstOrNull {
                    it.locale.toLanguageTag().lowercase(Locale.ROOT) == dialectTag
                } ?: offlineVoices.firstOrNull {
                    it.locale.language.lowercase(Locale.ROOT) == "ar"
                }
            } else {
                offlineVoices.firstOrNull {
                    it.locale.language.lowercase(Locale.ROOT) == targetLang
                }
            }
            if (selectedVoice != null) {
                tts.voice = selectedVoice
            }
            val started = selectedVoice != null &&
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, mine.toString()) == TextToSpeech.SUCCESS
            if (!started) finish()
        } catch (_: Exception) {
            finish()
        }
    }

    private fun finish() {
        try {
            media?.release()
        } catch (_: Exception) {
        }
        media = null
        setSpeakingState(false)
        val d = onDone
        onDone = null
        d?.invoke()
    }

    fun stop() {
        turn++
        onDone = null
        setSpeakingState(false)
        try {
            media?.release()
        } catch (_: Exception) {
        }
        media = null
        try {
            tts.stop()
        } catch (_: Exception) {
        }
    }
}
