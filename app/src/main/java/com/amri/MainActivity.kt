package com.amri.app

/*
 * Amri (أَمْرِي) - Main Activity & Compose UI
 * تطوير: يزن نزار فايز أبو سنيمة © 2026
 */

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Rect as AndroidRect
import android.graphics.RectF as AndroidRectF
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast 
import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.viewinterop.AndroidView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.Locale
import kotlin.math.*

private val BgBrush = Brush.verticalGradient(listOf(Color(0xFF17123A), Color(0xFF080B1C), Color(0xFF020308)))
private val CardColor = Color(0x14FFFFFF)
private val CardBorder = BorderStroke(1.dp, Color(0x267C8CFF))
private val Neon = Color(0xFF8B9CFF)
private const val COPYRIGHT = "تطوير: يزن نزار فايز أبو سنيمة © 2026"
private const val NOTES_PREFS = "amri_local_notes"
private const val NOTES_KEY = "notes_json"

private enum class RobotGait(val key: String, val label: String) {
    STAND("stand", "وقوف"), WALK("walk", "مشي"), RUN("run", "جري")
}

private enum class RoutineMode(val key: String, val label: String, val desc: String) {
    SLEEP("sleep", "وضع النوم", "كتم الصوت · تخفيف السطوع · إطفاء الكشاف"),
    STUDY("study", "وضع الدراسة / العمل", "تفعيل عدم الإزعاج · مؤقت تركيز 25 دقيقة"),
    KID("kid", "وضع الطفل", "قفل الروابط الخارجية والبحث والمكالمات لحماية الصغار"),
    ELDER("elder", "وضع الكبار", "خط أكبر وأوضح · صوت أبطأ للقراءة المريحة"),
    SAVER("saver", "وضع التوفير", "تخفيف السطوع · إطفاء الكشاف · حفظ البطارية")
}

private data class LocalQuickNote(val id: String, val text: String, val createdAt: Long)

private val AvatarStyleOptions = listOf(
    "robot" to "روبوت مستقبلي",
    "orb" to "كرة طاقة حية",
    "wave" to "موجة صوتية",
    "core" to "نجمة نيون ذكية",
    "custom" to "صورة مخصصة 3D"
)

private fun guardOutcomeColor(o: GuardOutcome): Color = when (o) {
    GuardOutcome.ALLOW -> Color(0xFF34D399)
    GuardOutcome.CLARIFY -> Color(0xFFFCD34D)
    GuardOutcome.NEEDS_CONFIRM -> Color(0xFFF59E0B)
    GuardOutcome.BLOCK -> Color(0xFFEF4444)
    GuardOutcome.MISSING_REQUIREMENT -> Color(0xFFFB923C)
}

