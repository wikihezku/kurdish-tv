package io.github.wikihezku.kurdtv

import android.content.Context
import android.net.Uri
import org.json.JSONObject

enum class SourceType { HLS, YOUTUBE, WEB }

data class Source(
    val type: SourceType,
    val url: String = "",
    val youtubeChannel: String = "",
    val youtubeVideo: String = "",
    val label: String = "",
    val labelKu: String = "",
    // Text of the button on the page that switches to this channel
    val select: String = "",
) {
    private fun label(context: Context): String =
        if (Lang.isKurmanci(context) && labelKu.isNotBlank()) labelKu else label

    // Short name shown on the channel card
    fun shortLabel(context: Context): String = when (type) {
        SourceType.HLS -> context.getString(R.string.source_stream)
        SourceType.YOUTUBE -> context.getString(R.string.source_youtube)
        SourceType.WEB -> label(context).ifBlank { context.getString(R.string.source_web) }
    }

    // Longer name shown in the source chooser
    fun longLabel(context: Context): String = when (type) {
        SourceType.HLS -> context.getString(R.string.source_stream_long)
        SourceType.YOUTUBE -> context.getString(R.string.source_youtube_long)
        SourceType.WEB -> label(context).ifBlank { context.getString(R.string.source_web_long) } +
            " (" + (Uri.parse(url).host ?: url) + ")"
    }
}

data class Channel(
    val id: String,
    val name: String,
    val dialect: String,
    val dialectKu: String,
    val note: String,
    val sources: List<Source>,
) {
    fun speaks(dialect: String): Boolean = this.dialect.contains(dialect, ignoreCase = true)

    fun dialect(context: Context): String =
        if (Lang.isKurmanci(context) && dialectKu.isNotBlank()) dialectKu else dialect
}

object ChannelJson {
    fun parse(text: String): List<Channel> {
        val array = JSONObject(text).getJSONArray("channels")
        val result = ArrayList<Channel>()
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            val srcArray = o.optJSONArray("sources")
            val sources = ArrayList<Source>()
            if (srcArray != null) {
                for (j in 0 until srcArray.length()) {
                    val s = srcArray.getJSONObject(j)
                    val type = when (s.optString("type")) {
                        "hls" -> SourceType.HLS
                        "youtube" -> SourceType.YOUTUBE
                        "web" -> SourceType.WEB
                        else -> null
                    } ?: continue
                    sources.add(
                        Source(
                            type = type,
                            url = s.optString("url"),
                            youtubeChannel = s.optString("channel"),
                            youtubeVideo = s.optString("video"),
                            label = s.optString("label"),
                            labelKu = s.optString("label_ku"),
                            select = s.optString("select"),
                        )
                    )
                }
            }
            if (sources.isEmpty()) continue
            result.add(
                Channel(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    dialect = o.optString("dialect"),
                    dialectKu = o.optString("dialect_ku"),
                    note = o.optString("note"),
                    sources = sources,
                )
            )
        }
        return result
    }
}
