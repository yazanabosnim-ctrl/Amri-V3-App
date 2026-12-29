package com.amri.app

/*
 * Amri (أَمْرِي) - Floating Living 3D Avatar Overlay Service (30fps Lightweight for Redmi 9A)
 * تطوير: يزن نزار فايز أبو سنيمة © 2026
 */

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.TextView
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class AvatarMood {
    NORMAL, HAPPY, SHY, ANGRY, SAD, PLAYFUL, CARING
}

class OverlayService : Service() {

    companion object {
        @Volatile
        var on: Boolean = false

        @Volatile
        var instance: OverlayService? = null

        private const val PREFS = "amri"
        private const val CH_ID = "amri_overlay_channel"
        private const val NOTIF_ID = 2042
        private const val FRAME_DELAY_MS = 33L // ~30fps: سلس وخفيف جداً على Redmi 9A
        const val CUSTOM_AVATAR_FILE = "amri_custom_avatar.png"
        const val KEY_CUSTOM_AVATAR_VER = "avatar_custom_ver"
    }

    @Volatile
    var busy: Boolean = false
        private set

    var currentMood: AvatarMood = AvatarMood.NORMAL
        private set

    private lateinit var wm: WindowManager
    private lateinit var prefs: SharedPreferences
    private val main = Handler(Looper.getMainLooper())

    private var avatarView: LivingAvatarView? = null
    private var avatarParams: WindowManager.LayoutParams? = null
    private var bubbleView: TextView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var screenW = 720
    private var screenH = 1600

    private var styleVariant = "robot"
    private var sizeVariant = "medium"
    private var sideVariant = "right"
    private var gaitVariant = "stand"
    private var autoShow = true
    private var companionCaring = true
    private var moveDurationMs = 480L
    private var customAvatarBitmap: Bitmap? = null
    private var loadedAvatarVer = -1L

    private val tapTimestamps = ArrayList<Long>(4)
    private var moodResetRunnable: Runnable? = null
    private var bubbleHideRunnable: Runnable? = null
    private var autoMoodRunnable: Runnable? = null
    private var blinkRunnable: Runnable? = null
    private var unblinkRunnable: Runnable? = null
    private var frameRunnable: Runnable? = null
    private var moveAnimator: ValueAnimator? = null

    private var animPhase = 0f
    private var isBlinking = false
    private var lookX = 0f
    private var lookY = 0f
    private var targetLookX = 0f
    private var targetLookY = 0f

    private val shyLines = arrayOf("إيه ده، فاجأتني!", "هيي، خلّيتني أخجل!", "أنا هنا معاك، احتاجتني؟")
    private val angryLines = arrayOf("يا عم بشويش! دوّختني!", "خلاص فهمت، بطّل تنقر عليّ!", "هدّي شوي! أنا سامعك والله!")
    private val caringLines = arrayOf("لسّا هنا؟ اشتقت أسمع صوتك!", "لا تنسى تشرب ميّه!", "ريّح عيونك شوي، أنا حارسلك.")
    private val playfulLines = arrayOf("أهلاً! حاسس إني نشيط اليوم!", "شو رأيك نحكي شوي أو نخلّص شغلة؟")
    private val happyLines = arrayOf("تم يا صاحبي!", "أمرك، جاهز لأي شيء ثاني!")
    private val blockedLines = arrayOf(StrictSafetyGuard.REFUSAL_MESSAGE)

    override fun onCreate() {
        super.onCreate()
        instance = this
        on = true
        Assistant.init(this)
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        updateScreenMetrics()
        startForegroundSafe()
        loadPrefs()
        createAvatarOverlay()
        createBubbleOverlay()
        startLivingLoop()
        scheduleNextBlink()
        scheduleNextAutoMood()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        applyPreferences()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        on = false
        busy = false
        instance = null
        stopAllRunnables()
        moveAnimator?.cancel()
        moveAnimator = null
        safeRemoveView(bubbleView)
        safeRemoveView(avatarView)
        bubbleView = null
        avatarView = null
        recycleCustomBitmap()
        try {
            Assistant.shutdown()
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    private fun startForegroundSafe() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(CH_ID, "أمري العائم", NotificationManager.IMPORTANCE_MIN)
            ch.setShowBadge(false)
            nm.createNotificationChannel(ch)
            val notif = Notification.Builder(this, CH_ID)
                .setContentTitle("أَمْرِي | Amri")
                .setContentText("الرفيق العائم جاهز بجانبك")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .build()
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun updateScreenMetrics() {
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getMetrics(dm)
        screenW = dm.widthPixels.coerceAtLeast(360)
        screenH = dm.heightPixels.coerceAtLeast(640)
    }

    private fun loadPrefs() {
        styleVariant = prefs.getString("avatar_style", "robot") ?: "robot"
        sizeVariant = prefs.getString("avatar_size", "medium") ?: "medium"
        sideVariant = prefs.getString("avatar_side", "right") ?: "right"
        gaitVariant = prefs.getString("robot_gait", "stand") ?: "stand"
        autoShow = prefs.getBoolean("avatar_auto_show", true)
        companionCaring = prefs.getBoolean("companion_caring", true)
        moveDurationMs = prefs.getInt("move_duration_ms", 480).coerceIn(150, 1200).toLong()
        reloadCustomAvatarIfNeeded()
    }

    private fun reloadCustomAvatarIfNeeded() {
        val ver = prefs.getLong(KEY_CUSTOM_AVATAR_VER, 0L)
        if (ver == loadedAvatarVer) return
        loadedAvatarVer = ver
        recycleCustomBitmap()
        val f = File(filesDir, CUSTOM_AVATAR_FILE)
        if (!f.exists() || f.length() <= 0L) return
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 256 || bounds.outHeight / sample > 256) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            customAvatarBitmap = BitmapFactory.decodeFile(f.absolutePath, opts)
        } catch (_: Exception) {
            customAvatarBitmap = null
        }
    }