private fun loadLocalNotes(ctx: Context): List<LocalQuickNote> {
    val raw = ctx.getSharedPreferences(NOTES_PREFS, Context.MODE_PRIVATE).getString(NOTES_KEY, null) ?: return emptyList()
    return try {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id", "").trim()
                val text = o.optString("text", "").trim()
                if (id.isNotEmpty() && text.isNotEmpty()) add(LocalQuickNote(id, text, o.optLong("createdAt", 0L)))
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun saveLocalNotes(ctx: Context, notes: List<LocalQuickNote>) {
    val arr = JSONArray()
    notes.take(30).forEach { arr.put(JSONObject().put("id", it.id).put("text", it.text).put("createdAt", it.createdAt)) }
    ctx.getSharedPreferences(NOTES_PREFS, Context.MODE_PRIVATE).edit().putString(NOTES_KEY, arr.toString()).apply()
}

private fun modeColor(m: Mode) = when (m) {
    Mode.READY -> Color(0xFF38BDF8)
    Mode.LISTENING -> Color(0xFF10B981)
    Mode.WORKING -> Color(0xFFF59E0B)
    Mode.SPEAKING -> Color(0xFF8B5CF6)
}

private fun modeText(m: Mode) = when (m) {
    Mode.READY -> "جاهز للاستماع"
    Mode.LISTENING -> "يسمعك"
    Mode.WORKING -> "ينفّذ"
    Mode.SPEAKING -> "يرد"
}

private fun moodPrimaryColor(mood: AvatarMood, mode: Mode) = when (mood) {
    AvatarMood.HAPPY -> Color(0xFFEAB308)
    AvatarMood.SHY -> Color(0xFFF472B6)
    AvatarMood.ANGRY -> Color(0xFFEF4444)
    AvatarMood.SAD -> Color(0xFF64748B)
    AvatarMood.PLAYFUL -> Color(0xFFA855F7)
    AvatarMood.CARING -> Color(0xFF14B8A6)
    AvatarMood.NORMAL -> modeColor(mode)
}

private fun moodLightColor(mood: AvatarMood, mode: Mode) = when (mood) {
    AvatarMood.HAPPY -> Color(0xFFFEF08A)
    AvatarMood.SHY -> Color(0xFFFBCFE8)
    AvatarMood.ANGRY -> Color(0xFFFCA5A5)
    AvatarMood.SAD -> Color(0xFFCBD5E1)
    AvatarMood.PLAYFUL -> Color(0xFF67E8F9)
    AvatarMood.CARING -> Color(0xFF99F6E4)
    AvatarMood.NORMAL -> when (mode) {
        Mode.READY -> Color(0xFFBAE6FD)
        Mode.LISTENING -> Color(0xFF6EE7B7)
        Mode.WORKING -> Color(0xFFFDE68A)
        Mode.SPEAKING -> Color(0xFFC4B5FD)
    }
}

private fun moodLabel(mood: AvatarMood) = when (mood) {
    AvatarMood.NORMAL -> "هادئ"
    AvatarMood.HAPPY -> "سعيد"
    AvatarMood.SHY -> "خجول"
    AvatarMood.ANGRY -> "تحذير"
    AvatarMood.SAD -> "قلق لطيف"
    AvatarMood.PLAYFUL -> "مرح"
    AvatarMood.CARING -> "مهتم"
}

private fun formatCountdown(ms: Long): String {
    val sec = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L)
}

private fun DrawScope.drawRobotLimb(
    pivot: Offset, angleDeg: Float, fill: Color, stroke: Color, strokeW: Float,
    topLeft: Offset, size: Size, radius: Float,
    bootColor: Color? = null, bootTopLeft: Offset? = null, bootSize: Size? = null,
    handColor: Color? = null, handCenter: Offset? = null, handRadius: Float = 0f
) {
    withTransform({ rotate(degrees = angleDeg, pivot = pivot) }) {
        val cr = CornerRadius(radius, radius)
        drawRoundRect(fill, topLeft, size, cr)
        drawRoundRect(stroke, topLeft, size, cr, style = Stroke(width = strokeW))
        if (bootColor != null && bootTopLeft != null && bootSize != null) {
            drawRoundRect(bootColor, bootTopLeft, bootSize, CornerRadius(radius * 0.62f, radius * 0.62f))
        }
        if (handColor != null && handCenter != null) drawCircle(handColor, handRadius, handCenter)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val prefs = Assistant.prefs(this)
        prefs.edit().apply {
            remove("confirm")
            if (prefs.getString("dialect", null) == "ar-JO") putString("dialect", "ar-PS")
            apply()
        }
        Assistant.init(AmriService.instance ?: this)
        RemoteConfig.fetch()
        setContent {
            MaterialTheme(darkColorScheme(primary = Neon)) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF020308), contentColor = Color.White) {
                AmriWebViewShell() 
                }
            }
        }
    }

    override fun onStart() { super.onStart(); Assistant.visible = true }
    override fun onStop() { Assistant.visible = false; super.onStop() }
    override fun onDestroy() { if (isFinishing && !OverlayService.on) Assistant.shutdown(); super.onDestroy() }

    private fun readBatteryPercent(): Int = try {
        val pct = getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        if (pct in 1..100) pct else 80
    } catch (_: Exception) { 80 }

    private fun isLateNightHour(): Boolean {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return h >= 22 || h < 6
    }

    private fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun toggleAvatar(want: Boolean) {
        val service = Intent(this, OverlayService::class.java)
        Assistant.prefs(this).edit().putBoolean("avatar_enabled", want).apply()
        if (!want) { stopService(service); return }
        if (!granted(Manifest.permission.RECORD_AUDIO)) return
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "اسمح بالظهور فوق التطبيقات وارجع فعّل المفتاح", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service) else startService(service)
        }
    }

    private fun openOfflineVoiceDownload() {
        val voskReady = ThreeGuards.hasVoskModel(this)
        val msg = if (voskReady) {
            "حزمة Vosk العربية أوفلاين متوفرة ويمكنك أيضاً تحديث حزمة Google الصوتية"
        } else {
            "أضف مجلد ${Assistant.VOSK_MODEL_DIR} للعمل أوفلاين، أو نزّل العربية من التعرّف على الكلام بدون إنترنت"
        }
        val google = Intent().setComponent(
            ComponentName("com.google.android.googlequicksearchbox", "com.google.android.voicesearch.greco3.languagepack.InstallActivity")
        )
        for (intent in listOf(google, Intent(Settings.ACTION_VOICE_INPUT_SETTINGS), Intent(Settings.ACTION_SETTINGS))) {
            try {
                startActivity(intent)
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                return
            } catch (_: Exception) {}
        }
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    private fun loadCustomAvatarBitmap(): Bitmap? {
        val f = File(filesDir, OverlayService.CUSTOM_AVATAR_FILE)
        if (!f.exists() || f.length() <= 0L) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 256 || bounds.outHeight / sample > 256) sample *= 2
            BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply {
                inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888
            })
        } catch (_: Exception) { null }
    }

    private fun saveCustomAvatarUri(uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2
            val decoded = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
                    inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888
                })
            } ?: return null
            val size = 256
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val side = minOf(decoded.width, decoded.height)
            val sx = (decoded.width - side) / 2
            val sy = (decoded.height - side) / 2
            AndroidCanvas(out).drawBitmap(decoded, AndroidRect(sx, sy, sx + side, sy + side), AndroidRectF(0f, 0f, size.toFloat(), size.toFloat()), null)
            if (!decoded.isRecycled && decoded !== out) decoded.recycle()
            FileOutputStream(File(filesDir, OverlayService.CUSTOM_AVATAR_FILE)).use { out.compress(Bitmap.CompressFormat.PNG, 92, it) }
            Assistant.prefs(this).edit()
                .putLong(OverlayService.KEY_CUSTOM_AVATAR_VER, System.currentTimeMillis())
                .putString("avatar_style", "custom").apply()
            OverlayService.instance?.applyPreferences()
            Toast.makeText(this, "تم تحديث صورة المجسم الثلاثي الأبعاد!", Toast.LENGTH_SHORT).show()
            out
        } catch (_: Exception) {
            Toast.makeText(this, "تعذّر تحميل الصورة، جرّب صورة أخرى", Toast.LENGTH_SHORT).show()
            null
        }
    }

    private fun clearCustomAvatar() {
        try {
            File(filesDir, OverlayService.CUSTOM_AVATAR_FILE).delete()
            File(filesDir, "custom_avatar.png").delete()
        } catch (_: Exception) {}
        val prefs = Assistant.prefs(this)
        val editor = prefs.edit().remove("avatar_custom_path").putLong(OverlayService.KEY_CUSTOM_AVATAR_VER, System.currentTimeMillis())
        if (prefs.getString("avatar_style", "robot") == "custom") editor.putString("avatar_style", "robot")
        editor.apply()
        OverlayService.instance?.applyPreferences()
        Toast.makeText(this, "تمت إعادة ضبط صورة المجسم", Toast.LENGTH_SHORT).show()
    }

    private fun loadAppIconBitmap(): Bitmap? = try {
        val drawable = packageManager.getApplicationIcon(packageName)
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, 128, 128)
        drawable.draw(AndroidCanvas(bmp))
        bmp
    } catch (_: Exception) { null }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Screen() {
        val prefs = remember { Assistant.prefs(this@MainActivity) }
        var settingsOpen by remember { mutableStateOf(false) }
        var routinesOpen by remember { mutableStateOf(false) }
        var avatarVer by remember { mutableLongStateOf(prefs.getLong(OverlayService.KEY_CUSTOM_AVATAR_VER, 0L)) }
        var activeStyle by remember { mutableStateOf(prefs.getString("avatar_style", "robot") ?: "robot") }
        var manualGait by remember {
            val saved = prefs.getString("robot_gait", RobotGait.STAND.key) ?: RobotGait.STAND.key
            mutableStateOf(RobotGait.entries.firstOrNull { it.key == saved } ?: RobotGait.STAND)
        }
        var activeRoutine by remember { mutableStateOf<RoutineMode?>(null) }
        var kidMode by remember { mutableStateOf(FamilyStore.isKidMode(this@MainActivity)) }
        var elderMode by remember { mutableStateOf(FamilyStore.isElderMode(this@MainActivity)) }
        var familyTimers by remember { mutableStateOf(FamilyStore.getTimers(this@MainActivity)) }
        var familyList by remember { mutableStateOf(FamilyStore.getList(this@MainActivity)) }
        var pomodoroEndAt by remember { mutableLongStateOf(0L) }
        var pomodoroText by remember { mutableStateOf<String?>(null) }
        var notes by remember { mutableStateOf(loadLocalNotes(this@MainActivity)) }
        var pendingConfirmCommand by remember { mutableStateOf<String?>(null) }
        var pendingConfirmAction by remember { mutableStateOf<(() -> Unit)?>(null) }
        var pendingConfirmReason by remember { mutableStateOf("") }
        val appIconBmp = remember { loadAppIconBitmap() }
        val customBmp = remember(settingsOpen, avatarVer) { loadCustomAvatarBitmap() }
        val batteryPct = remember(Assistant.mode, routinesOpen) { readBatteryPercent() }
        val lastGuardReport = Assistant.lastGuardReport
        val activeAlarm = Assistant.activeAlarmLabel
        val fontBoost = if (elderMode) 3f else 0f

        LaunchedEffect(Assistant.mode, Assistant.reply, Assistant.familyTimersVersion, routinesOpen) {
            kidMode = FamilyStore.isKidMode(this@MainActivity)
            elderMode = FamilyStore.isElderMode(this@MainActivity)
            familyTimers = FamilyStore.getTimers(this@MainActivity)
            familyList = FamilyStore.getList(this@MainActivity)
        }

        val pickAvatarQuick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) saveCustomAvatarUri(uri)?.let {
                avatarVer = prefs.getLong(OverlayService.KEY_CUSTOM_AVATAR_VER, 0L)
                activeStyle = "custom"
            }
        }

        val executeGuarded: (String, Boolean, (() -> Unit)?) -> Unit = { rawCmd, confirmed, customExec ->
            val triggers = CustomCommandsStore.getAll(this@MainActivity).map { it.trigger }
            val report = ThreeGuards.runPipeline(this@MainActivity, rawCmd, confirmed, triggers)
            Assistant.lastGuardReport = report
            val g2 = report.guard2
            val g3 = report.guard3
            when {
               report.approved -> {
                    AmriLearner.recordApprovedCommand(this@MainActivity, rawCmd, report)
                    pendingConfirmCommand = null
                    pendingConfirmAction = null
                    if (customExec != null) customExec() else Assistant.command(rawCmd, confirmed = confirmed)
                }
                report.guard1.outcome != GuardOutcome.ALLOW -> {
                    OverlayService.instance?.setMood(AvatarMood.CARING, 2400L)
                    Assistant.heard = rawCmd
                    Assistant.reply = report.guard1.detail
                    OverlayService.instance?.showBubble(report.guard1.detail, 3000L)
                }
                g2 != null && g2.outcome == GuardOutcome.BLOCK -> {
                    OverlayService.instance?.onBlockedCommand()
                    Assistant.heard = rawCmd
                    val shown = if (g2.detail.startsWith(StrictSafetyGuard.REFUSAL_MESSAGE)) {
                        StrictSafetyGuard.REFUSAL_MESSAGE
                    } else g2.detail
                    Assistant.reply = shown
                    Assistant.say(shown)
                }
                g2 != null && g2.outcome == GuardOutcome.NEEDS_CONFIRM -> {
                    OverlayService.instance?.setMood(AvatarMood.CARING, 3200L)
                    Assistant.heard = rawCmd
                    pendingConfirmCommand = rawCmd
                    pendingConfirmAction = customExec
                    pendingConfirmReason = g2.detail
                }
                g3 != null && g3.outcome != GuardOutcome.ALLOW -> {
                    OverlayService.instance?.setMood(AvatarMood.SAD, 2600L)
                    Assistant.heard = rawCmd
                    Assistant.reply = g3.detail
                    Toast.makeText(this@MainActivity, g3.detail, Toast.LENGTH_LONG).show()
                }
                else -> {
                    val detail = report.summary.ifBlank { "تعذّر التنفيذ لنقص الصلاحيات أو البيئة." }
                    OverlayService.instance?.setMood(AvatarMood.SAD, 2600L)
                    Assistant.heard = rawCmd
                    Assistant.reply = detail
                    Toast.makeText(this@MainActivity, detail, Toast.LENGTH_LONG).show()
                }
            }
        }

        val activateRoutine: (RoutineMode?) -> Unit = { routine ->
            when (routine) {
                null -> { activeRoutine = null; pomodoroEndAt = 0L; Assistant.say("تم إلغاء الوضع الحالي.") }
                RoutineMode.SLEEP -> executeGuarded("وضع النوم", false) {
                    activeRoutine = RoutineMode.SLEEP; pomodoroEndAt = 0L; Assistant.command("وضع النوم", confirmed = true)
                }
                RoutineMode.STUDY -> executeGuarded("وضع الدراسة", false) {
                    activeRoutine = RoutineMode.STUDY
                    pomodoroEndAt = System.currentTimeMillis() + 25L * 60L * 1000L
                    FamilyStore.addTimer(this@MainActivity, "جلسة الدراسة", "study", pomodoroEndAt, false)
                    Assistant.refreshFamilyTimers()
                    Assistant.say("فعّلتلك وضع الدراسة وبلّشت مؤقت تركيز 25 دقيقة. بالتوفيق!")
                }
                RoutineMode.KID -> {
                    if (kidMode) {
                        executeGuarded("إلغاء وضع الطفل", false) {
                            FamilyStore.setKidMode(this@MainActivity, false)
                            kidMode = false
                            if (activeRoutine == RoutineMode.KID) activeRoutine = null
                            Assistant.say("تم إيقاف وضع الطفل.")
                        }
                    } else {
                        executeGuarded("وضع الطفل", false) {
                            FamilyStore.setKidMode(this@MainActivity, true)
                            kidMode = true
                            activeRoutine = RoutineMode.KID
                            Assistant.say("فعّلت وضع الطفل: تم قفل الروابط الخارجية والبحث والمكالمات.")
                        }
                    }
                }
                RoutineMode.ELDER -> {
                    val nextState = !elderMode
                    executeGuarded(if (nextState) "وضع الكبار" else "إلغاء وضع الكبار", false) {
                        FamilyStore.setElderMode(this@MainActivity, nextState)
                        elderMode = nextState
                        activeRoutine = if (nextState) RoutineMode.ELDER else null
                        Assistant.say(
                            if (nextState) "فعّلت وضع الكبار: الخط صار أكبر والصوت أبطأ وأوضح."
                            else "تم إيقاف وضع الكبار."
                        )
                    }
                }
                RoutineMode.SAVER -> executeGuarded("وضع التوفير", false) {
                    activeRoutine = RoutineMode.SAVER; pomodoroEndAt = 0L; Assistant.command("وضع التوفير", confirmed = true)
                }
            }
        }

        LaunchedEffect(pomodoroEndAt) {
            if (pomodoroEndAt <= 0L) { pomodoroText = null; return@LaunchedEffect }
            while (pomodoroEndAt > System.currentTimeMillis()) {
                pomodoroText = formatCountdown(pomodoroEndAt - System.currentTimeMillis())
                delay(1000L)
            }
            pomodoroEndAt = 0L; pomodoroText = null
            if (activeRoutine == RoutineMode.STUDY) activeRoutine = null
            if (Assistant.activeAlarmLabel == null) {
                Assistant.say("خلص مؤقت التركيز! خذ استراحة خفيفة واشرب مي.")
            }
        }

        val effectiveGait = when {
            Assistant.mode == Mode.WORKING -> RobotGait.RUN
            Assistant.mode == Mode.LISTENING && manualGait == RobotGait.STAND -> RobotGait.WALK
            else -> manualGait
        }

        Column(Modifier.fillMaxSize().background(BgBrush).safeDrawingPadding()) {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF0E162B))
                                .border(1.dp, Color(0x447DD3FC), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (appIconBmp != null && !appIconBmp.isRecycled) {
                                Image(appIconBmp.asImageBitmap(), "أيقونة أمري", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            } else Icon(Icons.Rounded.SmartToy, null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(18.dp))
                        }
                        Column {
                            Text("أَمْرِي | Amri", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                            Text("مساعدك الصوتي أوفلاين", fontSize = 10.sp, color = Color(0xFF94A3B8))
                        }
                    }
                },
                actions = {
                    IconButton({ routinesOpen = true }) { Icon(Icons.Rounded.Tune, "الأوضاع والملاحظات", tint = Color(0xFF7DD3FC)) }
                    IconButton({ settingsOpen = true }) { Icon(Icons.Rounded.Settings, "الإعدادات", tint = Neon) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = Color.White),
                windowInsets = WindowInsets(0)
            )

            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeAlarm != null) {
                    ActiveAlarmBanner(activeAlarm, fontBoost) {
                        Assistant.stopFamilyAlarm()
                    }
                }
                StatusStrip(batteryPct, activeRoutine, pomodoroText, notes.size, kidMode, elderMode, familyTimers.size, familyList.count { !it.done })
                HeroAvatarStage(activeStyle, customBmp, effectiveGait)
                LiveMotionPreviewSection(
                    manualGait = manualGait,
                    activeStyle = activeStyle,
                    customBmp = customBmp,
                    onSelectGait = { g ->
                        manualGait = g
                        prefs.edit().putString("robot_gait", g.key).apply()
                        OverlayService.instance?.applyPreferences()
                    },
                    onSelectStyle = { key ->
                        if (key == "custom" && customBmp == null) {
                            pickAvatarQuick.launch("image/*")
                        } else {
                            activeStyle = key
                            prefs.edit().putString("avatar_style", key).apply()
                            OverlayService.instance?.applyPreferences()
                        }
                    }
                )
                Conversation(fontBoost)
                lastGuardReport?.let { ThreeGuardsReportCard(it, fontBoost) }
                QuickChips(
                    onActivateRoutine = { activateRoutine(it) },
                    onGuardedCommand = { cmd -> executeGuarded(cmd, false, null) }
                )
                Controls()
                Footer()
            }
        }

        if (routinesOpen) {
            QuickRoutinesDialog(
                batteryPct = batteryPct,
                isLateNight = isLateNightHour(),
                activeRoutine = activeRoutine,
                kidMode = kidMode,
                elderMode = elderMode,
                pomodoroText = pomodoroText,
                notes = notes,
                timers = familyTimers,
                listItems = familyList,
                onActivateRoutine = activateRoutine,
                onAddQuickTimer = { label, kind, mins, repeatDaily ->
                    val target = System.currentTimeMillis() + mins * 60L * 1000L
                    FamilyStore.addTimer(this@MainActivity, label, kind, target, repeatDaily)
                    Assistant.refreshFamilyTimers()
                    familyTimers = FamilyStore.getTimers(this@MainActivity)
                    Assistant.say("ضبطت تنبيه «$label» بعد $mins دقيقة. قل اسكت لإيقاف التنبيه.")
                },
                onDeleteTimer = { id ->
                    FamilyStore.removeTimer(this@MainActivity, id)
                    Assistant.refreshFamilyTimers()
                    familyTimers = FamilyStore.getTimers(this@MainActivity)
                },
                onAddListItem = { raw ->
                    val t = raw.trim()
                    if (t.isNotEmpty()) {
                        executeGuarded("أضف $t للقائمة", false) {
                            FamilyStore.addListItem(this@MainActivity, t)
                            familyList = FamilyStore.getList(this@MainActivity)
                            Assistant.say("أضفت «$t» للقائمة.")
                        }
                    }
                },
                onToggleListItem = { id ->
                    FamilyStore.toggleListItem(this@MainActivity, id)
                    familyList = FamilyStore.getList(this@MainActivity)
                },
                onDeleteListItem = { id ->
                    FamilyStore.removeListItem(this@MainActivity, id)
                    familyList = FamilyStore.getList(this@MainActivity)
                },
                onReadList = { executeGuarded("اقرأ القائمة", false, null) },
                onClearList = {
                    executeGuarded("امسح القائمة", false) {
                        FamilyStore.clearList(this@MainActivity)
                        familyList = emptyList()
                        Assistant.say("تم مسح القائمة بالكامل.")
                    }
                },
                onRunFamilyPrompt = { cmd -> executeGuarded(cmd, false, null) },
                onAddNote = { raw ->
                    val t = raw.trim()
                    if (t.isNotEmpty()) {
                        notes = (listOf(LocalQuickNote(System.currentTimeMillis().toString(), t, System.currentTimeMillis())) + notes).take(30)
                        saveLocalNotes(this@MainActivity, notes)
                    }
                },
                onDeleteNote = { id -> notes = notes.filterNot { it.id == id }; saveLocalNotes(this@MainActivity, notes) },
                onClearNotes = { notes = emptyList(); saveLocalNotes(this@MainActivity, emptyList()) },
                onClose = { routinesOpen = false }
            )
        }

        if (settingsOpen) {
            val syncAvatar = {
                avatarVer = prefs.getLong(OverlayService.KEY_CUSTOM_AVATAR_VER, 0L)
                activeStyle = prefs.getString("avatar_style", "robot") ?: "robot"
                val savedGait = prefs.getString("robot_gait", RobotGait.STAND.key) ?: RobotGait.STAND.key
                manualGait = RobotGait.entries.firstOrNull { it.key == savedGait } ?: RobotGait.STAND
            }
            SettingsDialog(lastGuardReport = lastGuardReport, onAvatarChanged = syncAvatar, close = { syncAvatar(); settingsOpen = false })
        }

        if (pendingConfirmCommand != null) {
            val cmdToRun = pendingConfirmCommand!!
            val actionToRun = pendingConfirmAction
            AlertDialog(
                onDismissRequest = { pendingConfirmCommand = null; pendingConfirmAction = null },
                icon = { Icon(Icons.Rounded.Security, null, tint = Color(0xFFF59E0B)) },
                title = { Text("تأكيد الحارس الثاني — أمر حساس") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("الأمر المطلوب: «$cmdToRun»", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(pendingConfirmReason, fontSize = 12.sp, color = Color(0xFFCBD5E1))
                        Text("لن يتم التنفيذ إلا بعد موافقتك الصريحة.", fontSize = 11.sp, color = Color(0xFFFCD34D))
                    }
                },
                confirmButton = {
                    TextButton({
                        pendingConfirmCommand = null
                        pendingConfirmAction = null
                        executeGuarded(cmdToRun, true, actionToRun)
                    }) { Text("تأكيد التنفيذ") }
                },
                dismissButton = {
                    TextButton({
                        pendingConfirmCommand = null
                        pendingConfirmAction = null
                        Assistant.reply = "تم إلغاء الأمر الحساس حفاظاً على أمانك."
                        OverlayService.instance?.setMood(AvatarMood.NORMAL, 1200L)
                    }) { Text("إلغاء") }
                }
            )
        }

        UpdateDialog()
    }

    @Composable
    private fun ActiveAlarmBanner(label: String, fontBoost: Float, onStop: () -> Unit) {
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0x33EF4444)),
            border = BorderStroke(1.5.dp, Color(0xFFEF4444))
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Alarm, null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(22.dp))
                    Text("تنبيه شغّال: «$label»", fontSize = (15f + fontBoost).sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Text("سيستمر التنبيه حتى تقول «اسكت» أو تضغط الزر أدناه.", fontSize = (11f + fontBoost * 0.5f).sp, color = Color(0xFFFEE2E2), textAlign = TextAlign.Center)
                Button(onClick = onStop, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))) {
                    Icon(Icons.Rounded.StopCircle, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("إيقاف التنبيه (اسكت)", fontSize = (13f + fontBoost * 0.5f).sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    @Composable
    private fun StatusStrip(
        batteryPct: Int,
        activeRoutine: RoutineMode?,
        pomodoroText: String?,
        notesCount: Int,
        kidMode: Boolean,
        elderMode: Boolean,
        timersCount: Int,
        listCount: Int
    ) {
        val mode = Assistant.mode
        val mood = OverlayService.instance?.currentMood ?: AvatarMood.NORMAL
        val online = remember(mode) { ThreeGuards.isOnline(this@MainActivity) }
        val voskReady = remember(mode) { ThreeGuards.hasVoskModel(this@MainActivity) }
        val engineLabel = when {
            online && ThreeGuards.hasSpeechRecognizer(this@MainActivity) -> "SpeechRecognizer"
            voskReady -> "Vosk أوفلاين"
            else -> "أضف حزمة Vosk"
        }
        val color = moodPrimaryColor(mood, mode)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(if (online) Icons.Rounded.Wifi else Icons.Rounded.WifiOff, null, Modifier.size(16.dp), color)
                Text("${if (online) "متصل" else "أوفلاين"} • ${modeText(mode)} • ${moodLabel(mood)}", color = color, fontSize = (if (elderMode) 15f else 13f).sp, fontWeight = FontWeight.Medium)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(engineLabel, fontSize = 11.sp, color = if (online || voskReady) Color(0xFF7DD3FC) else Color(0xFFFCD34D))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(if (batteryPct < 15) Icons.Rounded.BatteryStd else Icons.Rounded.BatteryChargingFull, null, tint = if (batteryPct < 15) Color(0xFFFB7185) else Color(0xFF94A3B8), modifier = Modifier.size(14.dp))
                    Text("· البطارية $batteryPct%", fontSize = 11.sp, color = if (batteryPct < 15) Color(0xFFFDA4AF) else Color(0xFF94A3B8))
                }
                if (kidMode) Text("· وضع الطفل", fontSize = 11.sp, color = Color(0xFF2DD4BF), fontWeight = FontWeight.SemiBold)
                if (elderMode) Text("· وضع الكبار", fontSize = 11.sp, color = Color(0xFFFDE047), fontWeight = FontWeight.SemiBold)
                if (activeRoutine != null && activeRoutine != RoutineMode.KID && activeRoutine != RoutineMode.ELDER) Text("· ${activeRoutine.label}", fontSize = 11.sp, color = Color(0xFFBAE6FD))
                if (pomodoroText != null) Text("· تركيز $pomodoroText", fontSize = 11.sp, color = Color(0xFF6EE7B7))
                if (timersCount > 0) Text("· $timersCount مؤقت", fontSize = 11.sp, color = Color(0xFFFDBA74))
                if (listCount > 0) Text("· $listCount بالقائمة", fontSize = 11.sp, color = Color(0xFFBAE6FD))
                if (notesCount > 0) Text("· $notesCount ملاحظات", fontSize = 11.sp, color = Color(0xFFCBD5E1))
            }
        }
    }

    @Composable
    private fun HeroAvatarStage(avatarStyle: String, customBmp: Bitmap?, gait: RobotGait) {
        val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) Assistant.listen() }
        val mode = Assistant.mode
        val mood = OverlayService.instance?.currentMood ?: AvatarMood.NORMAL
        val primary = moodPrimaryColor(mood, mode)
        val light = moodLightColor(mood, mode)
        val lvl = Assistant.level.coerceIn(0f, 1f)
        val tr = rememberInfiniteTransition(label = "heroRing")
        val ringRot by tr.animateFloat(
            0f, 360f,
            infiniteRepeatable(tween(if (mode == Mode.WORKING) 2400 else 5800, easing = LinearEasing), RepeatMode.Restart),
            label = "ringRot"
        )
        val glowPulse by tr.animateFloat(0.92f, 1.06f, infiniteRepeatable(tween(1300), RepeatMode.Reverse), label = "glowPulse")

        Column(
            Modifier.fillMaxWidth().clickable {
                if (granted(Manifest.permission.RECORD_AUDIO)) Assistant.listen() else mic.launch(Manifest.permission.RECORD_AUDIO)
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(Modifier.size(236.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val radius = size.minDimension * 0.45f * glowPulse + lvl * 10f
                    drawCircle(
                        Brush.radialGradient(listOf(primary.copy(alpha = 0.28f + lvl * 0.18f), Color(0xFF0A1022), Color.Transparent)),
                        size.minDimension * 0.50f
                    )
                    drawCircle(Color(0xFF070C18), size.minDimension * 0.42f)
                    rotate(ringRot) {
                        drawCircle(
                            Brush.sweepGradient(listOf(primary, light, Color.White.copy(alpha = 0.85f), primary)),
                            radius.coerceAtMost(size.minDimension * 0.47f),
                            style = Stroke(width = 4.5.dp.toPx() + lvl * 4f)
                        )
                    }
                }
                when {
                    avatarStyle == "custom" && customBmp != null && !customBmp.isRecycled -> Crystal3DPreview("custom", customBmp, 168.dp, false)
                    avatarStyle == "robot" -> FullBodyRobotCanvas(gait, mood, mode, lvl, Modifier.size(188.dp))
                    else -> Crystal3DPreview(avatarStyle, customBmp, 156.dp, false)
                }
            }
            Text(
                when (mode) {
                    Mode.READY -> "اضغط للتحدث"
                    Mode.LISTENING -> "عم أسمعك الآن..."
                    Mode.WORKING -> "جارٍ التنفيذ..."
                    Mode.SPEAKING -> "أَمْرِي بيرد الآن"
                },
                fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = light
            )
            Text(
                when (mode) {
                    Mode.READY -> "جاهز للاستماع · ${gait.label}"
                    Mode.LISTENING -> "مستوى الصوت ${(lvl * 100).roundToInt()}%"
                    Mode.WORKING -> "جاري المعالجة والتحقق الأمني..."
                    Mode.SPEAKING -> "يرد عليك بالصوت والنص"
                },
                fontSize = 12.sp, color = Color(0xFF94A3B8)
            )
        }
    }

    @Composable
    private fun LiveMotionPreviewSection(
        manualGait: RobotGait,
        activeStyle: String,
        customBmp: Bitmap?,
        onSelectGait: (RobotGait) -> Unit,
        onSelectStyle: (String) -> Unit
    ) {
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = CardColor, contentColor = Color.White),
            border = CardBorder
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = modeColor(Assistant.mode), modifier = Modifier.size(18.dp))
                    Text("معاينة حية للحركة", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        RobotGait.STAND to Icons.Rounded.AccessibilityNew,
                        RobotGait.WALK to Icons.AutoMirrored.Rounded.DirectionsWalk,
                        RobotGait.RUN to Icons.AutoMirrored.Rounded.DirectionsRun
                    ).forEach { (g, icon) ->
                        FilterChip(
                            selected = manualGait == g,
                            onClick = { onSelectGait(g) },
                            label = { Text(g.label, fontSize = 12.sp) },
                            leadingIcon = { Icon(icon, null, Modifier.size(16.dp)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AvatarStyleOptions.forEach { (key, label) ->
                        val sel = activeStyle == key
                        Card(
                            Modifier.width(102.dp).clickable { onSelectStyle(key) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = if (sel) modeColor(Assistant.mode).copy(alpha = 0.2f) else Color(0x0DFFFFFF)),
                            border = BorderStroke(1.dp, if (sel) modeColor(Assistant.mode) else Color(0x22FFFFFF))
                        ) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                AvatarMiniPreview(key, sel, customBmp, size = 38.dp)
                                Spacer(Modifier.height(4.dp))
                                Text(label, fontSize = 10.sp, textAlign = TextAlign.Center, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun FullBodyRobotCanvas(gait: RobotGait, mood: AvatarMood, mode: Mode, voiceLevel: Float, modifier: Modifier = Modifier) {
        val infinite = rememberInfiniteTransition(label = "fullRobot")
        val cycle by infinite.animateFloat(
            0f, (2.0 * PI).toFloat(),
            infiniteRepeatable(tween(when (gait) { RobotGait.STAND -> 2800; RobotGait.WALK -> 1150; RobotGait.RUN -> 620 }, easing = LinearEasing), RepeatMode.Restart),
            label = "cycle"
        )
        val blinkWave by infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart), label = "blink")
        val primary = moodPrimaryColor(mood, mode)
        val light = moodLightColor(mood, mode)
        val isBlinking = blinkWave > 0.94f && mood != AvatarMood.HAPPY

        Canvas(modifier) {
            val w = size.width; val h = size.height; val cx = w * 0.5f
            val strideAmp = when (gait) { RobotGait.STAND -> 0f; RobotGait.WALK -> 24f; RobotGait.RUN -> 44f }
            val bobAmp = when (gait) { RobotGait.STAND -> h * 0.012f; RobotGait.WALK -> h * 0.022f; RobotGait.RUN -> h * 0.036f }
            val forwardLean = when (gait) { RobotGait.STAND -> 0f; RobotGait.WALK -> 4f; RobotGait.RUN -> 13f }
            val legSwing = sin(cycle) * strideAmp
            val armSwing = -sin(cycle) * (strideAmp * 0.95f)
            val bobY = when (gait) {
                RobotGait.STAND -> sin(cycle) * bobAmp
                RobotGait.WALK -> -abs(sin(cycle)) * bobAmp
                RobotGait.RUN -> -abs(sin(cycle)) * bobAmp - h * 0.015f
            }
            val voicePulse = when (mode) {
                Mode.LISTENING -> voiceLevel.coerceIn(0f, 1f) * 0.42f + 0.08f
                Mode.SPEAKING -> (abs(sin(cycle * 3.0)).toFloat() * 0.30f + voiceLevel.coerceIn(0f, 1f) * 0.25f)
                Mode.WORKING -> abs(sin(cycle * 2.0)).toFloat() * 0.18f
                Mode.READY -> 0f
            }
            val bodyDark = Color(0xFF0C1428); val bodyMid = Color(0xFF17233F)

            val shadowScale = 1f + (bobY / (h * 0.16f)).coerceIn(-0.25f, 0.15f)
            drawOval(Color.Black.copy(alpha = 0.45f), Offset(cx - w * 0.24f * shadowScale, h * 0.85f), Size(w * 0.48f * shadowScale, h * 0.07f))

            if (gait == RobotGait.RUN) {
                for (i in 0..2) {
                    val shift = ((cycle / (2f * PI.toFloat()) + i * 0.33f) % 1f) * w * 0.16f
                    val y = h * (0.34f + i * 0.16f)
                    drawLine(light.copy(alpha = 0.35f), Offset(w * 0.08f - shift, y), Offset(w * 0.22f - shift, y), w * 0.014f, StrokeCap.Round)
                }
            }

            withTransform({ translate(0f, bobY); rotate(forwardLean, Offset(cx, h * 0.52f)) }) {
                drawRobotLimb(Offset(cx + w * 0.06f, h * 0.62f), -legSwing, bodyDark, primary.copy(alpha = 0.65f), w * 0.015f, Offset(cx + w * 0.015f, h * 0.61f), Size(w * 0.09f, h * 0.20f), w * 0.045f, primary.copy(alpha = 0.85f), Offset(cx + w * 0.005f, h * 0.785f), Size(w * 0.125f, h * 0.05f))
                drawRobotLimb(Offset(cx + w * 0.15f, h * 0.43f), -armSwing, bodyDark, primary.copy(alpha = 0.7f), w * 0.014f, Offset(cx + w * 0.115f, h * 0.415f), Size(w * 0.075f, h * 0.18f), w * 0.04f, handColor = light.copy(alpha = 0.85f), handCenter = Offset(cx + w * 0.152f, h * 0.605f), handRadius = w * 0.032f)
                drawRobotLimb(Offset(cx - w * 0.06f, h * 0.62f), legSwing, bodyMid, primary, w * 0.016f, Offset(cx - w * 0.105f, h * 0.61f), Size(w * 0.09f, h * 0.20f), w * 0.045f, light, Offset(cx - w * 0.115f, h * 0.785f), Size(w * 0.128f, h * 0.052f))

                val torsoTop = h * 0.39f; val torsoH = h * 0.25f; val torsoCr = CornerRadius(w * 0.08f, w * 0.08f)
                drawRoundRect(Brush.verticalGradient(listOf(bodyMid, bodyDark)), Offset(cx - w * 0.155f, torsoTop), Size(w * 0.31f, torsoH), torsoCr)
                drawRoundRect(primary, Offset(cx - w * 0.155f, torsoTop), Size(w * 0.31f, torsoH), torsoCr, style = Stroke(w * 0.018f))

                val coreR = w * (0.058f + voicePulse * 0.03f)
                val coreCenter = Offset(cx, torsoTop + torsoH * 0.45f)
                drawCircle(Brush.radialGradient(listOf(light, primary, Color.Transparent), coreCenter, coreR * 1.9f), coreR * 1.9f, coreCenter)
                drawCircle(light, coreR * 0.72f, coreCenter)
                drawRoundRect(primary.copy(alpha = 0.6f), Offset(cx - w * 0.042f, h * 0.35f), Size(w * 0.084f, h * 0.05f), CornerRadius(w * 0.02f, w * 0.02f))

                val headTop = h * 0.145f; val headH = h * 0.225f; val headCr = CornerRadius(w * 0.10f, w * 0.10f)
                val headSwing = if (gait == RobotGait.STAND) sin(cycle * 0.5f) * 2.5f else -sin(cycle) * 3f
                withTransform({ rotate(headSwing, Offset(cx, h * 0.35f)) }) {
                    drawLine(primary, Offset(cx, headTop), Offset(cx, h * 0.085f), w * 0.018f, StrokeCap.Round)
                    drawCircle(light, w * (0.034f + voicePulse * 0.035f), Offset(cx, h * 0.078f))
                    if (mode == Mode.LISTENING) {
                        val waveR = w * (0.068f + voicePulse * 0.07f)
                        drawCircle(light.copy(alpha = 0.42f), waveR, Offset(cx, h * 0.078f), style = Stroke(w * 0.012f))
                        drawCircle(primary.copy(alpha = 0.24f), waveR * 1.4f, Offset(cx, h * 0.078f), style = Stroke(w * 0.01f))
                    }
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF1A2746), bodyDark)), Offset(cx - w * 0.205f, headTop), Size(w * 0.41f, headH), headCr)
                    drawRoundRect(primary, Offset(cx - w * 0.205f, headTop), Size(w * 0.41f, headH), headCr, style = Stroke(w * 0.02f))
                    drawRoundRect(Color(0xFF050914), Offset(cx - w * 0.16f, headTop + headH * 0.18f), Size(w * 0.32f, headH * 0.64f), CornerRadius(w * 0.06f, w * 0.06f))
                    drawOval(Color.White.copy(alpha = 0.22f), Offset(cx - w * 0.14f, headTop + headH * 0.07f), Size(w * 0.14f, headH * 0.12f))

                    val eyeY = headTop + headH * 0.45f; val lx = cx - w * 0.068f; val rx = cx + w * 0.068f; val er = w * 0.038f
                    val lookX = if (gait == RobotGait.STAND) sin(cycle * 0.8f) * w * 0.008f else w * 0.01f
                    if (mood == AvatarMood.HAPPY) {
                        listOf(lx, rx).forEach { ex ->
                            drawPath(Path().apply { moveTo(ex - er, eyeY + er * 0.35f); quadraticTo(ex, eyeY - er * 0.9f, ex + er, eyeY + er * 0.35f) }, light, style = Stroke(w * 0.018f, cap = StrokeCap.Round))
                        }
                    } else if (isBlinking) {
                        listOf(lx, rx).forEach { ex -> drawLine(light, Offset(ex - er, eyeY), Offset(ex + er, eyeY), w * 0.016f, StrokeCap.Round) }
                    } else {
                        listOf(lx, rx).forEach { ex ->
                            drawCircle(light, er, Offset(ex, eyeY))
                            drawCircle(Color(0xFF040812), er * 0.45f, Offset(ex + lookX, eyeY))
                            drawCircle(Color.White, er * 0.18f, Offset(ex + lookX - er * 0.16f, eyeY - er * 0.18f))
                        }
                    }
                    if (mood == AvatarMood.ANGRY) {
                        drawLine(light, Offset(lx - er, eyeY - er * 1.1f), Offset(lx + er, eyeY - er * 0.55f), w * 0.016f, StrokeCap.Round)
                        drawLine(light, Offset(rx + er, eyeY - er * 1.1f), Offset(rx - er, eyeY - er * 0.55f), w * 0.016f, StrokeCap.Round)
                    } else if (mood == AvatarMood.SHY || mood == AvatarMood.CARING) {
                        val blush = if (mood == AvatarMood.SHY) Color(0xAAFB7185) else Color(0x662DD4BF)
                        drawOval(blush, Offset(lx - er * 1.4f, eyeY + er * 0.65f), Size(er * 1.3f, er * 0.6f))
                        drawOval(blush, Offset(rx + er * 0.1f, eyeY + er * 0.65f), Size(er * 1.3f, er * 0.6f))
                    }
                    val mouthY = headTop + headH * 0.68f
                    when {
                        mode == Mode.SPEAKING -> {
                            val mh = h * (0.016f + abs(sin(cycle * 4.0)).toFloat() * 0.022f + voiceLevel.coerceIn(0f, 1f) * 0.015f)
                            drawOval(light, Offset(cx - w * 0.044f, mouthY - mh * 0.5f), Size(w * 0.088f, mh))
                        }
                        mood == AvatarMood.SAD -> drawPath(Path().apply { moveTo(cx - w * 0.042f, mouthY + h * 0.01f); quadraticTo(cx, mouthY - h * 0.016f, cx + w * 0.042f, mouthY + h * 0.01f) }, light, style = Stroke(w * 0.014f, cap = StrokeCap.Round))
                        mood == AvatarMood.HAPPY || mood == AvatarMood.PLAYFUL || mood == AvatarMood.CARING -> drawPath(Path().apply { moveTo(cx - w * 0.046f, mouthY - h * 0.008f); quadraticTo(cx, mouthY + h * 0.022f, cx + w * 0.046f, mouthY - h * 0.008f) }, light, style = Stroke(w * 0.014f, cap = StrokeCap.Round))
                        else -> drawLine(light, Offset(cx - w * 0.036f, mouthY), Offset(cx + w * 0.036f, mouthY), w * 0.014f, StrokeCap.Round)
                    }
                }

                drawRobotLimb(Offset(cx - w * 0.15f, h * 0.43f), armSwing, bodyMid, primary, w * 0.015f, Offset(cx - w * 0.19f, h * 0.415f), Size(w * 0.075f, h * 0.18f), w * 0.04f, handColor = light, handCenter = Offset(cx - w * 0.152f, h * 0.605f), handRadius = w * 0.034f)
            }
        }
    }

    @Composable
    private fun InfoCard(icon: ImageVector, title: String, value: String, fontBoost: Float = 0f) {
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = CardColor, contentColor = Color.White), border = CardBorder) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = Neon)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(title, fontSize = (12f + fontBoost * 0.5f).sp, color = Color.Gray)
                    Text(value.ifEmpty { "..." }, fontSize = (16f + fontBoost).sp)
                }
            }
        }
    }

    @Composable
    private fun Conversation(fontBoost: Float) {
        InfoCard(Icons.Rounded.Hearing, "ما سمعه التطبيق", Assistant.heard, fontBoost)
        InfoCard(Icons.AutoMirrored.Rounded.Chat, "رد أمري", Assistant.reply, fontBoost)
        InfoCard(Icons.Rounded.SmartToy, "المجسم العائم", if (OverlayService.on) modeText(Assistant.mode) else "مخفي", fontBoost)
    }

    @Composable
    private fun ThreeGuardsReportCard(report: ThreeGuardsReport, fontBoost: Float) {
        val statusColor = if (report.approved) Color(0xFF34D399) else if (report.guard2?.outcome == GuardOutcome.BLOCK) Color(0xFFEF4444) else Color(0xFFF59E0B)
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0A1224)),
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Security, null, tint = statusColor, modifier = Modifier.size(16.dp))
                    Text(
                        "تقرير الحراس الثلاثة: ${if (report.approved) "موافقة كاملة" else "تم الإيقاف"}",
                        fontSize = (12f + fontBoost * 0.5f).sp, fontWeight = FontWeight.SemiBold, color = statusColor
                    )
                }
                if (report.briefLine.isNotEmpty()) {
                    Text(report.briefLine, fontSize = (11f + fontBoost * 0.5f).sp, fontWeight = FontWeight.Medium, color = Color(0xFFE2E8F0))
                }
                Text(
                    "الأمر: «${report.command}»" + if (report.normalizedSummary.isNotEmpty()) "  •  ${report.normalizedSummary}" else "",
                    fontSize = (10.5f + fontBoost * 0.4f).sp,
                    color = Color(0xFF94A3B8)
                )
                listOf(report.guard1, report.guard2, report.guard3).filterNotNull().forEach { g ->
                    Text("• ${g.guardTitle}: ${g.outcome.label} — ${g.detail}", fontSize = (10f + fontBoost * 0.4f).sp, color = guardOutcomeColor(g.outcome))
                }
            }
        }
    }

    @Composable
    private fun QuickChips(onActivateRoutine: (RoutineMode) -> Unit, onGuardedCommand: (String) -> Unit) {
        val commands = remember {
            listOf(
                "فكرني بالدواء" to Icons.Rounded.Medication,
                "مؤقت فرن 20 دقيقة" to Icons.Rounded.Timer,
                "اقرأ القائمة" to Icons.Rounded.Checklist,
                "قصة" to Icons.Rounded.AutoStories,
                "فزورة" to Icons.Rounded.Psychology,
                "كلمة إنجليزي" to Icons.Rounded.Translate,
                "أذكار الصباح" to Icons.Rounded.WbSunny,
                "أذكار المساء" to Icons.Rounded.NightsStay,
                "افتح واتس" to Icons.AutoMirrored.Rounded.Chat,
                "ولع الكشاف" to Icons.Rounded.FlashlightOn,
                "طفي الضو" to Icons.Rounded.FlashlightOff,
                "قديش الساعة" to Icons.Rounded.Schedule,
                "طفي الصوت" to Icons.AutoMirrored.Rounded.VolumeOff,
                "كم شحن البطارية" to Icons.Rounded.BatteryFull
            )
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                Triple(RoutineMode.SLEEP, Icons.Rounded.NightlightRound, Color(0xFFA5B4FC)),
                Triple(RoutineMode.STUDY, Icons.Rounded.Timer, Color(0xFF6EE7B7)),
                Triple(RoutineMode.KID, Icons.Rounded.ChildCare, Color(0xFF2DD4BF)),
                Triple(RoutineMode.ELDER, Icons.Rounded.AccessibilityNew, Color(0xFFFDE047)),
                Triple(RoutineMode.SAVER, Icons.Rounded.Eco, Color(0xFFFCD34D))
            ).forEach { (r, icon, tint) ->
                AssistChip(onClick = { onActivateRoutine(r) }, label = { Text(if (r == RoutineMode.STUDY) "وضع الدراسة" else r.label, color = Color.White) }, leadingIcon = { Icon(icon, null, Modifier.size(18.dp), tint) })
            }
            commands.forEach { (cmd, icon) ->
                AssistChip(onClick = { onGuardedCommand(cmd) }, label = { Text(cmd, color = Color.White) }, leadingIcon = { Icon(icon, null, Modifier.size(18.dp), Neon) })
            }
        }
    }

    @Composable
    private fun SwitchRow(icon: ImageVector, label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Neon, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(label, Modifier.weight(1f), fontSize = 14.sp)
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }

    @Composable
    private fun Controls() {
        var speed by remember { mutableStateOf(Assistant.prefs(this).getString("speed", "show") ?: "show") }
        val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { toggleAvatar(true) }
        SwitchRow(Icons.Rounded.Hearing, "الاستماع التلقائي", Assistant.autoListen) { Assistant.setAuto(it) }
        SwitchRow(Icons.Rounded.SmartToy, "المجسم العائم", OverlayService.on) { want ->
            val need = mutableListOf(Manifest.permission.RECORD_AUDIO).apply { if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS) }
            if (want && need.any { !granted(it) }) perms.launch(need.toTypedArray()) else toggleAvatar(want)
        }
        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Speed, null, tint = Neon); Spacer(Modifier.width(8.dp)); Text("سرعة الروبوت") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("fast" to "سريعة", "medium" to "متوسطة", "show" to "استعراضية").forEach { (key, label) ->
                FilterChip(
                    selected = speed == key,
                    onClick = {
                        speed = key
                        val ms = when (key) { "fast" -> 260; "medium" -> 480; else -> 760 }
                        Assistant.prefs(this@MainActivity).edit().putString("speed", key).putInt("move_duration_ms", ms).apply()
                        OverlayService.instance?.applyPreferences()
                    },
                    label = { Text(label) }
                )
            }
        }
    }

    @Composable
    private fun WideButton(icon: ImageVector, label: String, onClick: () -> Unit) {
        FilledTonalButton(onClick, Modifier.fillMaxWidth()) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(label) }
    }

    @Composable
    private fun QuickRoutinesDialog(
        batteryPct: Int,
        isLateNight: Boolean,
        activeRoutine: RoutineMode?,
        kidMode: Boolean,
        elderMode: Boolean,
        pomodoroText: String?,
        notes: List<LocalQuickNote>,
        timers: List<FamilyTimer>,
        listItems: List<FamilyListItem>,
        onActivateRoutine: (RoutineMode?) -> Unit,
        onAddQuickTimer: (String, String, Long, Boolean) -> Unit,
        onDeleteTimer: (String) -> Unit,
        onAddListItem: (String) -> Unit,
        onToggleListItem: (String) -> Unit,
        onDeleteListItem: (String) -> Unit,
        onReadList: () -> Unit,
        onClearList: () -> Unit,
        onRunFamilyPrompt: (String) -> Unit,
        onAddNote: (String) -> Unit,
        onDeleteNote: (String) -> Unit,
        onClearNotes: () -> Unit,
        onClose: () -> Unit
    ) {
        var noteDraft by remember { mutableStateOf("") }
        var listDraft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onClose,
            confirmButton = { TextButton(onClose) { Text("إغلاق") } },
            icon = { Icon(Icons.Rounded.Tune, null) },
            title = { Text("الأوضاع الذكية والمركز العائلي أوفلاين") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("كل الميزات العائلية مخزّنة محلياً بـ SharedPreferences وتعمل بدون إنترنت.", fontSize = 11.sp, color = Color(0xFF94A3B8))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("الأوضاع الذكية (اختصارات كلمة واحدة)", fontWeight = FontWeight.SemiBold, color = Neon, fontSize = 13.sp)
                        if (activeRoutine != null) TextButton({ onActivateRoutine(null) }) { Text("إلغاء", fontSize = 12.sp, color = Color(0xFF7DD3FC)) }
                    }
                    RoutineMode.entries.forEach { r ->
                        val active = when (r) {
                            RoutineMode.KID -> kidMode
                            RoutineMode.ELDER -> elderMode
                            else -> activeRoutine == r
                        }
                        val icon = when (r) {
                            RoutineMode.SLEEP -> Icons.Rounded.NightlightRound
                            RoutineMode.STUDY -> Icons.Rounded.Timer
                            RoutineMode.KID -> Icons.Rounded.ChildCare
                            RoutineMode.ELDER -> Icons.Rounded.AccessibilityNew
                            RoutineMode.SAVER -> Icons.Rounded.Eco
                        }
                        val tint = when (r) {
                            RoutineMode.SLEEP -> Color(0xFFA5B4FC)
                            RoutineMode.STUDY -> Color(0xFF6EE7B7)
                            RoutineMode.KID -> Color(0xFF2DD4BF)
                            RoutineMode.ELDER -> Color(0xFFFDE047)
                            RoutineMode.SAVER -> Color(0xFFFCD34D)
                        }
                        Card(
                            Modifier.fillMaxWidth().clickable {
                                if (r == RoutineMode.KID || r == RoutineMode.ELDER) onActivateRoutine(r)
                                else onActivateRoutine(if (active) null else r)
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = if (active) tint.copy(alpha = 0.18f) else Color(0x0DFFFFFF)),
                            border = BorderStroke(1.dp, if (active) tint.copy(alpha = 0.7f) else Color(0x22FFFFFF))
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(if (active) "${r.label} (مفعّل)" else r.label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White)
                                    Text(if (r == RoutineMode.STUDY && pomodoroText != null) "مؤقت التركيز فعّال · المتبقّي $pomodoroText" else r.desc, fontSize = 11.sp, color = Color(0xFFCBD5E1))
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0x22FFFFFF))
                    Text("تذكير الدواء والمؤقتات المتعددة (${timers.size})", fontWeight = FontWeight.SemiBold, color = Neon, fontSize = 13.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AssistChip(onClick = { onAddQuickTimer("موعد الدواء", "med", 480L, true) }, label = { Text("+ دواء (8س)", fontSize = 11.sp) })
                        AssistChip(onClick = { onAddQuickTimer("الفرن", "oven", 20L, false) }, label = { Text("+ فرن 20د", fontSize = 11.sp) })
                        AssistChip(onClick = { onAddQuickTimer("جلسة الدراسة", "study", 25L, false) }, label = { Text("+ دراسة 25د", fontSize = 11.sp) })
                    }
                    timers.forEach { t ->
                        val remMin = ((t.targetAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L)
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x14F59E0B)).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${t.label} · بعد $remMin دقيقة${if (t.repeatDaily) " (يومي)" else ""}", Modifier.weight(1f), fontSize = 12.sp, color = Color(0xFFFDE68A))
                            IconButton({ onDeleteTimer(t.id) }, Modifier.size(28.dp)) { Icon(Icons.Rounded.Close, "حذف", tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp)) }
                        }
                    }

                    HorizontalDivider(color = Color(0x22FFFFFF))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("قائمة المشتريات والمهام (${listItems.size})", fontWeight = FontWeight.SemiBold, color = Neon, fontSize = 13.sp)
                        Row {
                            if (listItems.isNotEmpty()) TextButton(onReadList) { Text("اقرأها", fontSize = 11.sp, color = Color(0xFF7DD3FC)) }
                            if (listItems.isNotEmpty()) TextButton(onClearList) { Text("مسح", fontSize = 11.sp, color = Color(0xFFFCA5A5)) }
                        }
                    }
                    OutlinedTextField(listDraft, { listDraft = it }, label = { Text("أضف عنصراً للقائمة...", fontSize = 12.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    FilledTonalButton({ if (listDraft.isNotBlank()) { onAddListItem(listDraft); listDraft = "" } }, Modifier.fillMaxWidth(), enabled = listDraft.isNotBlank()) {
                        Icon(Icons.Rounded.AddShoppingCart, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("أضف للقائمة أوفلاين", fontSize = 12.sp)
                    }
                    listItems.forEach { item ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x14FFFFFF)).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(item.done, { onToggleListItem(item.id) })
                            Text(item.text, Modifier.weight(1f), fontSize = 12.sp, color = if (item.done) Color(0xFF94A3B8) else Color(0xFFE2E8F0))
                            IconButton({ onDeleteListItem(item.id) }, Modifier.size(28.dp)) { Icon(Icons.Rounded.Close, "حذف", tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp)) }
                        }
                    }

                    HorizontalDivider(color = Color(0x22FFFFFF))
                    Text("ترفيه وتعليم للصغار وأذكار اليوم (أوفلاين)", fontWeight = FontWeight.SemiBold, color = Neon, fontSize = 13.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AssistChip(onClick = { onRunFamilyPrompt("قصة") }, label = { Text("قصة قصيرة", fontSize = 11.sp) })
                        AssistChip(onClick = { onRunFamilyPrompt("فزورة") }, label = { Text("فزورة", fontSize = 11.sp) })
                        AssistChip(onClick = { onRunFamilyPrompt("كلمة إنجليزي") }, label = { Text("كلمة إنجليزي", fontSize = 11.sp) })
                        AssistChip(onClick = { onRunFamilyPrompt("أذكار الصباح") }, label = { Text("أذكار الصباح", fontSize = 11.sp) })
                        AssistChip(onClick = { onRunFamilyPrompt("أذكار المساء") }, label = { Text("أذكار المساء", fontSize = 11.sp) })
                    }

                    HorizontalDivider(color = Color(0x22FFFFFF))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("الملاحظات السريعة (${notes.size})", fontWeight = FontWeight.SemiBold, color = Neon, fontSize = 13.sp)
                        if (notes.isNotEmpty()) TextButton(onClearNotes) { Text("مسح الكل", fontSize = 11.sp, color = Color(0xFFFCA5A5)) }
                    }
                    OutlinedTextField(noteDraft, { noteDraft = it }, label = { Text("اكتب ملاحظة سريعة...", fontSize = 12.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    FilledTonalButton({ if (noteDraft.isNotBlank()) { onAddNote(noteDraft); noteDraft = "" } }, Modifier.fillMaxWidth(), enabled = noteDraft.isNotBlank()) {
                        Icon(Icons.Rounded.NoteAdd, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("حفظ الملاحظة أوفلاين", fontSize = 12.sp)
                    }
                    if (notes.isEmpty()) {
                        Text("لا توجد ملاحظات محفوظة بعد.", fontSize = 11.sp, color = Color(0xFF94A3B8), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    } else notes.forEach { n ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x14FFFFFF)).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(n.text, Modifier.weight(1f), fontSize = 12.sp, color = Color(0xFFE2E8F0))
                            IconButton({ onDeleteNote(n.id) }, Modifier.size(28.dp)) { Icon(Icons.Rounded.Close, "حذف", tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp)) }
                        }
                    }
                    HorizontalDivider(color = Color(0x22FFFFFF))
                    Text("البطارية الآن: $batteryPct% • ${if (isLateNight) "وضع السهر الليلي الهادئ فعّال تلقائياً." else "الإضاءة النهارية العادية مفعّلة."}", fontSize = 11.sp, color = if (batteryPct < 15) Color(0xFFFDA4AF) else Color(0xFF94A3B8))
                }
            }
        )
    }

    @Composable
    private fun Crystal3DPreview(style: String, customBmp: Bitmap?, orbSize: Dp = 112.dp, interactive: Boolean = true) {
        val tr = rememberInfiniteTransition(label = "crystal3d")
        val ringAngle by tr.animateFloat(0f, 360f, infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart), label = "ring")
        val drift by tr.animateFloat(-1f, 1f, infiniteRepeatable(tween(3400), RepeatMode.Reverse), label = "drift")
        val pulse by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "pulse")
        var dragTiltX by remember { mutableFloatStateOf(0f) }
        var dragTiltY by remember { mutableFloatStateOf(0f) }
        var isDragging by remember { mutableStateOf(false) }

        val mood = OverlayService.instance?.currentMood ?: AvatarMood.NORMAL
        val isAlert = mood == AvatarMood.ANGRY
        val mode = Assistant.mode
        val lvl = Assistant.level.coerceIn(0f, 1f)
        val primaryGlow = if (isAlert) Color(0xFFEF4444) else modeColor(mode)
        val secondaryGlow = if (isAlert) Color(0xFFFCA5A5) else moodLightColor(AvatarMood.NORMAL, mode)
        val voiceBoost = when (mode) {
            Mode.LISTENING -> lvl * 0.24f + pulse * 0.06f
            Mode.SPEAKING -> lvl * 0.16f + pulse * 0.10f
            Mode.WORKING -> pulse * 0.12f
            Mode.READY -> pulse * 0.04f
        }
        val tiltX = if (isDragging) dragTiltX else drift * 0.35f
        val tiltY = if (isDragging) dragTiltY else -drift * 0.25f

        Box(
            Modifier.size(orbSize + 20.dp)
                .then(if (interactive) Modifier.pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { isDragging = true },
                        onDragEnd = { isDragging = false; dragTiltX = 0f; dragTiltY = 0f },
                        onDragCancel = { isDragging = false; dragTiltX = 0f; dragTiltY = 0f },
                        onDrag = { change, d ->
                            change.consume()
                            dragTiltY = (dragTiltY + d.x / 65f).coerceIn(-1f, 1f)
                            dragTiltX = (dragTiltX - d.y / 65f).coerceIn(-1f, 1f)
                        }
                    )
                } else Modifier)
                .graphicsLayer {
                    rotationX = tiltX * 16f; rotationY = tiltY * 16f; cameraDistance = 12f * density
                    scaleX = 1f + voiceBoost * 0.38f; scaleY = 1f + voiceBoost * 0.38f
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Brush.radialGradient(listOf(primaryGlow.copy(alpha = if (isAlert) 0.48f else 0.32f + voiceBoost * 0.6f), Color.Transparent)), size.minDimension * 0.52f)
                rotate(if (mode == Mode.WORKING) ringAngle * 2f else ringAngle) {
                    drawCircle(Brush.sweepGradient(listOf(primaryGlow, secondaryGlow, Color.White.copy(alpha = 0.9f), primaryGlow)), size.minDimension * 0.45f, style = Stroke(size.minDimension * (0.048f + voiceBoost * 0.1f)))
                }
            }
            Box(
                Modifier.size(orbSize - 2.dp).clip(CircleShape).background(Color(0xFF070C18))
                    .border(1.dp, if (isAlert) Color(0xAAFCA5A5) else primaryGlow.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (style == "custom" && customBmp != null && !customBmp.isRecycled) {
                    Image(customBmp.asImageBitmap(), "صورة المجسم المخصصة", Modifier.fillMaxSize().graphicsLayer { scaleX = 1.18f; scaleY = 1.18f; translationX = -tiltY * 14f; translationY = tiltX * 14f }, contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.fillMaxSize().graphicsLayer { translationX = -tiltY * 10f; translationY = tiltX * 10f }, contentAlignment = Alignment.Center) {
                        AvatarMiniPreview(style, true, customBmp, size = orbSize * 0.66f, mode = mode, mood = mood, voiceLevel = lvl)
                    }
                }
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    drawCircle(Brush.radialGradient(0.0f to Color.Transparent, 0.55f to Color.Transparent, 0.84f to Color(0x88020617), 1.0f to Color(0xDC020617), center = Offset(w * 0.5f, h * 0.44f), radius = w * 0.54f))
                    val hx = w * (0.31f + tiltY * 0.08f); val hy = h * (0.26f - tiltX * 0.08f)
                    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.58f), Color.White.copy(alpha = 0.16f), Color.Transparent), Offset(hx, hy), w * 0.30f))
                    drawOval(Color.White.copy(alpha = 0.78f), Offset(hx - w * 0.11f, hy - h * 0.09f), Size(w * 0.22f, h * 0.11f))
                    drawCircle(Color.White.copy(alpha = 0.92f), w * 0.032f, Offset(hx + w * 0.03f, hy - h * 0.035f))
                }
            }
        }
    }

    @Composable
    private fun AvatarMiniPreview(
        style: String, active: Boolean, customBmp: Bitmap? = null,
        size: Dp = 38.dp, mode: Mode = Assistant.mode,
        mood: AvatarMood = OverlayService.instance?.currentMood ?: AvatarMood.NORMAL,
        voiceLevel: Float = Assistant.level
    ) {
        val tr = rememberInfiniteTransition(label = "miniBreath")
        val breath by tr.animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(1500), RepeatMode.Reverse), label = "b")
        val spin by tr.animateFloat(0f, 360f, infiniteRepeatable(tween(if (mode == Mode.WORKING) 2200 else 5600, easing = LinearEasing), RepeatMode.Restart), label = "s")
        val lvl = voiceLevel.coerceIn(0f, 1f)
        val stroke = if (active) moodLightColor(mood, mode) else Color(0xFF94A3B8)
        val fill = if (active) moodPrimaryColor(mood, mode) else Color(0xFF64748B)
        if (style == "custom") {
            Box(Modifier.size(size + 2.dp).clip(CircleShape).background(Color(0xFF0B1224)).border(1.5.dp, stroke, CircleShape), contentAlignment = Alignment.Center) {
                if (customBmp != null && !customBmp.isRecycled) Image(customBmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Icon(Icons.Rounded.Image, null, tint = stroke, modifier = Modifier.size(size * 0.52f))
            }
            return
        }
        Canvas(Modifier.size(size)) {
            scale(breath + if (active && mode == Mode.LISTENING) lvl * 0.14f else 0f) {
                val w = this.size.width; val h = this.size.height; val cx = w / 2f; val cy = h / 2f
                when (style) {
                    "robot" -> {
                        val cr = CornerRadius(w * 0.2f, w * 0.2f)
                        drawRoundRect(Color(0xFF0B1224), Offset(w * 0.16f, h * 0.24f), Size(w * 0.68f, h * 0.54f), cr)
                        drawRoundRect(stroke, Offset(w * 0.16f, h * 0.24f), Size(w * 0.68f, h * 0.54f), cr, style = Stroke(w * 0.05f))
                        drawCircle(stroke, w * 0.085f, Offset(w * 0.38f, h * 0.49f)); drawCircle(stroke, w * 0.085f, Offset(w * 0.62f, h * 0.49f))
                        drawCircle(Color(0xFF060A15), w * 0.04f, Offset(w * 0.39f, h * 0.49f)); drawCircle(Color(0xFF060A15), w * 0.04f, Offset(w * 0.63f, h * 0.49f))
                    }
                    "wave" -> {
                        val amp = (0.04f + lvl * 0.10f) * w
                        val rad = Math.toRadians(spin.toDouble()).toFloat()
                        listOf(0.40f to 0.42f, 0.27f to 0.72f).forEachIndexed { idx, (ratio, alpha) ->
                            val path = Path()
                            val steps = 32
                            for (i in 0..steps) {
                                val th = (i.toFloat() / steps) * (2f * PI.toFloat())
                                val rr = w * ratio + sin(th * 5f + rad * if (idx == 0) 1f else -1.4f) * amp * (if (mode == Mode.READY) 0.45f else 1f)
                                val px = cx + cos(th) * rr; val py = cy + sin(th) * rr
                                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            path.close()
                            drawPath(path, stroke.copy(alpha = alpha), style = Stroke(w * 0.042f))
                        }
                        drawCircle(fill, w * (0.11f + lvl * 0.06f), Offset(cx, cy))
                    }
                    "core" -> {
                        rotate(spin) {
                            val path = Path()
                            for (i in 0..7) {
                                val ang = i * (PI / 4.0) - PI / 2.0
                                val rad = if (i % 2 == 0) w * (0.40f + lvl * 0.05f) else w * 0.14f
                                val px = cx + (cos(ang) * rad).toFloat(); val py = cy + (sin(ang) * rad).toFloat()
                                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            path.close()
                            drawPath(path, Color(0xFF0B1224))
                            drawPath(path, stroke, style = Stroke(w * 0.05f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        drawCircle(fill, w * (0.085f + lvl * 0.05f), Offset(cx, cy))
                    }
                    else -> {
                        drawCircle(Brush.radialGradient(listOf(stroke, fill, Color(0xFF0F172A)), Offset(w * 0.38f, h * 0.35f), w * 0.55f), w * (0.35f + lvl * 0.06f), Offset(cx, cy))
                        val orbitAng = Math.toRadians(spin.toDouble())
                        drawCircle(stroke, w * 0.065f, Offset(cx + (cos(orbitAng) * w * 0.43f).toFloat(), cy + (sin(orbitAng) * w * 0.43f).toFloat()))
                    }
                }
            }
        }
    }

    @Composable
    private fun SettingsDialog(lastGuardReport: ThreeGuardsReport?, onAvatarChanged: () -> Unit, close: () -> Unit) {
        val prefs = remember { Assistant.prefs(this@MainActivity) }
        var lang by remember { mutableStateOf(prefs.getString("lang", "auto") ?: "auto") }
        var dialect by remember { mutableStateOf(prefs.getString("dialect", "ar-PS") ?: "ar-PS") }
        var voiceEnabled by remember { mutableStateOf(prefs.getBoolean("voice_enabled", true)) }
        var voiceRate by remember { mutableFloatStateOf(prefs.getFloat("voice_rate", 1.0f)) }
        var avatarEnabled by remember { mutableStateOf(OverlayService.on) }
        var avatarStyle by remember { mutableStateOf(prefs.getString("avatar_style", "robot") ?: "robot") }
        var avatarSize by remember { mutableStateOf(prefs.getString("avatar_size", "medium") ?: "medium") }
        var avatarSide by remember { mutableStateOf(prefs.getString("avatar_side", "right") ?: "right") }
        var avatarAutoShow by remember { mutableStateOf(prefs.getBoolean("avatar_auto_show", true)) }
        var companionCaring by remember { mutableStateOf(prefs.getBoolean("companion_caring", true)) }
        var moveDurationMs by remember { mutableIntStateOf(prefs.getInt("move_duration_ms", 480)) }
        var customBmp by remember { mutableStateOf(loadCustomAvatarBitmap()) }
        val appIconBmp = remember { loadAppIconBitmap() }
        var customCommands by remember { mutableStateOf(CustomCommandsStore.getAll(this@MainActivity)) }
        var newTrigger by remember { mutableStateOf("") }
        var newAction by remember { mutableStateOf("") }

        val pickAvatar = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) saveCustomAvatarUri(uri)?.let { customBmp = it; avatarStyle = "custom"; onAvatarChanged() }
        }
        val contacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
        val overlayPerms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            toggleAvatar(true); avatarEnabled = OverlayService.on
        }
        val dialects = remember { listOf("ar-PS" to "فلسطيني / شامي", "ar-EG" to "مصري", "ar-SA" to "خليجي", "ar-LB" to "لبناني") }

        AlertDialog(
            onDismissRequest = close,
            confirmButton = { TextButton(close) { Text("تم") } },
            icon = { Icon(Icons.Rounded.Settings, null) },
            title = { Text("الإعدادات") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("أيقونة التطبيق وصورة المجسم", fontWeight = FontWeight.SemiBold, color = Neon, fontSize = 14.sp)
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color(0x1438BDF8)), border = BorderStroke(1.dp, Color(0x337DD3FC))) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.size(54.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF0B1224)).border(1.dp, Color(0x447DD3FC), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                                    val thumb = customBmp?.takeIf { !it.isRecycled } ?: appIconBmp
                                    if (thumb != null && !thumb.isRecycled) Image(thumb.asImageBitmap(), "أيقونة أمري", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    else Icon(Icons.Rounded.AutoAwesome, null, tint = Color(0xFF7DD3FC))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(if (customBmp != null) "صورة مخصصة مفعّلة" else "أيقونة أمري الافتراضية", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color.White)
                                    Text("تُحفظ الصورة محلياً أوفلاين وتظهر داخل كرة كريستال ثلاثية الأبعاد.", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton({ pickAvatar.launch("image/*") }, Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("تغيير الصورة", fontSize = 12.sp, maxLines = 1)
                                }
                                TextButton({ clearCustomAvatar(); customBmp = null; if (avatarStyle == "custom") avatarStyle = "robot"; onAvatarChanged() }, enabled = customBmp != null) {
                                    Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("إعادة الضبط", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF060B17)), border = BorderStroke(1.dp, Color(0x2E7C8CFF))) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("معاينة حية ثلاثية الأبعاد (المس وحرّك المجسم)", fontSize = 11.sp, color = Color(0xFF94A3B8))
                            Crystal3DPreview(avatarStyle, customBmp, when (avatarSize) { "small" -> 86.dp; "large" -> 124.dp; else -> 104.dp }, true)
                            Text("الحجم: ${when (avatarSize) { "small" -> "صغير"; "large" -> "كبير"; else -> "متوسط" }} • ${if (avatarSide == "left") "يسار" else "يمين"} • ${moveDurationMs}ms", fontSize = 11.sp, color = Color(0xFF7DD3FC))
                        }
                    }

                    HorizontalDivider(color = Color(0x22FFFFFF))
                    Text("المجسم العائم (Floating Avatar)", fontWeight = FontWeight.SemiBold, color = Neon, fontSize = 14.sp)
                    SwitchRow(Icons.Rounded.SmartToy, "تفعيل المجسم العائم", avatarEnabled) { want ->
                        val need = mutableListOf(Manifest.permission.RECORD_AUDIO).apply { if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS) }
                        if (want && need.any { !granted(it) }) overlayPerms.launch(need.toTypedArray())
                        else { toggleAvatar(want); avatarEnabled = want && Settings.canDrawOverlays(this@MainActivity) }
                    }

                    Text("شكل المجسم", fontSize = 12.sp, color = Color(0xFFCBD5E1))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AvatarStyleOptions.chunked(2).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { (key, label) ->
                                    val sel = avatarStyle == key
                                    Card(
                                        Modifier.weight(1f).clickable {
                                            if (key == "custom" && customBmp == null) pickAvatar.launch("image/*")
                                            else { avatarStyle = key; prefs.edit().putString("avatar_style", key).apply(); OverlayService.instance?.applyPreferences(); onAvatarChanged() }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = if (sel) Color(0x2838BDF8) else Color(0x0DFFFFFF)),
                                        border = BorderStroke(1.dp, if (sel) Color(0xFF38BDF8) else Color(0x22FFFFFF))
                                    ) {
                                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            AvatarMiniPreview(key, sel, customBmp); Spacer(Modifier.height(4.dp)); Text(label, fontSize = 11.sp, textAlign = TextAlign.Center)
                                        }
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    Text("يبدّل أَمْرِي ألوانه حسب الحالة (أزرق/أخضر/برتقالي/بنفسجي) ويتفاعل مع صوتك ومزاجه.", fontSize = 11.sp, color = Color(0xFF94A3B8))

                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Timer, null, tint = Neon, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text("زمن انتقال المجسم", Modifier.weight(1f), fontSize = 13.sp); Text("${moveDurationMs}ms", color = Color(0xFF7DD3FC), fontSize = 12.sp)
                    }
                    Slider(moveDurationMs.toFloat(), { moveDurationMs = ((it / 50f).roundToInt() * 50).coerceIn(150, 1200) }, valueRange = 150f..1200f, onValueChangeFinished = { prefs.edit().putInt("move_duration_ms", moveDurationMs).apply(); OverlayService.instance?.applyPreferences() })
                    SwitchRow(Icons.Rounded.Favorite, "رسائل الرفيق التلقائية", companionCaring) { companionCaring = it; prefs.edit().putBoolean("companion_caring", it).apply(); OverlayService.instance?.applyPreferences() }

                    Text("حجم المجسم العائم", fontSize = 12.sp, color = Color(0xFFCBD5E1))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("small" to "صغير", "medium" to "متوسط", "large" to "كبير").forEach { (k, lbl) ->
                            FilterChip(avatarSize == k, { avatarSize = k; prefs.edit().putString("avatar_size", k).apply(); OverlayService.instance?.applyPreferences() }, { Text(lbl, fontSize = 12.sp) })
                        }
                    }
                    Text("مكان التوقف الافتراضي", fontSize = 12.sp, color = Color(0xFFCBD5E1))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("right" to "يمين الشاشة", "left" to "يسار الشاشة").forEach { (k, lbl) ->
                            FilterChip(avatarSide == k, { avatarSide = k; prefs.edit().putString("avatar_side", k).apply(); OverlayService.instance?.applyPreferences() }, { Text(lbl, fontSize = 12.sp) })
                        }
                    }
                    SwitchRow(Icons.Rounded.SmartToy, "إظهار تلقائي فوق التطبيقات", avatarAutoShow) { avatarAutoShow = it; prefs.edit().putBoolean("avatar_auto_show", it).apply(); OverlayService.instance?.applyPreferences() }

                    HorizontalDivider(color = Color(0x22FFFFFF))
                    Text("أوامري المخصّصة (تعمل أوفلاين)", fontWeight = FontWeight.SemiBold, color = Neon, fontSize = 14.sp)
                    Text("علّم أمري عبارتك الخاصة بصوتك أو اكتبها هنا، مثلاً: «وقت القهوة» ← «شغل يوتيوب».", fontSize = 11.sp, color = Color(0xFF94A3B8))
                    OutlinedTextField(newTrigger, { newTrigger = it }, label = { Text("لما أقول...", fontSize = 12.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(newAction, { newAction = it }, label = { Text("نفّذ الأمر...", fontSize = 12.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    FilledTonalButton({
                        if (CustomCommandsStore.save(this@MainActivity, newTrigger, newAction)) {
                            customCommands = CustomCommandsStore.getAll(this@MainActivity); newTrigger = ""; newAction = ""
                            Toast.makeText(this@MainActivity, "تم حفظ الأمر محلياً!", Toast.LENGTH_SHORT).show()
                        } else Toast.makeText(this@MainActivity, "اكتب عبارة وأمراً آمناً أولاً", Toast.LENGTH_SHORT).show()
                    }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("حفظ الأمر أوفلاين", fontSize = 12.sp) }
                    customCommands.forEach { cmd ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x14FFFFFF)).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${cmd.trigger} ← ${cmd.action}", Modifier.weight(1f), fontSize = 12.sp, color = Color(0xFFE2E8F0))
                            IconButton({ CustomCommandsStore.remove(this@MainActivity, cmd.trigger); customCommands = CustomCommandsStore.getAll(this@MainActivity) }, Modifier.size(28.dp)) { Icon(Icons.Rounded.Close, "حذف", tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp)) }
                        }
                    }

                    HorizontalDivider(color = Color(0x22FFFFFF))
                    val a11yOk = ThreeGuards.isAccessibilityEnabled(this@MainActivity)
                    val contactsOk = granted(Manifest.permission.READ_CONTACTS)
                    val voskOk = ThreeGuards.hasVoskModel(this@MainActivity)
                    Text(
                        "الحالة: الوصول ${if (a11yOk) "مفعّل" else "غير مفعّل"} • جهات الاتصال ${if (contactsOk) "مسموح" else "مطلوب"} • Vosk أوفلاين ${if (voskOk) "جاهز" else "غير مثبّت"}",
                        fontSize = 11.sp, color = Color(0xFF94A3B8)
                    )
                    WideButton(Icons.Rounded.Accessibility, if (a11yOk) "إمكانية الوصول مفعّلة (Accessibility)" else "تفعيل إمكانية الوصول (Accessibility)") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    WideButton(Icons.Rounded.Contacts, if (contactsOk) "جهات الاتصال مفعّلة (Contacts)" else "السماح بجهات الاتصال (Contacts)") { contacts.launch(Manifest.permission.READ_CONTACTS) }
                    WideButton(Icons.Rounded.Download, if (voskOk) "فحص / تحديث حزمة اللغة العربية أوفلاين" else "فحص / تحميل حزمة اللغة العربية أوفلاين") { openOfflineVoiceDownload() }

                    HorizontalDivider(color = Color(0x22FFFFFF))
                    Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Translate, null, tint = Neon, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("اللغة", fontSize = 14.sp) }
                    listOf("auto" to "عربي + English", "en" to "English فقط", "other" to "إملاء بلغة الهاتف").forEach { (key, label) ->
                        val pick = { lang = key; prefs.edit().putString("lang", key).apply() }
                        Row(Modifier.fillMaxWidth().selectable(lang == key, onClick = pick), verticalAlignment = Alignment.CenterVertically) { RadioButton(lang == key, pick); Text(label, fontSize = 13.sp) }
                    }

                    HorizontalDivider(color = Color(0x22FFFFFF))
                    SwitchRow(Icons.Rounded.VolumeUp, "الرد الصوتي", voiceEnabled) { voiceEnabled = it; prefs.edit().putBoolean("voice_enabled", it).apply() }
                    if (voiceEnabled) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("سرعة النطق", Modifier.weight(1f), fontSize = 12.sp, color = Color(0xFFCBD5E1))
                            Text(String.format(Locale.US, "%.2f×", voiceRate), fontSize = 12.sp, color = Neon)
                        }
                        Slider(voiceRate, { voiceRate = ((it * 20f).roundToInt() / 20f).coerceIn(0.85f, 1.25f) }, valueRange = 0.85f..1.25f, onValueChangeFinished = { prefs.edit().putFloat("voice_rate", voiceRate).apply() })
                    }

                    HorizontalDivider(color = Color(0x22FFFFFF))
                    Text("لهجة التعرّف الصوتي", fontSize = 13.sp, color = Color(0xFFCBD5E1))
                    dialects.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { (code, label) ->
                                FilterChip(dialect == code, { dialect = code; prefs.edit().putString("dialect", code).apply() }, { Text(label, fontSize = 11.sp, maxLines = 1) }, Modifier.weight(1f))
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0x22FFFFFF))
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0x1434D399)),
                        border = BorderStroke(1.dp, Color(0x4434D399))
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Security, null, tint = Color(0xFF34D399), modifier = Modifier.size(18.dp))
                                Text("الحراس الثلاثة (مفعّلة إجبارياً)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF6EE7B7))
                            }
                            Text("1. الحارس الأول — تطبيع اللهجات (DialectNormalizer) والتحقق من وضوح الأمر.", fontSize = 11.sp, color = Color(0xFFE2E8F0))
                            Text("2. الحارس الثاني — جدار الحماية الصارم (StrictSafetyGuard) + وضع الطفل + تأكيد الأوامر الحساسة.", fontSize = 11.sp, color = Color(0xFFE2E8F0))
                            Text("3. الحارس الثالث — فحص الصلاحيات والبيئة (SpeechRecognizer / Vosk).", fontSize = 11.sp, color = Color(0xFFE2E8F0))
                            if (lastGuardReport != null) {
                                Text(
                                    lastGuardReport.briefLine.ifBlank { lastGuardReport.summary },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (lastGuardReport.approved) Color(0xFF6EE7B7) else Color(0xFFFCD34D)
                                )
                                Text(
                                    "آخر فحص: «${lastGuardReport.command}» → ${lastGuardReport.summary}",
                                    fontSize = 10.sp,
                                    color = Color(0xFFCBD5E1)
                                )
                            } else {
                                Text("لا يتم تنفيذ أي أمر إلا بعد موافقة الحراس الثلاثة بالترتيب.", fontSize = 10.sp, color = Color(0xFF94A3B8))
                            }
                        }
                    }
                    WideButton(Icons.Rounded.RestartAlt, "مسح الذاكرة") {
                        Assistant.stopListening()
                        Assistant.resetDedup()
                        Assistant.heard = ""
                        Assistant.reply = "رجعنا من جديد، آمرني."
                        Assistant.lastGuardReport = null
                        OverlayService.instance?.setMood(AvatarMood.NORMAL, 100L)
                        close()
                    }
                    Footer()
                }
            }
        )
    }

    @Composable
    private fun UpdateDialog() {
        var dismissed by remember { mutableStateOf(false) }
        val cfg = RemoteConfig.config ?: return
        if (dismissed || !(cfg.hasUpdate || cfg.message.isNotEmpty())) return
        AlertDialog(
            onDismissRequest = { if (!RemoteConfig.blocked) dismissed = true },
            icon = { Icon(Icons.Rounded.Download, null) },
            confirmButton = {
                if (cfg.hasUpdate && cfg.url.isNotEmpty()) TextButton({ startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(cfg.url))) }) { Text("تحديث") }
            },
            dismissButton = { if (!RemoteConfig.blocked) TextButton({ dismissed = true }) { Text("لاحقاً") } },
            text = { Text(cfg.message.ifEmpty { "في نسخة جديدة من أمري" }) }
        )
    }

    @Composable
    private fun Footer() {
        Text(COPYRIGHT, Modifier.fillMaxWidth().padding(vertical = 8.dp), color = Color.Gray.copy(alpha = 0.7f), fontSize = 11.sp, textAlign = TextAlign.Center)
    }

