package com.amri.app

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject
import kotlin.concurrent.thread

/** Read-only GET of config.json. Sends no user data and no keys. */
object RemoteConfig {
    class Config(val hasUpdate: Boolean, val force: Boolean, val url: String, val message: String)
    var config by mutableStateOf<Config?>(null)
    val blocked get() = config?.let { it.hasUpdate && it.force && it.url.isNotEmpty() } == true

    fun fetch() {
        thread {
            try {
                val c = URL("https://raw.githubusercontent.com/${BuildConfig.REPO}/main/config.json")
                    .openConnection() as HttpsURLConnection
                c.connectTimeout = 5000; c.readTimeout = 5000
                val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                // Only links inside your own repo are accepted
                val url = j.optString("update_url").takeIf { it.startsWith("https://github.com/${BuildConfig.REPO}/") } ?: ""
                val result = Config(j.optInt("latest_version") > BuildConfig.VERSION_CODE,
                    j.optBoolean("force_update"), url, j.optString("message"))
                Handler(Looper.getMainLooper()).post { config = result }
            } catch (e: Exception) { /* offline: carry on */ }
        }
    }
}