    private fun recycleCustomBitmap() {
        try {
            customAvatarBitmap?.takeIf { !it.isRecycled }?.recycle()
        } catch (_: Exception) {
        }
        customAvatarBitmap = null
    }

    private fun avatarSizePx(): Int {
        val dp = when (sizeVariant) {
            "small" -> 58f
            "large" -> 86f
            else -> 72f
        }
        return (dp * resources.displayMetrics.density).toInt()
    }

    fun applyPreferences() {
        main.post {
            loadPrefs()
            val v = avatarView ?: return@post
            val p = avatarParams ?: return@post
            val sz = avatarSizePx()
            p.width = sz
            p.height = sz
            p.x = if (sideVariant == "left") 16 else (screenW - sz - 16).coerceAtLeast(0)
            v.visibility = if (autoShow) View.VISIBLE else View.GONE
            try {
                wm.updateViewLayout(v, p)
            } catch (_: Exception) {
            }
            v.invalidate()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createAvatarOverlay() {
        val sz = avatarSizePx()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        val p = WindowManager.LayoutParams(
            sz, sz, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (sideVariant == "left") 16 else (screenW - sz - 16).coerceAtLeast(0)
            y = (screenH * 0.44f).toInt()
        }

        val v = LivingAvatarView(this)
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        v.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    moveAnimator?.cancel()
                    busy = false
                    startX = p.x
                    startY = p.y
                    touchX = ev.rawX
                    touchY = ev.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - touchX).toInt()
                    val dy = (ev.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        moved = true
                        targetLookX = dx.coerceIn(-40, 40) / 40f
                        targetLookY = dy.coerceIn(-40, 40) / 40f
                        p.x = (startX + dx).coerceIn(0, (screenW - p.width).coerceAtLeast(0))
                        p.y = (startY + dy).coerceIn(60, (screenH - p.height - 60).coerceAtLeast(60))
                        try {
                            wm.updateViewLayout(v, p)
                        } catch (_: Exception) {
                        }
                        positionBubbleNearAvatar()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        handleAvatarTap()
                    } else {
                        snapToNearestEdge()
                    }
                    true
                }
                else -> false
            }
        }

        avatarParams = p
        avatarView = v
        v.visibility = if (autoShow) View.VISIBLE else View.GONE
        wm.addView(v, p)
    }

    private fun createBubbleOverlay() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        val bp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 120
        }

        val tv = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#EDF2F7"))
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(30, 18, 30, 18)
            maxWidth = (screenW * 0.68f).toInt()
            setBackgroundColor(Color.parseColor("#E60D1322"))
            visibility = View.GONE
            elevation = 8f
        }

        bubbleParams = bp
        bubbleView = tv
        wm.addView(tv, bp)
    }

    private fun handleAvatarTap() {
        if (Assistant.activeAlarmLabel != null) {
            val stopped = Assistant.stopFamilyAlarm()
            showBubble("تمام، أوقفت تنبيه «$stopped».", 2400L)
            return
        }
        val now = System.currentTimeMillis()
        tapTimestamps.removeAll { now - it > 2000L }
        tapTimestamps.add(now)
        if (tapTimestamps.size >= 3) {
            tapTimestamps.clear()
            setMood(AvatarMood.ANGRY, 3200L)
            showBubble(angryLines.random(), 2800L)
        } else {
            setMood(AvatarMood.SHY, 2700L)
            showBubble(shyLines.random(), 2400L)
        }
    }

    private fun snapToNearestEdge() {
        val p = avatarParams ?: return
        val targetX = if (p.x + p.width / 2 < screenW / 2) 16 else (screenW - p.width - 16).coerceAtLeast(0)
        animateAvatarTo(targetX, p.y, onEnd = null)
    }

    /** متوافق تماماً مع HumanIntentEngine.kt */
    fun visit(target: Rect?, beside: Boolean = false, done: () -> Unit) {
        main.post {
            val p = avatarParams
            if (target == null || p == null || !autoShow) {
                busy = false
                done()
                return@post
            }

            val sz = p.width.coerceAtLeast(avatarSizePx())
            val rawX = if (beside) {
                if (target.left > sz + 24) target.left - sz - 12
                else (target.right + 12).coerceAtMost((screenW - sz).coerceAtLeast(0))
            } else {
                target.centerX() - sz / 2
            }
            val rawY = target.centerY() - sz / 2
            val destX = rawX.coerceIn(0, (screenW - sz).coerceAtLeast(0))
            val destY = rawY.coerceIn(60, (screenH - sz - 60).coerceAtLeast(60))

            var finished = false
            val finishOnce = {
                if (!finished) {
                    finished = true
                    busy = false
                    done()
                }
            }

            busy = true
            animateAvatarTo(destX, destY, onEnd = finishOnce)
        }
    }

    private fun animateAvatarTo(targetX: Int, targetY: Int, onEnd: (() -> Unit)?) {
        val v = avatarView
        val p = avatarParams
        if (v == null || p == null) {
            onEnd?.invoke()
            return
        }
        moveAnimator?.cancel()
        val fromX = p.x
        val fromY = p.y
        val dx = targetX - fromX
        val dy = targetY - fromY
        targetLookX = dx.toFloat().coerceIn(-120f, 120f) / 120f
        targetLookY = dy.toFloat().coerceIn(-120f, 120f) / 120f

        var invoked = false
        val notifyEnd = {
            if (!invoked) {
                invoked = true
                onEnd?.invoke()
            }
        }

        moveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = moveDurationMs
            interpolator = DecelerateInterpolator()
            addUpdateListener { va ->
                val f = va.animatedValue as Float
                p.x = (fromX + dx * f).toInt()
                p.y = (fromY + dy * f).toInt()
                try {
                    wm.updateViewLayout(v, p)
                } catch (_: Exception) {
                }
                positionBubbleNearAvatar()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    notifyEnd()
                }

                override fun onAnimationCancel(animation: Animator) {
                    notifyEnd()
                }
            })
            start()
        }
    }

    fun setMood(mood: AvatarMood, durationMs: Long = 2800L) {
        main.post {
            moodResetRunnable?.let { main.removeCallbacks(it) }
            currentMood = mood
            when (mood) {
                AvatarMood.SAD -> {
                    targetLookX = 0f
                    targetLookY = 0.85f
                }
                AvatarMood.SHY -> {
                    targetLookX = 0.8f
                    targetLookY = 0.35f
                }
                AvatarMood.ANGRY -> {
                    targetLookX = 0f
                    targetLookY = -0.15f
                }
                AvatarMood.PLAYFUL -> {
                    targetLookX = if (Random.nextBoolean()) 0.7f else -0.7f
                    targetLookY = -0.25f
                }
                else -> Unit
            }
            avatarView?.invalidate()

            if (mood != AvatarMood.NORMAL && durationMs > 0L) {
                val r = Runnable {
                    currentMood = AvatarMood.NORMAL
                    targetLookX = 0f
                    targetLookY = 0f
                    avatarView?.invalidate()
                }
                moodResetRunnable = r
                main.postDelayed(r, durationMs)
            }
        }
    }

    fun onCommandSuccess() {
        setMood(AvatarMood.HAPPY, 2600L)
        if (companionCaring) showBubble(happyLines.random(), 2200L)
    }

    fun onBlockedCommand() {
        setMood(AvatarMood.ANGRY, 3400L)
        showBubble(blockedLines.random(), 3000L)
    }

    fun showBubble(text: String, durationMs: Long = 2800L) {
        main.post {
            val tv = bubbleView ?: return@post
            bubbleHideRunnable?.let { main.removeCallbacks(it) }
            tv.text = text
            positionBubbleNearAvatar()
            tv.visibility = View.VISIBLE
            val r = Runnable { tv.visibility = View.GONE }
            bubbleHideRunnable = r
            main.postDelayed(r, durationMs)
        }
    }

    private fun positionBubbleNearAvatar() {
        val ap = avatarParams ?: return
        val bp = bubbleParams ?: return
        val tv = bubbleView ?: return
        val onRight = ap.x + ap.width / 2 > screenW / 2
        val maxLeft = (screenW - 220).coerceAtLeast(16)
        bp.x = if (onRight) (ap.x - 240).coerceAtLeast(16) else (ap.x + ap.width + 12).coerceAtMost(maxLeft)
        bp.y = (ap.y - 24).coerceIn(60, (screenH - 140).coerceAtLeast(60))
        try {
            wm.updateViewLayout(tv, bp)
        } catch (_: Exception) {
        }
    }

    private fun startLivingLoop() {
        frameRunnable = object : Runnable {
            override fun run() {
                val modeBoost = when (Assistant.mode) {
                    Mode.WORKING -> 0.14f
                    Mode.LISTENING -> 0.06f + Assistant.level.coerceIn(0f, 1f) * 0.10f
                    Mode.SPEAKING -> 0.09f
                    Mode.READY -> 0f
                }
                val gaitBoost = when (gaitVariant) {
                    "run" -> 0.12f
                    "walk" -> 0.05f
                    else -> 0f
                }
                val moodSpeed = when (currentMood) {
                    AvatarMood.ANGRY -> 0.34f
                    AvatarMood.HAPPY -> 0.22f
                    AvatarMood.PLAYFUL -> 0.18f
                    AvatarMood.SHY -> 0.08f
                    AvatarMood.CARING -> 0.09f
                    AvatarMood.SAD -> 0.03f
                    AvatarMood.NORMAL -> 0.07f
                }
                val alarmBoost = if (Assistant.activeAlarmLabel != null) 0.22f else 0f
                animPhase += moodSpeed + modeBoost + gaitBoost + alarmBoost
                lookX += (targetLookX - lookX) * 0.16f
                lookY += (targetLookY - lookY) * 0.16f

                val v = avatarView
                if (v != null && v.visibility == View.VISIBLE) {
                    v.invalidate()
                }
                main.postDelayed(this, FRAME_DELAY_MS)
            }
        }
        main.post(frameRunnable!!)
    }

    private fun scheduleNextBlink() {
        val wait = Random.nextLong(3000L, 4200L)
        blinkRunnable = Runnable {
            isBlinking = true
            avatarView?.invalidate()
            unblinkRunnable = Runnable {
                isBlinking = false
                avatarView?.invalidate()
                scheduleNextBlink()
            }
            main.postDelayed(unblinkRunnable!!, 150L)
        }
        main.postDelayed(blinkRunnable!!, wait)
    }

    private fun scheduleNextAutoMood() {
        val wait = Random.nextLong(12_000L, 25_000L)
        autoMoodRunnable = Runnable {
            if (!busy && currentMood == AvatarMood.NORMAL && autoShow && Assistant.mode == Mode.READY) {
                when (Random.nextInt(100)) {
                    in 0..29 -> {
                        targetLookX = if (Random.nextBoolean()) 0.9f else -0.9f
                        targetLookY = Random.nextFloat() * 0.6f - 0.3f
                        main.postDelayed({
                            if (currentMood == AvatarMood.NORMAL) {
                                targetLookX = 0f
                                targetLookY = 0f
                            }
                        }, 2400L)
                    }
                    in 30..52 -> {
                        setMood(AvatarMood.HAPPY, 2500L)
                    }
                    in 53..76 -> {
                        setMood(AvatarMood.PLAYFUL, 3000L)
                        if (companionCaring) showBubble(playfulLines.random(), 2600L)
                    }
                    else -> {
                        setMood(AvatarMood.CARING, 3400L)
                        if (companionCaring) showBubble(caringLines.random(), 3000L)
                    }
                }
            }
            scheduleNextAutoMood()
        }
        main.postDelayed(autoMoodRunnable!!, wait)
    }

    private fun stopAllRunnables() {
        moodResetRunnable?.let { main.removeCallbacks(it) }
        bubbleHideRunnable?.let { main.removeCallbacks(it) }
        autoMoodRunnable?.let { main.removeCallbacks(it) }
        blinkRunnable?.let { main.removeCallbacks(it) }
        unblinkRunnable?.let { main.removeCallbacks(it) }
        frameRunnable?.let { main.removeCallbacks(it) }
    }

    private fun safeRemoveView(v: View?) {
        if (v == null) return
        try {
            wm.removeView(v)
        } catch (_: Exception) {
        }
    }

    // رسم خفيف بصفر تخصيصات داخل onDraw ليناسب Redmi 9A
    private inner class LivingAvatarView(ctx: Context) : View(ctx) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#060A15") }
        private val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val blushPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val path = Path()
        private val clipPath = Path()
        private val rect = RectF()
        private val srcRect = Rect()
        private val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val specPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val ringMatrix = Matrix()
        private var cachedRadius = -1f
        private var cachedPrimary = 0
        private var cachedLight = 0
        private var cachedSweep: SweepGradient? = null
        private var cachedVignette: RadialGradient? = null
        private var cachedSpec: RadialGradient? = null

        override fun onDraw(c: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w * 0.5f
            val cy = h * 0.5f
            val r = minOf(w, h) * 0.39f
            val mode = Assistant.mode
            val lvl = Assistant.level.coerceIn(0f, 1f)
            val voicePulse = when (mode) {
                Mode.LISTENING -> lvl * 0.22f + abs(sin(animPhase * 1.6f)) * 0.05f
                Mode.SPEAKING -> lvl * 0.16f + abs(sin(animPhase * 2.4f)) * 0.10f
                Mode.WORKING -> abs(sin(animPhase * 2.0f)) * 0.09f
                Mode.READY -> 0f
            }

            // الألوان مرتبطة تلقائياً بحالة Assistant.mode، مع تنبيه عاجل عند رنين تذكير الدواء/المؤقت
            val primaryColor: Int
            val lightColor: Int
            if (Assistant.activeAlarmLabel != null) {
                val urgent = sin(animPhase * 3.0f) >= 0f
                primaryColor = Color.parseColor(if (urgent) "#EF4444" else "#F59E0B")
                lightColor = Color.parseColor(if (urgent) "#FCA5A5" else "#FDE68A")
            } else {
                when (currentMood) {
                    AvatarMood.HAPPY -> {
                        primaryColor = Color.parseColor("#EAB308")
                        lightColor = Color.parseColor("#FEF08A")
                    }
                    AvatarMood.SHY -> {
                        primaryColor = Color.parseColor("#EC4899")
                        lightColor = Color.parseColor("#FBCFE8")
                    }
                    AvatarMood.ANGRY -> {
                        primaryColor = Color.parseColor("#EF4444")
                        lightColor = Color.parseColor("#FCA5A5")
                    }
                    AvatarMood.SAD -> {
                        primaryColor = Color.parseColor("#475569")
                        lightColor = Color.parseColor("#94A3B8")
                    }
                    AvatarMood.PLAYFUL -> {
                        primaryColor = Color.parseColor("#A855F7")
                        lightColor = Color.parseColor("#67E8F9")
                    }
                    AvatarMood.CARING -> {
                        primaryColor = Color.parseColor("#14B8A6")
                        lightColor = Color.parseColor("#99F6E4")
                    }
                    AvatarMood.NORMAL -> when (mode) {
                        Mode.READY -> {
                            primaryColor = Color.parseColor("#38BDF8")
                            lightColor = Color.parseColor("#BAE6FD")
                        }
                        Mode.LISTENING -> {
                            primaryColor = Color.parseColor("#10B981")
                            lightColor = Color.parseColor("#6EE7B7")
                        }
                        Mode.WORKING -> {
                            primaryColor = Color.parseColor("#F59E0B")
                            lightColor = Color.parseColor("#FDE68A")
                        }
                        Mode.SPEAKING -> {
                            primaryColor = Color.parseColor("#8B5CF6")
                            lightColor = Color.parseColor("#C4B5FD")
                        }
                    }
                }
            }

            val breathAmp = if (currentMood == AvatarMood.SAD) 0.02f else 0.055f + voicePulse * 0.16f
            val scale = 1f + sin(animPhase * 1.15f) * breathAmp
            val shakeX = if (currentMood == AvatarMood.ANGRY) sin(animPhase * 5.2f) * (w * 0.055f) else 0f
            val gaitBounce = when {
                gaitVariant == "run" || mode == Mode.WORKING -> -abs(sin(animPhase * 1.6f)) * (h * 0.055f)
                gaitVariant == "walk" || mode == Mode.LISTENING -> -abs(sin(animPhase * 1.2f)) * (h * 0.03f)
                else -> 0f
            }
            val bounceY = when (currentMood) {
                AvatarMood.HAPPY -> -abs(sin(animPhase * 1.8f)) * (h * 0.09f)
                AvatarMood.SAD -> h * 0.045f
                else -> gaitBounce
            }
            val tiltDeg = when (currentMood) {
                AvatarMood.SHY -> -9f + sin(animPhase * 0.8f) * 3f
                AvatarMood.ANGRY -> sin(animPhase * 4.5f) * 3.5f
                else -> if (gaitVariant == "run") 6f else if (gaitVariant == "walk") sin(animPhase) * 2.5f else 0f
            }

            c.save()
            c.translate(cx + shakeX, cy + bounceY)
            c.rotate(tiltDeg)
            c.scale(scale, scale)

            when (styleVariant) {
                "custom" -> {
                    val bmp = customAvatarBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        drawCustomCrystal(c, r, primaryColor, lightColor, bmp, mode, voicePulse)
                    } else {
                        drawRobot(c, r, primaryColor, lightColor, mode, voicePulse)
                    }
                }
                "orb" -> drawOrb(c, r, primaryColor, lightColor, mode, voicePulse)
                "wave" -> drawWave(c, r, primaryColor, lightColor, mode, voicePulse)
                "core" -> drawCore(c, r, primaryColor, lightColor, mode, voicePulse)
                else -> drawRobot(c, r, primaryColor, lightColor, mode, voicePulse)
            }
            c.restore()
        }

        private fun ensureCrystalShaders(r: Float, primary: Int, light: Int) {
            if (cachedRadius != r || cachedPrimary != primary || cachedLight != light) {
                cachedRadius = r
                cachedPrimary = primary
                cachedLight = light
                cachedSweep = SweepGradient(
                    0f, 0f,
                    intArrayOf(primary, light, Color.parseColor("#FFFFFF"), primary, primary),
                    floatArrayOf(0f, 0.25f, 0.45f, 0.72f, 1f)
                )
                cachedVignette = RadialGradient(
                    0f, -r * 0.14f, r * 0.96f,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb(18, 0, 0, 0),
                        Color.argb(135, 2, 6, 23),
                        Color.argb(215, 2, 6, 23)
                    ),
                    floatArrayOf(0f, 0.56f, 0.84f, 1f),
                    Shader.TileMode.CLAMP
                )
                cachedSpec = RadialGradient(
                    -r * 0.32f, -r * 0.36f, r * 0.56f,
                    intArrayOf(
                        Color.argb(175, 255, 255, 255),
                        Color.argb(55, 255, 255, 255),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.42f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
        }

        private fun drawCustomCrystal(
            c: Canvas,
            r: Float,
            primary: Int,
            light: Int,
            bmp: Bitmap,
            mode: Mode,
            voicePulse: Float
        ) {
            ensureCrystalShaders(r, primary, light)

            bgPaint.color = primary
            bgPaint.alpha = when (currentMood) {
                AvatarMood.ANGRY -> (90 + abs(sin(animPhase * 4.5f)) * 75f).toInt().coerceIn(0, 200)
                AvatarMood.SAD -> 42
                else -> (68 + voicePulse * 240f).toInt().coerceIn(0, 185)
            }
            c.drawCircle(0f, 0f, r * (1.16f + voicePulse * 0.7f), bgPaint)

            val sweep = cachedSweep
            if (sweep != null) {
                val spinFactor = when {
                    currentMood == AvatarMood.ANGRY -> 95f
                    mode == Mode.WORKING -> 84f
                    mode == Mode.SPEAKING -> 58f
                    else -> 38f
                }
                ringMatrix.setRotate((animPhase * spinFactor) % 360f)
                sweep.setLocalMatrix(ringMatrix)
                ringPaint.shader = sweep
                ringPaint.strokeWidth = r * (0.11f + voicePulse * 0.35f)
                ringPaint.alpha = 245
                c.drawCircle(0f, 0f, r * 0.96f, ringPaint)
            }

            val sphereR = r * 0.89f
            clipPath.reset()
            clipPath.addCircle(0f, 0f, sphereR, Path.Direction.CW)

            c.save()
            c.clipPath(clipPath)

            val px = (lookX * 0.55f + sin(animPhase * 0.45f) * 0.25f) * (sphereR * 0.13f)
            val py = (lookY * 0.55f + cos(animPhase * 0.38f) * 0.20f) * (sphereR * 0.13f)
            val drawR = sphereR * 1.18f
            rect.set(px - drawR, py - drawR, px + drawR, py + drawR)

            val bw = bmp.width
            val bh = bmp.height
            val side = minOf(bw, bh)
            val sx = (bw - side) / 2
            val sy = (bh - side) / 2
            srcRect.set(sx, sy, sx + side, sy + side)
            c.drawBitmap(bmp, srcRect, rect, photoPaint)

            vignettePaint.shader = cachedVignette
            c.drawCircle(0f, 0f, sphereR, vignettePaint)

            specPaint.shader = cachedSpec
            c.save()
            c.translate(-px * 0.35f, -py * 0.35f)
            c.drawCircle(0f, 0f, sphereR, specPaint)
            shinePaint.color = Color.WHITE
            shinePaint.alpha = 205
            c.drawOval(-sphereR * 0.44f, -sphereR * 0.66f, -sphereR * 0.08f, -sphereR * 0.42f, shinePaint)
            shinePaint.alpha = 235
            c.drawCircle(-sphereR * 0.28f, -sphereR * 0.54f, sphereR * 0.06f, shinePaint)
            c.restore()

            c.restore()

            ringPaint.shader = null
            ringPaint.color = Color.WHITE
            ringPaint.alpha = if (currentMood == AvatarMood.ANGRY) 130 else 85
            ringPaint.strokeWidth = r * 0.032f
            c.drawCircle(0f, 0f, sphereR, ringPaint)
        }

        private fun drawRobot(c: Canvas, r: Float, primary: Int, light: Int, mode: Mode, voicePulse: Float) {
            bgPaint.color = primary
            bgPaint.alpha = if (currentMood == AvatarMood.SAD) 36 else (72 + (voicePulse * 180f).toInt()).coerceIn(0, 175)
            c.drawCircle(0f, 0f, r * (1.12f + voicePulse * 0.45f), bgPaint)

            // هوائي يتوهج عند الاستماع
            strokePaint.color = primary
            strokePaint.strokeWidth = r * 0.075f
            strokePaint.strokeCap = Paint.Cap.ROUND
            c.drawLine(0f, -r * 0.78f, 0f, -r * 1.04f, strokePaint)
            accentPaint.color = light
            accentPaint.alpha = 255
            c.drawCircle(0f, -r * 1.08f, r * (0.11f + voicePulse * 0.14f), accentPaint)
            if (mode == Mode.LISTENING) {
                strokePaint.color = light
                strokePaint.strokeWidth = r * 0.045f
                strokePaint.alpha = 130
                c.drawCircle(0f, -r * 1.08f, r * (0.24f + voicePulse * 0.4f), strokePaint)
                strokePaint.alpha = 255
            }

            rect.set(-r * 0.96f, -r * 0.78f, r * 0.96f, r * 0.78f)
            bgPaint.color = Color.parseColor("#0B1224")
            bgPaint.alpha = 255
            c.drawRoundRect(rect, r * 0.42f, r * 0.42f, bgPaint)

            strokePaint.color = primary
            strokePaint.strokeWidth = r * 0.085f
            strokePaint.alpha = 255
            c.drawRoundRect(rect, r * 0.42f, r * 0.42f, strokePaint)

            rect.set(-r * 0.76f, -r * 0.50f, r * 0.76f, r * 0.48f)
            bgPaint.color = Color.parseColor("#060A15")
            c.drawRoundRect(rect, r * 0.28f, r * 0.28f, bgPaint)

            if (currentMood == AvatarMood.SHY || currentMood == AvatarMood.CARING) {
                blushPaint.color = if (currentMood == AvatarMood.SHY)
                    Color.parseColor("#FB7185") else Color.parseColor("#2DD4BF")
                blushPaint.alpha = if (currentMood == AvatarMood.SHY) 215 else 120
                c.drawOval(-r * 0.68f, r * 0.06f, -r * 0.30f, r * 0.30f, blushPaint)
                c.drawOval(r * 0.30f, r * 0.06f, r * 0.68f, r * 0.30f, blushPaint)
            }

            val eyeY = -r * 0.05f
            val leftEyeX = -r * 0.32f
            val rightEyeX = r * 0.32f
            val eyeR = r * 0.21f
            val px = lookX * (eyeR * 0.38f)
            val py = lookY * (eyeR * 0.32f)

            accentPaint.color = light
            accentPaint.alpha = 255
            strokePaint.color = light
            strokePaint.strokeCap = Paint.Cap.ROUND

            when (currentMood) {
                AvatarMood.HAPPY -> {
                    strokePaint.strokeWidth = r * 0.095f
                    drawHappyArc(c, leftEyeX, eyeY, eyeR)
                    drawHappyArc(c, rightEyeX, eyeY, eyeR)
                }
                AvatarMood.PLAYFUL -> {
                    c.drawCircle(leftEyeX, eyeY, eyeR, accentPaint)
                    c.drawCircle(leftEyeX + px, eyeY + py, eyeR * 0.46f, pupilPaint)
                    c.drawCircle(leftEyeX + px - eyeR * 0.14f, eyeY + py - eyeR * 0.14f, eyeR * 0.16f, shinePaint)
                    strokePaint.strokeWidth = r * 0.09f
                    drawHappyArc(c, rightEyeX, eyeY + eyeR * 0.12f, eyeR * 0.9f)
                }
                else -> {
                    if (currentMood == AvatarMood.ANGRY) {
                        strokePaint.strokeWidth = r * 0.085f
                        c.drawLine(leftEyeX - eyeR, eyeY - eyeR * 1.15f, leftEyeX + eyeR, eyeY - eyeR * 0.55f, strokePaint)
                        c.drawLine(rightEyeX + eyeR, eyeY - eyeR * 1.15f, rightEyeX - eyeR, eyeY - eyeR * 0.55f, strokePaint)
                    } else if (currentMood == AvatarMood.SAD) {
                        strokePaint.strokeWidth = r * 0.07f
                        c.drawLine(leftEyeX - eyeR, eyeY - eyeR * 0.65f, leftEyeX + eyeR, eyeY - eyeR * 1.1f, strokePaint)
                        c.drawLine(rightEyeX + eyeR, eyeY - eyeR * 0.65f, rightEyeX - eyeR, eyeY - eyeR * 1.1f, strokePaint)
                    }

                    if (isBlinking) {
                        strokePaint.strokeWidth = r * 0.08f
                        c.drawLine(leftEyeX - eyeR * 0.85f, eyeY, leftEyeX + eyeR * 0.85f, eyeY, strokePaint)
                        c.drawLine(rightEyeX - eyeR * 0.85f, eyeY, rightEyeX + eyeR * 0.85f, eyeY, strokePaint)
                    } else {
                        val ry = if (currentMood == AvatarMood.SAD) eyeR * 0.72f else if (currentMood == AvatarMood.ANGRY) eyeR * 0.82f else eyeR
                        c.drawOval(leftEyeX - eyeR, eyeY - ry, leftEyeX + eyeR, eyeY + ry, accentPaint)
                        c.drawOval(rightEyeX - eyeR, eyeY - ry, rightEyeX + eyeR, eyeY + ry, accentPaint)

                        val pr = eyeR * 0.48f
                        c.drawCircle(leftEyeX + px, eyeY + py, pr, pupilPaint)
                        c.drawCircle(rightEyeX + px, eyeY + py, pr, pupilPaint)
                        c.drawCircle(leftEyeX + px - pr * 0.3f, eyeY + py - pr * 0.3f, pr * 0.32f, shinePaint)
                        c.drawCircle(rightEyeX + px - pr * 0.3f, eyeY + py - pr * 0.3f, pr * 0.32f, shinePaint)
                    }
                }
            }

            strokePaint.strokeWidth = r * 0.065f
            val my = r * 0.28f
            when {
                mode == Mode.SPEAKING -> {
                    val mh = r * (0.065f + abs(sin(animPhase * 2.8f)) * 0.095f + voicePulse * 0.25f)
                    c.drawOval(-r * 0.20f, my - mh, r * 0.20f, my + mh, accentPaint)
                }
                currentMood == AvatarMood.SAD -> {
                    path.reset()
                    path.moveTo(-r * 0.22f, my + r * 0.09f)
                    path.quadTo(0f, my - r * 0.09f, r * 0.22f, my + r * 0.09f)
                    c.drawPath(path, strokePaint)
                }
                currentMood == AvatarMood.HAPPY || currentMood == AvatarMood.PLAYFUL || currentMood == AvatarMood.CARING -> {
                    path.reset()
                    path.moveTo(-r * 0.22f, my - r * 0.04f)
                    path.quadTo(0f, my + r * 0.14f, r * 0.22f, my - r * 0.04f)
                    c.drawPath(path, strokePaint)
                }
                currentMood == AvatarMood.ANGRY -> {
                    c.drawLine(-r * 0.22f, my + r * 0.04f, -r * 0.07f, my - r * 0.04f, strokePaint)
                    c.drawLine(-r * 0.07f, my - r * 0.04f, r * 0.07f, my + r * 0.05f, strokePaint)
                    c.drawLine(r * 0.07f, my + r * 0.05f, r * 0.22f, my - r * 0.04f, strokePaint)
                }
                else -> {
                    c.drawLine(-r * 0.18f, my, r * 0.18f, my, strokePaint)
                }
            }
        }

        private fun drawHappyArc(c: Canvas, x: Float, y: Float, er: Float) {
            path.reset()
            path.moveTo(x - er * 0.85f, y + er * 0.35f)
            path.quadTo(x, y - er * 0.8f, x + er * 0.85f, y + er * 0.35f)
            c.drawPath(path, strokePaint)
        }

        private fun drawOrb(c: Canvas, r: Float, primary: Int, light: Int, mode: Mode, voicePulse: Float) {
            bgPaint.color = primary
            bgPaint.alpha = if (currentMood == AvatarMood.SAD) 55 else (110 + (voicePulse * 200f).toInt()).coerceIn(0, 195)
            c.drawCircle(0f, 0f, r * (1.16f + voicePulse * 0.55f), bgPaint)

            bgPaint.alpha = 255
            c.drawCircle(0f, 0f, r * (0.86f + voicePulse * 0.18f), bgPaint)

            accentPaint.color = light
            accentPaint.alpha = if (currentMood == AvatarMood.SAD) 120 else 210
            c.drawCircle(-r * 0.2f, -r * 0.22f, r * 0.42f, accentPaint)

            val orbitSpeed = when (mode) {
                Mode.WORKING -> 2.4f
                Mode.SPEAKING -> 1.8f
                else -> 1.3f
            }
            val orbitR = r * (1.04f + voicePulse * 0.22f)
            val ox = cos(animPhase * orbitSpeed) * orbitR
            val oy = sin(animPhase * orbitSpeed) * orbitR
            accentPaint.alpha = 255
            c.drawCircle(ox, oy, if (currentMood == AvatarMood.ANGRY) r * 0.16f else r * 0.11f, accentPaint)
        }

        private fun drawWave(c: Canvas, r: Float, primary: Int, light: Int, mode: Mode, voicePulse: Float) {
            val freq = if (currentMood == AvatarMood.ANGRY) 9 else if (currentMood == AvatarMood.SAD) 2 else 5
            val baseAmp = when (currentMood) {
                AvatarMood.ANGRY -> r * 0.18f
                AvatarMood.HAPPY, AvatarMood.PLAYFUL -> r * 0.13f
                AvatarMood.SAD -> r * 0.025f
                else -> r * (if (mode == Mode.READY) 0.055f else 0.09f)
            }
            val amp = baseAmp + r * voicePulse * 0.45f
            for (ring in 0..2) {
                val baseR = r * (0.52f + ring * 0.24f)
                path.reset()
                val steps = 40
                for (i in 0..steps) {
                    val th = (i.toFloat() / steps) * (2f * PI.toFloat())
                    val wave = sin(th * freq + animPhase * (if (ring % 2 == 0) 1.4f else -1.2f)) * amp
                    val rad = baseR + wave
                    val px = cos(th) * rad
                    val py = sin(th) * rad
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                strokePaint.color = if (ring % 2 == 0) light else primary
                strokePaint.strokeWidth = if (currentMood == AvatarMood.ANGRY) r * 0.08f else r * 0.055f
                strokePaint.alpha = 240 - ring * 65
                c.drawPath(path, strokePaint)
            }
            accentPaint.color = light
            accentPaint.alpha = 255
            c.drawCircle(0f, 0f, r * (0.2f + voicePulse * 0.24f), accentPaint)
        }

        private fun drawCore(c: Canvas, r: Float, primary: Int, light: Int, mode: Mode, voicePulse: Float) {
            val rotSpeed = when {
                currentMood == AvatarMood.ANGRY -> 2.8f
                mode == Mode.WORKING -> 2.4f
                mode == Mode.SPEAKING -> 1.8f
                currentMood == AvatarMood.HAPPY || currentMood == AvatarMood.PLAYFUL -> 1.6f
                currentMood == AvatarMood.SAD -> 0.18f
                else -> 0.65f
            }
            c.save()
            c.rotate((animPhase * rotSpeed * 16f) % 360f)
            strokePaint.color = primary
            strokePaint.strokeWidth = r * 0.06f
            strokePaint.alpha = if (currentMood == AvatarMood.SAD) 90 else 190
            c.drawCircle(0f, 0f, r * (0.98f + voicePulse * 0.22f), strokePaint)
            c.restore()

            path.reset()
            val outer = r * (0.88f + voicePulse * 0.22f)
            val inner = r * 0.30f
            for (i in 0..7) {
                val ang = i * (PI / 4.0) - PI / 2.0
                val rad = if (i % 2 == 0) outer else inner
                val px = (cos(ang) * rad).toFloat()
                val py = (sin(ang) * rad).toFloat()
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            bgPaint.color = Color.parseColor("#0B1224")
            bgPaint.alpha = 255
            c.drawPath(path, bgPaint)

            strokePaint.color = light
            strokePaint.strokeWidth = if (currentMood == AvatarMood.ANGRY) r * 0.095f else r * 0.07f
            strokePaint.alpha = 255
            c.drawPath(path, strokePaint)

            accentPaint.color = primary
            accentPaint.alpha = 255
            c.drawCircle(0f, 0f, r * (0.18f + voicePulse * 0.22f), accentPaint)
        }
    }
}
