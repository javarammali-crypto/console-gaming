package com.consolegaming.admin.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.consolegaming.admin.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
    /** True when [apkUrl] is a direct APK file the app can download and install itself. */
    val direct: Boolean = true,
)

/**
 * Forced updates: the app asks GitHub for the latest release in the public releases repo.
 * The release tag is "v1.0.<versionCode>". If that number is higher than this build,
 * the app is locked behind the update screen until the new APK is installed.
 */
class UpdateManager(private val context: Context) {

    suspend fun fetchLatest(): ReleaseInfo? = withContext(Dispatchers.IO) {
        val url = URL("https://api.github.com/repos/${BuildConfig.RELEASES_REPO}/releases/latest")
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "ConsoleGamingAdmin-Android/${BuildConfig.VERSION_NAME}")
            if (conn.responseCode != 200) return@withContext null
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.optString("tag_name")
            val code = Regex("(\\d+)$").find(tag)?.value?.toIntOrNull() ?: return@withContext null
            val assets = json.optJSONArray("assets") ?: return@withContext null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                    return@withContext ReleaseInfo(
                        versionCode = code,
                        versionName = tag.removePrefix("v"),
                        notes = json.optString("body").trim(),
                        apkUrl = a.optString("browser_download_url"),
                        apkSize = a.optLong("size"),
                    )
                }
            }
            null
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun isDirectApk(url: String): Boolean {
        val u = url.lowercase().substringBefore('?')
        return u.endsWith(".apk") || u.contains("/releases/download/")
    }

    fun openInBrowser(activity: Activity, url: String) {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    fun isNewer(info: ReleaseInfo) = info.versionCode > BuildConfig.VERSION_CODE

    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(activity: Activity) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )
        activity.startActivity(intent)
    }

    private fun apkFile(info: ReleaseInfo): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        return File(dir, "CGAdmin-${info.versionCode}.apk")
    }

    /** Downloads the APK (re-uses a finished download of the same version). */
    suspend fun download(info: ReleaseInfo, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val target = apkFile(info)
        if (target.exists() && target.length() > 0 && (info.apkSize <= 0 || target.length() == info.apkSize)) {
            onProgress(1f)
            return@withContext target
        }
        // Clean up older downloads
        target.parentFile?.listFiles()?.forEach { if (it != target) it.delete() }

        val part = File(target.parentFile, target.name + ".part")
        var url = URL(info.apkUrl)
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            conn = url.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("User-Agent", "ConsoleGamingAdmin-Android/${BuildConfig.VERSION_NAME}")
            val code = conn.responseCode
            if (code in 300..399 && redirects < 5) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                url = URL(url, location)
                redirects++
                continue
            }
            if (code != 200) {
                conn.disconnect()
                throw IllegalStateException("Download failed (HTTP $code)")
            }
            break
        }
        try {
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.apkSize
            conn.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    var lastReported = 0f
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        done += n
                        if (total > 0) {
                            val p = (done.toFloat() / total).coerceIn(0f, 1f)
                            if (p - lastReported >= 0.01f) {
                                lastReported = p
                                onProgress(p)
                            }
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        if (target.exists()) target.delete()
        if (!part.renameTo(target)) throw IllegalStateException("Could not save the update file")
        onProgress(1f)
        target
    }

    fun install(activity: Activity, file: File) {
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activity.startActivity(intent)
    }
}
