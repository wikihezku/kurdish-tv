package io.github.wikihezku.kurdtv

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// A newer app file found on the repository's "latest" release
data class AppUpdate(val versionCode: Int, val versionName: String, val apkUrl: String)

object Updater {
    private const val RELEASE_URL = "https://api.github.com/repos/wikihezku/kurdish-tv/releases/tags/latest"
    private val APK_NAME = Regex("""kurdish-tv-(\d+)\.(\d+)\.(\d+)\.apk""")

    // Runs on a background thread; returns null when the installed app is the newest
    fun check(): AppUpdate? {
        val json = JSONObject(get(RELEASE_URL).bufferedReader().use { it.readText() })
        val assets = json.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val match = APK_NAME.matchEntire(asset.getString("name")) ?: continue
            // The build number is the last part of the version and the app's versionCode
            val code = match.groupValues[3].toInt()
            if (code <= BuildConfig.VERSION_CODE) return null
            val name = "${match.groupValues[1]}.${match.groupValues[2]}.${match.groupValues[3]}"
            return AppUpdate(code, name, asset.getString("browser_download_url"))
        }
        throw IllegalStateException("The latest release has no app file.")
    }

    // Runs on a background thread; saves the app file in the app's cache
    fun download(context: Context, update: AppUpdate, onProgress: (Int) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "kurdish-tv-${update.versionName}.apk")
        val conn = open(update.apkUrl)
        try {
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    var lastPercent = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        if (total > 0) {
                            val percent = (done * 100 / total).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent)
                            }
                        }
                    }
                    if (total > 0 && done != total) throw IllegalStateException("The download stopped before the end.")
                }
            }
        } finally {
            conn.disconnect()
        }
        return file
    }

    // True when Android lets this app open the installer
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    // Opens the screen where the user allows this app to install apps
    fun openInstallSetting(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
            activity.startActivity(intent)
        }
    }

    // Hands the downloaded file to Android's installer
    fun install(activity: Activity, file: File) {
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.files", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        activity.startActivity(intent)
    }

    private fun get(url: String) = open(url).inputStream

    // Follows redirects, since GitHub sends downloads to another host
    private fun open(url: String): HttpURLConnection {
        var current = URL(url)
        repeat(5) {
            val conn = current.openConnection() as HttpURLConnection
            conn.connectTimeout = 10000
            conn.readTimeout = 30000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", "kurdish-tv/${BuildConfig.VERSION_NAME}")
            val code = conn.responseCode
            if (code in 300..399) {
                val next = conn.getHeaderField("Location") ?: throw IllegalStateException("GitHub sent a redirect with no address.")
                conn.disconnect()
                current = URL(current, next)
                return@repeat
            }
            if (code != 200) {
                conn.disconnect()
                throw IllegalStateException("GitHub answered with error $code.")
            }
            return conn
        }
        throw IllegalStateException("Too many redirects.")
    }
}
