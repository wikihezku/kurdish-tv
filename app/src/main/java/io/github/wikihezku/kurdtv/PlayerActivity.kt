package io.github.wikihezku.kurdtv

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

// Plays a channel's direct HLS stream with Media3
class PlayerActivity : AppCompatActivity() {
    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var message: TextView
    private lateinit var channel: Channel
    private var sourceIndex = 0
    private var failed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        playerView = findViewById(R.id.player_view)
        message = findViewById(R.id.message)
        val found = ChannelStore.find(this, intent.getStringExtra(Launcher.EXTRA_ID))
        if (found == null) {
            finish()
            return
        }
        channel = found
        sourceIndex = intent.getIntExtra(Launcher.EXTRA_SOURCE, 0)
    }

    override fun onStart() {
        super.onStart()
        if (::channel.isInitialized) startPlayer()
    }

    override fun onStop() {
        super.onStop()
        player?.release()
        player = null
    }

    private fun startPlayer() {
        val source = channel.sources.getOrNull(sourceIndex) ?: return
        failed = false
        showMessage(getString(R.string.loading, channel.name))
        val p = ExoPlayer.Builder(this).build()
        player = p
        playerView.player = p
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && !failed) message.visibility = View.GONE
            }

            override fun onPlayerError(error: PlaybackException) {
                failed = true
                showMessage(getString(R.string.play_failed, channel.name, error.errorCodeName))
            }
        })
        p.setMediaItem(
            MediaItem.Builder()
                .setUri(source.url)
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .build()
        )
        p.playWhenReady = true
        p.prepare()
    }

    private fun showMessage(text: String) {
        message.text = text
        message.visibility = View.VISIBLE
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && ::channel.isInitialized) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                    val step = if (event.keyCode == KeyEvent.KEYCODE_CHANNEL_UP) -1 else 1
                    Launcher.neighbor(channel, step)?.let {
                        Launcher.open(this, it)
                        finish()
                    }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MENU -> {
                    if (failed || event.keyCode == KeyEvent.KEYCODE_MENU) {
                        Launcher.choose(this, channel) { finish() }
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
