package io.github.wikihezku.kurdtv

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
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
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sign

// Shows YouTube's embedded player or a channel's official page inside the app
class WebPlayerActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private lateinit var fullscreen: FrameLayout
    private lateinit var message: TextView
    private lateinit var hint: TextView
    private lateinit var pointer: PointerView
    private lateinit var channel: Channel
    private var source: Source? = null
    private var customView: View? = null
    private var pageError = false
    private var customCallback: WebChromeClient.CustomViewCallback? = null

    // Whether the page's video should fill the screen
    private var fillWanted = true
    private var okLongPress = false
    private val handler = Handler(Looper.getMainLooper())
    private val hidePointer = Runnable { pointer.visibility = View.GONE }
    private val hideHint = Runnable { hint.visibility = View.GONE }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_web)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        web = findViewById(R.id.web)
        fullscreen = findViewById(R.id.fullscreen)
        message = findViewById(R.id.message)
        hint = findViewById(R.id.hint)
        pointer = findViewById(R.id.pointer)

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
                if (source?.type == SourceType.WEB) runFill(if (fillWanted) "true" else "false", null)
                view.evaluateJavascript(SOUND_JS, null)
                val select = source?.select.orEmpty()
                if (select.isNotBlank()) {
                    view.evaluateJavascript(SELECT_JS.replace("__TEXT__", JSONObject.quote(select)), null)
                }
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
                    pointer.visibility == View.VISIBLE -> {
                        handler.removeCallbacks(hidePointer)
                        pointer.visibility = View.GONE
                    }
                    customView != null -> leaveFullscreen()
                    source?.type == SourceType.WEB && web.canGoBack() -> web.goBack()
                    else -> finish()
                }
            }
        })

        showMessage(getString(R.string.loading, channel.name))
        showHint(getString(if (src.type == SourceType.YOUTUBE) R.string.web_hint_youtube else R.string.web_hint), 8000)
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
        val url = embed + "autoplay=1&mute=0&playsinline=1&rel=0&enablejsapi=1&origin=" + Uri.encode(origin)
        val html = """
            <!DOCTYPE html>
            <html><head>
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>
              html, body { margin: 0; height: 100%; background: #000; overflow: hidden; }
              iframe { position: fixed; top: 0; left: 0; width: 100%; height: 100%; border: 0; }
            </style>
            </head><body>
            <iframe id="yt" src="$url" allow="autoplay; encrypted-media; fullscreen; picture-in-picture"
              allowfullscreen referrerpolicy="strict-origin-when-cross-origin"></iframe>
            <script>
              // Asks YouTube's player to play with sound for the first 30 seconds
              (function(){
                var f = document.getElementById('yt'), n = 0;
                function send(func, args){
                  f.contentWindow.postMessage(JSON.stringify({event: 'command', func: func, args: args || []}), '*');
                }
                var t = setInterval(function(){
                  n++;
                  f.contentWindow.postMessage(JSON.stringify({event: 'listening', id: 'yt'}), '*');
                  send('unMute');
                  send('setVolume', [100]);
                  if (n >= 30) clearInterval(t);
                }, 1000);
              })();
            </script>
            </body></html>
        """.trimIndent()
        web.loadDataWithBaseURL("$origin/", html, "text/html", "utf-8", null)
    }

    // Runs the fill script: "true" fills, "false" restores the page, "null" switches
    private fun runFill(arg: String, done: ((String) -> Unit)?) {
        web.evaluateJavascript(FILL_JS.replace("__ARG__", arg)) { result ->
            done?.invoke(result?.trim('"') ?: "")
        }
    }

    private fun toggleFill() {
        runFill("null") { state ->
            when (state) {
                "on" -> {
                    fillWanted = true
                    showHint(getString(R.string.web_full), 2500)
                }
                "off" -> {
                    fillWanted = false
                    showHint(getString(R.string.web_page), 3500)
                }
                else -> showHint(getString(R.string.web_no_video), 5000)
            }
        }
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

    private fun showHint(text: String, millis: Long) {
        hint.text = text
        hint.visibility = View.VISIBLE
        handler.removeCallbacks(hideHint)
        handler.postDelayed(hideHint, millis)
    }

    private fun showPointer() {
        pointer.visibility = View.VISIBLE
        handler.removeCallbacks(hidePointer)
        handler.postDelayed(hidePointer, POINTER_IDLE_MS)
    }

    // The view under the pointer: the fullscreen player when shown, otherwise the page
    private fun target(): View = if (customView != null) fullscreen else web

    private fun movePointer(keyCode: Int, repeat: Int) {
        val wasVisible = pointer.visibility == View.VISIBLE
        showPointer()
        if (!wasVisible) return
        val step = STEP_DP * resources.displayMetrics.density * min(1f + repeat * 0.35f, 6f)
        val (dx, dy) = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> Pair(-step, 0f)
            KeyEvent.KEYCODE_DPAD_RIGHT -> Pair(step, 0f)
            KeyEvent.KEYCODE_DPAD_UP -> Pair(0f, -step)
            else -> Pair(0f, step)
        }
        val (overX, overY) = pointer.moveBy(dx, dy)
        if (overX != 0f || overY != 0f) scroll(overX, overY)
        sendMouse(MotionEvent.ACTION_HOVER_MOVE, 0f, 0f)
    }

    // Scrolls like a mouse wheel at the pointer, so boxes inside the page scroll too
    private fun scroll(dx: Float, dy: Float) {
        val handled = sendMouse(MotionEvent.ACTION_SCROLL, sign(dx), -sign(dy))
        if (!handled && customView == null) web.scrollBy(dx.toInt(), dy.toInt())
    }

    private fun sendMouse(action: Int, hScroll: Float, vScroll: Float): Boolean {
        val props = MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_MOUSE }
        val coords = MotionEvent.PointerCoords().apply {
            x = pointer.pointerX
            y = pointer.pointerY
            if (action == MotionEvent.ACTION_SCROLL) {
                setAxisValue(MotionEvent.AXIS_HSCROLL, hScroll)
                setAxisValue(MotionEvent.AXIS_VSCROLL, vScroll)
            }
        }
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(
            now, now, action, 1, arrayOf(props), arrayOf(coords),
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0,
        )
        val handled = target().dispatchGenericMotionEvent(event)
        event.recycle()
        return handled
    }

    // Taps the page where the pointer is, as a finger would
    private fun tap() {
        handler.removeCallbacks(hidePointer)
        handler.postDelayed(hidePointer, POINTER_IDLE_MS)
        val x = pointer.pointerX
        val y = pointer.pointerY
        val view = target()
        val start = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(start, start, MotionEvent.ACTION_DOWN, x, y, 0)
        down.source = InputDevice.SOURCE_TOUCHSCREEN
        view.dispatchTouchEvent(down)
        down.recycle()
        val up = MotionEvent.obtain(start, start + 60, MotionEvent.ACTION_UP, x, y, 0)
        up.source = InputDevice.SOURCE_TOUCHSCREEN
        view.dispatchTouchEvent(up)
        up.recycle()
    }

    private fun onOk() {
        when {
            pageError -> Launcher.choose(this, channel) { finish() }
            pointer.visibility == View.VISIBLE -> tap()
            source?.type == SourceType.YOUTUBE || customView != null -> showPointer()
            else -> toggleFill()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!::channel.isInitialized) return super.dispatchKeyEvent(event)
        val down = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (down) movePointer(event.keyCode, event.repeatCount)
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (down) {
                    if (event.repeatCount == 0) {
                        okLongPress = false
                    } else if (!okLongPress && event.eventTime - event.downTime >= LONG_PRESS_MS) {
                        okLongPress = true
                        Launcher.choose(this, channel) { finish() }
                    }
                } else if (event.action == KeyEvent.ACTION_UP && !okLongPress) {
                    onOk()
                }
                return true
            }
            KeyEvent.KEYCODE_MENU -> {
                if (down) Launcher.choose(this, channel) { finish() }
                return true
            }
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                if (down) {
                    val step = if (event.keyCode == KeyEvent.KEYCODE_CHANNEL_UP) -1 else 1
                    Launcher.neighbor(channel, step)?.let {
                        Launcher.open(this, it)
                        finish()
                    }
                }
                return true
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
        handler.removeCallbacksAndMessages(null)
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }

    companion object {
        private const val POINTER_IDLE_MS = 6000L
        private const val LONG_PRESS_MS = 700L
        private const val STEP_DP = 10f

        // Presses the page's own button for this channel, for pages that show several channels;
        // the last match wins because channel lists sit below the player; a check page in front is waited out
        private val SELECT_JS = """
            (function(text){
              if (window.__ktvSelect) return;
              window.__ktvSelect = true;
              var want = text.trim().toLowerCase(), n = 0;
              // Pressed once per player; a page that reloads after the press isn't pressed again
              try { if (sessionStorage.getItem('ktv-select') === want) return; } catch (e) {}
              function clickable(e){
                for (var p = e; p && p !== document.body; p = p.parentElement) {
                  var t = p.tagName;
                  if (t === 'A' || t === 'BUTTON' || p.getAttribute('role') === 'button' ||
                      p.hasAttribute('onclick') || window.getComputedStyle(p).cursor === 'pointer') return p;
                }
                return null;
              }
              var timer = setInterval(function(){
                n++;
                var found = [], all = document.body ? document.body.getElementsByTagName('*') : [];
                for (var i = 0; i < all.length; i++) {
                  var own = '';
                  for (var c = all[i].firstChild; c; c = c.nextSibling) if (c.nodeType === 3) own += c.nodeValue;
                  if (own.trim().toLowerCase() === want) { var k = clickable(all[i]); if (k) found.push(k); }
                }
                if (found.length) {
                  clearInterval(timer);
                  try { sessionStorage.setItem('ktv-select', want); } catch (e) {}
                  found[found.length - 1].click();
                }
                else if (n >= 25) clearInterval(timer);
              }, 1000);
            })(__TEXT__);
        """.trimIndent()

        // Turns the sound on for the page's videos during the first 40 seconds,
        // because many players start muted
        private val SOUND_JS = """
            (function(){
              if (window.__ktvSound) return;
              window.__ktvSound = true;
              var n = 0;
              var t = setInterval(function(){
                n++;
                var vs = document.querySelectorAll('video');
                for (var i = 0; i < vs.length; i++) {
                  var v = vs[i];
                  if (v.muted || v.volume < 1) {
                    try { v.muted = false; v.volume = 1; v.removeAttribute('muted'); } catch (e) {}
                    if (v.paused) { try { var p = v.play(); if (p && p.catch) p.catch(function(){}); } catch (e) {} }
                  }
                }
                if (n >= 40) clearInterval(t);
              }, 1000);
            })();
        """.trimIndent()

        // Makes the page's biggest video (or player frame) fill the screen and starts it;
        // keeps retrying for 40 seconds because players often load late
        private val FILL_JS = """
            (function(on){
              var w = window;
              if (!w.__ktv) {
                var k = w.__ktv = { on: false, el: null, timer: null, tries: 0 };
                k.clear = function(){
                  var s = document.getElementById('ktv-fill-style');
                  if (s) s.parentNode.removeChild(s);
                  var a = document.querySelectorAll('[data-ktv-fill],[data-ktv-path]');
                  for (var i = 0; i < a.length; i++) { a[i].removeAttribute('data-ktv-fill'); a[i].removeAttribute('data-ktv-path'); }
                  k.el = null;
                };
                k.area = function(e){ var r = e.getBoundingClientRect(); return r.width * r.height; };
                k.pick = function(){
                  var best = null, top = 0, i, a;
                  var vs = document.querySelectorAll('video');
                  for (i = 0; i < vs.length; i++) { a = k.area(vs[i]); if (a > top) { top = a; best = vs[i]; } }
                  if (best) return best;
                  var fs = document.querySelectorAll('iframe');
                  for (i = 0; i < fs.length; i++) { a = k.area(fs[i]); if (a > top && a >= 40000) { top = a; best = fs[i]; } }
                  return best;
                };
                k.apply = function(){
                  if (!k.on) return false;
                  if (k.el && k.el.isConnected) return true;
                  k.clear();
                  var el = k.pick();
                  if (!el) return false;
                  k.el = el;
                  el.setAttribute('data-ktv-fill', '1');
                  for (var p = el.parentElement; p; p = p.parentElement) p.setAttribute('data-ktv-path', '1');
                  var s = document.createElement('style');
                  s.id = 'ktv-fill-style';
                  s.textContent =
                    'html,body{overflow:hidden!important;background:#000!important}' +
                    'body *{visibility:hidden!important}' +
                    '[data-ktv-fill],[data-ktv-fill] *{visibility:visible!important}' +
                    '[data-ktv-path]{transform:none!important;filter:none!important;backdrop-filter:none!important;' +
                      'contain:none!important;perspective:none!important;will-change:auto!important}' +
                    '[data-ktv-fill]{position:fixed!important;top:0!important;left:0!important;right:auto!important;' +
                      'bottom:auto!important;width:100vw!important;height:100vh!important;max-width:none!important;' +
                      'max-height:none!important;min-width:0!important;min-height:0!important;margin:0!important;' +
                      'padding:0!important;border:0!important;transform:none!important;z-index:2147483647!important;' +
                      'background:#000!important;object-fit:contain!important}';
                  (document.head || document.documentElement).appendChild(s);
                  if (el.tagName === 'VIDEO') {
                    try { var pr = el.play(); if (pr && pr.catch) pr.catch(function(){}); } catch (e) {}
                  }
                  return true;
                };
              }
              var k = w.__ktv;
              if (on === null) on = !(k.on && k.el && k.el.isConnected);
              k.on = on;
              clearInterval(k.timer);
              if (!on) { k.clear(); return 'off'; }
              k.tries = 0;
              var found = k.apply();
              k.timer = setInterval(function(){ k.tries++; k.apply(); if (k.tries >= 40) clearInterval(k.timer); }, 1000);
              return found ? 'on' : 'none';
            })(__ARG__);
        """.trimIndent()
    }
}
