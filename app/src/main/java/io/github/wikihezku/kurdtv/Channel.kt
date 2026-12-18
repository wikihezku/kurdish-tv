package io.github.wikihezku.kurdtv

import android.net.Uri
import org.json.JSONObject

enum class SourceType { HLS, YOUTUBE, WEB }

data class Source(
    val type: SourceType,
    val url: String = "",
    val youtubeChannel: String = "",
    val youtubeVideo: String = "",
    val label: String = "",
) {
    // Short name shown on the channel card
    fun shortLabel(): String = when (type) {
        SourceType.HLS -> "Stream"
        SourceType.YOUTUBE -> "YouTube"
        SourceType.WEB -> label.ifBlank { "Web page" }
    }

    // Longer name shown in the source chooser
    fun longLabel(): String = when (type) {
        SourceType.HLS -> "Direct stream"
        SourceType.YOUTUBE -> "YouTube (inside the app)"
        SourceType.WEB -> label.ifBlank { "Official page" } + " (" + (Uri.parse(url).host ?: url) + ")"
    }
}

data class Channel(
    val id: String,
    val name: String,
    val dialect: String,
    val note: String,
    val sources: List<Source>,
)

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
                    note = o.optString("note"),
                    sources = sources,
                )
            )
        }
        return result
    }
}
