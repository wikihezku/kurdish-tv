package io.github.wikihezku.kurdtv

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class LoadResult(val channels: List<Channel>, val fromDownload: Boolean, val warning: String?)

class ChannelRepo(private val context: Context) {
    private val cache = File(context.filesDir, "channels.json")
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var listUrl: String
        get() = prefs.getString("list_url", BuildConfig.LIST_URL) ?: BuildConfig.LIST_URL
        set(value) = prefs.edit().putString("list_url", value.trim()).apply()

    // Downloaded copy first, then the list built into the app
    fun loadLocal(): LoadResult {
        var warning: String? = null
        if (cache.exists()) {
            try {
                return LoadResult(ChannelJson.parse(cache.readText()), true, null)
            } catch (e: Exception) {
                warning = "The downloaded channel list is broken, so the built-in list is shown."
            }
        }
        val text = context.assets.open("channels.json").bufferedReader().use { it.readText() }
        return LoadResult(ChannelJson.parse(text), false, warning)
    }

    // Runs on a background thread; throws with a readable message on failure
    fun download(): List<Channel> {
        val url = listUrl
        if (url.isBlank()) throw IllegalStateException("No list address is set.")
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10000
        conn.readTimeout = 15000
        try {
            val code = conn.responseCode
            if (code != 200) throw IllegalStateException("The list address answered with error $code.")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val channels = ChannelJson.parse(text)
            if (channels.isEmpty()) throw IllegalStateException("The downloaded list has no channels.")
            cache.writeText(text)
            return channels
        } finally {
            conn.disconnect()
        }
    }
}

object ChannelStore {
    var channels: List<Channel> = emptyList()

    fun find(context: Context, id: String?): Channel? {
        if (channels.isEmpty()) channels = ChannelRepo(context).loadLocal().channels
        return channels.firstOrNull { it.id == id }
    }
}
