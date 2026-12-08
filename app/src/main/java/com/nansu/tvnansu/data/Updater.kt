package com.nansu.tvnansu.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.nansu.tvnansu.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File

/**
 * Updates from the project's GitHub releases. Every build published by CI is a
 * release tagged v0.1.N with TVnansu.apk attached, signed with the same key, so
 * installing it over the app keeps profiles, lists and favourites.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/nansuart/TVnansu/releases/latest"

    data class Release(val build: Int, val name: String, val apkUrl: String, val size: Long, val notes: String?)

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val release: Release) : State
        data class Downloading(val release: Release, val progress: Float) : State
        data class Ready(val release: Release, val file: File) : State
        data class Failed(val message: String) : State
    }

    val state = MutableStateFlow<State>(State.Idle)

    val currentBuild: Int get() = BuildConfig.VERSION_CODE

    /** Asks GitHub for the latest release; null when it can't be read. */
    suspend fun latest(http: OkHttpClient): Release? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(LATEST)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "nansu-tv/${BuildConfig.VERSION_NAME}")
                .build()
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching null
                val json = JSONObject(res.body?.string() ?: return@runCatching null)
                val tag = json.optString("tag_name")
                val build = tag.substringAfterLast('.').toIntOrNull() ?: return@runCatching null
                val assets = json.optJSONArray("assets") ?: return@runCatching null
                var url: String? = null
                var size = 0L
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk")) {
                        url = a.optString("browser_download_url")
                        size = a.optLong("size")
                        break
                    }
                }
                Release(build, tag.removePrefix("v"), url ?: return@runCatching null, size, json.optString("body").takeIf { it.isNotBlank() })
            }
        }.getOrNull()
    }

    /** Checks and records the result in [state]. Returns the newer release, if any. */
    suspend fun check(http: OkHttpClient): Release? {
        val s = state.value
        if (s is State.Downloading || s is State.Ready) return (s as? State.Ready)?.release
        state.value = State.Checking
        val rel = latest(http)
        state.value = when {
            rel == null -> State.Failed("No se pudo consultar GitHub. Revisa la conexión.")
            rel.build > currentBuild -> State.Available(rel)
            else -> State.UpToDate
        }
        return rel?.takeIf { it.build > currentBuild }
    }

    /** Downloads the APK into the cache, reporting progress in [state]. */
    suspend fun download(context: Context, http: OkHttpClient, rel: Release): File? = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "nansu-tv-${rel.name}.apk")
        state.value = State.Downloading(rel, 0f)
        val ok = runCatching {
            val req = Request.Builder().url(rel.apkUrl).header("User-Agent", "nansu-tv").build()
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val body = res.body ?: error("vacío")
                val total = body.contentLength().takeIf { it > 0 } ?: rel.size
                body.byteStream().use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        var lastShown = 0f
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            read += n
                            if (total > 0) {
                                val p = (read.toFloat() / total).coerceIn(0f, 1f)
                                if (p - lastShown >= 0.02f) {
                                    lastShown = p
                                    state.value = State.Downloading(rel, p)
                                }
                            }
                        }
                    }
                }
            }
            file.length() > 100_000
        }.getOrDefault(false)
        if (ok) {
            state.value = State.Ready(rel, file)
            file
        } else {
            file.delete()
            state.value = State.Failed("No se pudo descargar la actualización.")
            null
        }
    }

    /**
     * Opens the system installer. On Android 8+ the app needs the "install unknown
     * apps" permission once; without it the settings page opens instead and the
     * return value is false.
     */
    fun install(context: Context, file: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(settings) }
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            state.value = State.Failed("Este dispositivo no tiene instalador de paquetes.")
            false
        }
    }
}
