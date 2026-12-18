package io.github.wikihezku.kurdtv

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

// Shows YouTube's embedded player or a channel's official page inside the app
class WebPlayerActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private lateinit var fullscreen: FrameLayout
    private lateinit var message: TextView
    private lateinit var channel: Channel
    private var source: Source? = null
    private var customView: View? = null
    private var pageError = false
    private var customCallback: WebChromeClient.CustomViewCallback? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_web)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        web = findViewById(R.id.web)
        fullscreen = findViewById(R.id.fullscreen)
        message = findViewById(R.id.message)

        val found = ChannelStore.find(this, intent.getStringExtra(Launcher.EXTRA_ID))
        val src = found?.sources?.getOrNull(intent.getIntExtra(Launcher.EXTRA_SOURCE, 0))
        if (found == null || src == null) {
            finish()
            return
        }
        channel = found
        source = src

        with(web.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                customView = view
                customCallback = callback
                fullscreen.addView(view, FrameLayout.LayoutParams(-1, -1))
                fullscreen.visibility = View.VISIBLE
                web.visibility = View.GONE
            }

            override fun onHideCustomView() {
                leaveFullscreen()
            }
        }
        web.webViewClient = object : WebViewClient() {
            // Keeps every link inside the app; app links such as intent:// are refused
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val scheme = request.url.scheme ?: return true
                return scheme != "http" && scheme != "https"
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (!pageError) message.visibility = View.GONE
                if (source?.type == SourceType.WEB) view.evaluateJavascript(AUTOPLAY_JS, null)
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    pageError = true
                    showMessage(getString(R.string.page_failed, channel.name, error.description))
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    customView != null -> leaveFullscreen()
                    source?.type == SourceType.WEB && web.canGoBack() -> web.goBack()
                    else -> finish()
                }
            }
        })

        showMessage(getString(R.string.loading, channel.name))
        if (src.type == SourceType.YOUTUBE) loadYoutube(src) else web.loadUrl(src.url)
    }

    // YouTube's own embedded player; the app's origin is sent so YouTube accepts the embed
    private fun loadYoutube(src: Source) {
        val origin = "https://$packageName"
        val embed = if (src.youtubeVideo.isNotBlank()) {
            "https://www.youtube.com/embed/${src.youtubeVideo}?"
        } else {
            "https://www.youtube.com/embed/live_stream?channel=${src.youtubeChannel}&"
        }
        val url = embed + "autoplay=1&playsinline=1&rel=0&enablejsapi=1&origin=" + Uri.encode(origin)
        val html = """
            <!DOCTYPE html>
            <html><head>
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>
              html, body { margin: 0; height: 100%; background: #000; overflow: hidden; }
              iframe { position: fixed; top: 0; left: 0; width: 100%; height: 100%; border: 0; }
            </style>
            </head><body>
            <iframe src="$url" allow="autoplay; encrypted-media; fullscreen; picture-in-picture"
              allowfullscreen referrerpolicy="strict-origin-when-cross-origin"></iframe>
            </body></html>
        """.trimIndent()
        web.loadDataWithBaseURL("$origin/", html, "text/html", "utf-8", null)
    }

    private fun leaveFullscreen() {
        customView?.let { fullscreen.removeView(it) }
        customView = null
        fullscreen.visibility = View.GONE
        web.visibility = View.VISIBLE
        customCallback?.onCustomViewHidden()
        customCallback = null
    }

    private fun showMessage(text: String) {
        message.text = text
        message.visibility = View.VISIBLE
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && ::channel.isInitialized) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_MENU -> {
                    Launcher.choose(this, channel) { finish() }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    if (pageError) {
                        Launcher.choose(this, channel) { finish() }
                        return true
                    }
                }
                KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                    val step = if (event.keyCode == KeyEvent.KEYCODE_CHANNEL_UP) -1 else 1
                    Launcher.neighbor(channel, step)?.let {
                        Launcher.open(this, it)
                        finish()
                    }
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
    }

    override fun onPause() {
        web.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }

    companion object {
        // Starts the first video on the page and scrolls it into view
        private const val AUTOPLAY_JS =
            "(function(){var v=document.querySelector('video');if(v){v.scrollIntoView();var p=v.play();if(p&&p.catch){p.catch(function(){});}}})();"
    }
}
