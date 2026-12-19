package io.github.wikihezku.kurdtv

import android.content.Context
import android.content.Intent
import androidx.appcompat.app.AlertDialog

object Launcher {
    const val EXTRA_ID = "channel_id"
    const val EXTRA_SOURCE = "source_index"

    fun open(context: Context, channel: Channel, index: Int = 0) {
        val source = channel.sources.getOrNull(index) ?: return
        val target = if (source.type == SourceType.HLS) PlayerActivity::class.java else WebPlayerActivity::class.java
        context.startActivity(
            Intent(context, target)
                .putExtra(EXTRA_ID, channel.id)
                .putExtra(EXTRA_SOURCE, index)
        )
    }

    // Lets the viewer pick which of the channel's sources to play
    fun choose(context: Context, channel: Channel, onPicked: (() -> Unit)? = null) {
        val labels = channel.sources.map<Source, CharSequence> { it.longLabel(context) }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle(channel.name)
            .setItems(labels) { _, which ->
                open(context, channel, which)
                onPicked?.invoke()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun neighbor(channel: Channel, step: Int): Channel? {
        val shown = ChannelStore.visible
        val list = if (shown.any { it.id == channel.id }) shown else ChannelStore.channels
        val i = list.indexOfFirst { it.id == channel.id }
        if (i < 0 || list.isEmpty()) return null
        return list[((i + step) % list.size + list.size) % list.size]
    }
}
