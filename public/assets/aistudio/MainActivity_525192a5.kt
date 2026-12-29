package com.amri.app

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Background = Brush.verticalGradient(listOf(Color(0xFF17123A), Color(0xFF080B1C), Color(0xFF020308)))
private val CardColor = Color(0x14FFFFFF)
private val CardBorder = BorderStroke(1.dp, Color(0x267C8CFF))
private val Neon = Color(0xFF8B9CFF)
private const val COPYRIGHT = "تطوير: يزن نزار فايز أبو سنيمة © 2026"

private fun modeColor(mode: Mode) = when (mode) {
    Mode.READY -> Color(0xFF3B82F6)
    Mode.LISTENING -> Color(0xFF22C55E)
    Mode.WORKING -> Color(0xFFF97316)
    Mode.SPEAKING -> Color(0xFF8B5CF6)
}

private fun modeText(mode: Mode) = when (mode) {
    Mode.READY -> "جاهز"
    Mode.LISTENING -> "يسمعك"
    Mode.WORKING -> "ينفّذ"
    Mode.SPEAKING -> "يرد"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        // Confirmation is mandatory now: clear any old "off" value
        Assistant.prefs(this).edit().remove("confirm").apply()
        Assistant.init(AmriService.instance ?: this)
        RemoteConfig.fetch()
        setContent {
            MaterialTheme(darkColorScheme(primary = Neon)) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF020308), contentColor = Color.White) { Screen() }
            }
        }
    }

    override fun onStart() { super.onStart(); Assistant.visible = true }
    override fun onStop() { Assistant.visible = false; super.onStop() }

    private fun toggleAvatar(want: Boolean) {
        val service = Intent(this, OverlayService::class.java)
        if (!want) { stopService(service); return }
        if (!granted(Manifest.permission.RECORD_AUDIO)) return
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "اسمح بالظهور فوق التطبيقات وارجع فعّل المفتاح", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } else startForegroundService(service)
    }

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** Opens Google's offline language screen, or the voice input settings */
    private fun openOfflineVoiceDownload() {
        val google = Intent().setComponent(ComponentName("com.google.android.googlequicksearchbox",
            "com.google.android.voicesearch.greco3.languagepack.InstallActivity"))
        for (intent in listOf(google, Intent(Settings.ACTION_VOICE_INPUT_SETTINGS), Intent(Settings.ACTION_SETTINGS))) {
            try {
                startActivity(intent)
                Toast.makeText(this, "نزّل العربية من التعرّف على الكلام بدون إنترنت", Toast.LENGTH_LONG).show()
                return
            } catch (e: Exception) {
                // Not available on this phone, try the next screen
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Screen() {
        var settings by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxSize().background(Background).safeDrawingPadding()) {
            TopAppBar(
                title = { Text("أَمْرِي | Amri", fontSize = 22.sp) },
                actions = {
                    IconButton({ settings = true }) { Icon(Icons.Rounded.Settings, "الإعدادات", tint = Neon) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = Color.White),
                windowInsets = WindowInsets(0)
            )
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatusLine()
                VoiceRing()
                Conversation()
                QuickChips()
                Controls()
                Footer()
            }
        }
        if (settings) SettingsDialog { settings = false }
        UpdateDialog()
    }

    @Composable
    private fun StatusLine() {
        val mode = Assistant.mode
        val online = remember(mode) {
            val net = getSystemService(ConnectivityManager::class.java)
            net.getNetworkCapabilities(net.activeNetwork)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (online) Icons.Rounded.Wifi else Icons.Rounded.WifiOff, null, Modifier.size(18.dp), modeColor(mode))
            Spacer(Modifier.width(8.dp))
            Text((if (online) "متصل" else "بدون نت") + " • " + modeText(mode), color = modeColor(mode))
        }
    }

    @Composable
    private fun VoiceRing() {
        val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) Assistant.listen() }
        val mode = Assistant.mode
        val color = modeColor(mode)
        // Animate only while busy, so an idle screen draws nothing
        val pulse: State<Float>? = if (mode == Mode.READY) null else {
            rememberInfiniteTransition(label = "pulse").animateFloat(
                0f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "p")
        }
        Box(
            Modifier.size(200.dp).clip(CircleShape).clickable {
                if (granted(Manifest.permission.RECORD_AUDIO)) Assistant.listen()
                else mic.launch(Manifest.permission.RECORD_AUDIO)
            },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                // State is read here, so changes redraw without recomposing
                val boost = (pulse?.value ?: 0f) * 0.08f + if (mode == Mode.LISTENING) Assistant.level * 0.2f else 0f
                val core = size.minDimension * 0.24f
                for (i in 3 downTo 1) drawCircle(color.copy(alpha = 0.11f), core * (1f + i * (0.2f + boost * 0.6f)))
                drawCircle(color, core * (1f + boost * 0.5f))
            }
            Icon(Icons.Rounded.Mic, "تحدّث", Modifier.size(44.dp), Color.White)
        }
    }

    @Composable
    private fun InfoCard(icon: ImageVector, title: String, value: String) {
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = CardColor, contentColor = Color.White),
            border = CardBorder
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = Neon)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(title, fontSize = 12.sp, color = Color.Gray)
                    Text(value.ifEmpty { "..." }, fontSize = 17.sp)
                }
            }
        }
    }

    @Composable
    private fun Conversation() {
        InfoCard(Icons.Rounded.Hearing, "ما سمعه التطبيق", Assistant.heard)
        InfoCard(Icons.AutoMirrored.Rounded.Chat, "رد أمري", Assistant.reply)
        InfoCard(Icons.Rounded.SmartToy, "الروبوت العائم",
            if (OverlayService.on) modeText(Assistant.mode) else "مخفي")
    }

    @Composable
    private fun QuickChips() {
        val commands = remember {
            listOf(
                "افتح واتساب" to Icons.AutoMirrored.Rounded.Chat,
                "ولع الكشاف" to Icons.Rounded.FlashlightOn,
                "طفي الكشاف" to Icons.Rounded.FlashlightOff,
                "كم الساعة" to Icons.Rounded.Schedule,
                "كتم الصوت" to Icons.AutoMirrored.Rounded.VolumeOff,
                "كم شحن البطارية" to Icons.Rounded.BatteryFull
            )
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((command, icon) in commands) {
                AssistChip(
                    onClick = { Assistant.command(command) },
                    label = { Text(command, color = Color.White) },
                    leadingIcon = { Icon(icon, null, Modifier.size(18.dp), Neon) }
                )
            }
        }
    }

    @Composable
    private fun SwitchRow(icon: ImageVector, label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Neon)
            Spacer(Modifier.width(12.dp))
            Text(label, Modifier.weight(1f))
            Switch(checked, onChange)
        }
    }

    @Composable
    private fun Controls() {
        var speed by remember { mutableStateOf(Assistant.prefs(this).getString("speed", "show")) }
        val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { toggleAvatar(true) }
        SwitchRow(Icons.Rounded.Hearing, "الاستماع التلقائي", Assistant.autoListen) { Assistant.setAuto(it) }
        SwitchRow(Icons.Rounded.SmartToy, "المجسم العائم", OverlayService.on) { want ->
            val need = mutableListOf(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) need.add(Manifest.permission.POST_NOTIFICATIONS)
            if (want && need.any { !granted(it) }) perms.launch(need.toTypedArray())
            else toggleAvatar(want)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Speed, null, tint = Neon)
            Spacer(Modifier.width(8.dp))
            Text("سرعة الروبوت")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((key, label) in listOf("fast" to "سريعة", "medium" to "متوسطة", "show" to "استعراضية")) {
                FilterChip(
                    selected = speed == key,
                    onClick = { speed = key; Assistant.prefs(this@MainActivity).edit().putString("speed", key).apply() },
                    label = { Text(label) }
                )
            }
        }
    }

    @Composable
    private fun WideButton(icon: ImageVector, label: String, onClick: () -> Unit) {
        FilledTonalButton(onClick, Modifier.fillMaxWidth()) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(label)
        }
    }

    @Composable
    private fun SettingsDialog(close: () -> Unit) {
        var lang by remember { mutableStateOf(Assistant.prefs(this).getString("lang", "auto")) }
        val contacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
        AlertDialog(
            onDismissRequest = close,
            confirmButton = { TextButton(close) { Text("تم") } },
            icon = { Icon(Icons.Rounded.Settings, null) },
            title = { Text("الإعدادات") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WideButton(Icons.Rounded.Accessibility, "تفعيل إمكانية الوصول") {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                    WideButton(Icons.Rounded.Contacts, "السماح بجهات الاتصال") {
                        contacts.launch(Manifest.permission.READ_CONTACTS)
                    }
                    WideButton(Icons.Rounded.Download, "تحميل حزمة اللغة العربية أوفلاين") { openOfflineVoiceDownload() }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Translate, null, tint = Neon)
                        Spacer(Modifier.width(8.dp))
                        Text("اللغة")
                    }
                    for ((key, label) in listOf("auto" to "عربي + English", "en" to "English", "other" to "إملاء بلغة الهاتف")) {
                        val pick: () -> Unit = { lang = key; Assistant.prefs(this@MainActivity).edit().putString("lang", key).apply() }
                        Row(Modifier.fillMaxWidth().selectable(selected = lang == key, onClick = pick), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(lang == key, pick)
                            Text(label)
                        }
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
                if (cfg.hasUpdate && cfg.url.isNotEmpty()) TextButton({
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(cfg.url)))
                }) { Text("تحديث") }
            },
            dismissButton = { if (!RemoteConfig.blocked) TextButton({ dismissed = true }) { Text("لاحقاً") } },
            text = { Text(cfg.message.ifEmpty { "في نسخة جديدة من أمري" }) }
        )
    }

    @Composable
    private fun Footer() {
        Text(COPYRIGHT, Modifier.fillMaxWidth().padding(vertical = 8.dp),
            color = Color.Gray.copy(alpha = 0.7f), fontSize = 11.sp, textAlign = TextAlign.Center)
    }
}