@SuppressLint("SetJavaScriptEnabled")
    @Composable
    private fun AmriWebViewShell() {
        val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) Assistant.listen() }
        var webViewRef by remember { mutableStateOf<WebView?>(null) }

        // إرسال الحالة والصوت والمشاعر لحظياً من Kotlin إلى واجهة الموقع
        LaunchedEffect(Assistant.mode, Assistant.level, Assistant.heard, Assistant.reply) {
            val wv = webViewRef ?: return@LaunchedEffect
            val modeName = when (Assistant.mode) {
                Mode.READY -> "idle"
                Mode.LISTENING -> "listening"
                Mode.WORKING -> "thinking"
                Mode.SPEAKING -> "speaking"
            }
            val moodName = (OverlayService.instance?.currentMood ?: AvatarMood.NORMAL).name.lowercase()
            val safeHeard = JSONObject.quote(Assistant.heard)
            val safeReply = JSONObject.quote(Assistant.reply)
            val lvl = Assistant.level.coerceIn(0f, 1f)
            wv.evaluateJavascript(
                "window.AmriAvatar && window.AmriAvatar.update && window.AmriAvatar.update({mode:'$modeName',mood:'$moodName',level:$lvl,heard:$safeHeard,reply:$safeReply});",
                null
            )
        }

        @Composable
    private fun Footer() {
        Text(COPYRIGHT, Modifier.fillMaxWidth().padding(vertical = 8.dp), color = Color.Gray.copy(alpha = 0.7f), fontSize = 11.sp, textAlign = TextAlign.Center)
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Composable
    private fun AmriWebViewShell() {
        val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) Assistant.listen() }
        var webViewRef by remember { mutableStateOf<WebView?>(null) }

        // إرسال الحالة والصوت والمشاعر لحظياً من Kotlin إلى واجهة الموقع
        LaunchedEffect(Assistant.mode, Assistant.level, Assistant.heard, Assistant.reply) {
            val wv = webViewRef ?: return@LaunchedEffect
            val modeName = when (Assistant.mode) {
                Mode.READY -> "idle"
                Mode.LISTENING -> "listening"
                Mode.WORKING -> "thinking"
                Mode.SPEAKING -> "speaking"
            }
            val moodName = (OverlayService.instance?.currentMood ?: AvatarMood.NORMAL).name.lowercase()
            val safeHeard = JSONObject.quote(Assistant.heard)
            val safeReply = JSONObject.quote(Assistant.reply)
            val lvl = Assistant.level.coerceIn(0f, 1f)
            wv.evaluateJavascript(
                "window.AmriAvatar && window.AmriAvatar.update && window.AmriAvatar.update({mode:'$modeName',mood:'$moodName',level:$lvl,heard:$safeHeard,reply:$safeReply});",
                null
            )
        }

        AndroidView(
            modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            factory = { ctx ->
                // قراءة HTML كنص مباشر من الأصول لتفادي حظر file:// على أجهزة Redmi 9A / MIUI
                val htmlContent = try {
                    ctx.assets.open("web/index.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
                } catch (e: Exception) {
                    """
                    <!DOCTYPE html><html lang="ar" dir="rtl"><body style="background:#05070e;color:#f8fafc;font-family:sans-serif;padding:28px;text-align:center;">
                    <h3 style="color:#38bdf8;">تعذّر العثور على ملف الواجهة</h3>
                    <p style="color:#cbd5e1;font-size:13px;margin-top:10px;">تأكد أن الملف محفوظ في المسار:<br><b>app/src/main/assets/web/index.html</b></p>
                    <p style="color:#ef4444;font-size:12px;margin-top:10px;">${e.message ?: "FileNotFoundException"}</p>
                    </body></html>
                    """.trimIndent()
                }

                WebView(ctx).apply {
                    // إجبار الأبعاد الكاملة لمنع ظهور الارتفاع 0px داخل Jetpack Compose
                    layoutParams = android.view.ViewGroup.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    // تفعيل الرسم البرمجي لتفادي الشاشة السوداء في WebView على Redmi 9A
                    setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)
                    setBackgroundColor(android.graphics.Color.parseColor("#05070e"))
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = true
                    settings.allowContentAccess = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
                    webChromeClient = WebChromeClient()
                    webViewClient = WebViewClient()
                    addJavascriptInterface(object {
                        @JavascriptInterface
                        fun listen() = runOnUiThread {
                            if (granted(Manifest.permission.RECORD_AUDIO)) Assistant.listen()
                            else mic.launch(Manifest.permission.RECORD_AUDIO)
                        }

                        @JavascriptInterface
                        fun stop() = runOnUiThread {
                            Assistant.stopListening()
                            Assistant.stopFamilyAlarm()
                        }

                        @JavascriptInterface
                        fun command(text: String) = runOnUiThread {
                            val report = ThreeGuards.runPipeline(this@MainActivity, text, false, emptyList())
                            Assistant.lastGuardReport = report
                            if (report.approved) {
                                AmriLearner.recordApprovedCommand(this@MainActivity, text, report)
                                Assistant.command(text, confirmed = false)
                            } else {
                                Assistant.reply = report.summary.ifBlank { "تم إيقاف الأمر بواسطة الحراس الثلاثة." }
                            }
                        }

                        @JavascriptInterface
                        fun toggleOverlay(enable: Boolean) = runOnUiThread {
                            toggleAvatar(enable)
                        }
                    }, "AmriBridge")
                    loadDataWithBaseURL("file:///android_asset/web/", htmlContent, "text/html", "UTF-8", null)
                    webViewRef = this
                }
            },
            update = { wv ->
                wv.layoutParams = android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        )
    }
}
