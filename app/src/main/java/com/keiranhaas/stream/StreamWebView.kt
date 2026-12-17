package com.keiranhaas.stream

import android.annotation.SuppressLint
import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import android.os.SystemClock
import android.view.MotionEvent
import android.os.Handler
import android.os.Looper

private class VideoBridge(private val onFound: (String?) -> Unit) {
    private val handler = Handler(Looper.getMainLooper())

    @android.webkit.JavascriptInterface
    fun videoFound(url: String) {
        val u = url.ifBlank { null }
        handler.post { onFound(u) }
    }
}

private fun isManifestPath(path: String): Boolean = path.endsWith(".m3u8") || path.endsWith(".mpd")

private class WebHolder {
    var webView: WebView? = null
    var container: FrameLayout? = null
    var customView: View? = null
    var callback: WebChromeClient.CustomViewCallback? = null
    var onFullscreen: (Boolean) -> Unit = {}
    var onError: () -> Unit = {}
    var lastManifest: String? = null

    var touchX = 0f
    var touchY = 0f
    var touchTime = 0L
    var handledTouch = 0L

    fun replay() {
        val web = webView ?: return
        val t = touchTime
        if (t == 0L || t == handledTouch || SystemClock.uptimeMillis() - t > 1500) return
        handledTouch = t
        val x = touchX
        val y = touchY
        web.postDelayed({
            web.evaluateJavascript("window.__streamReplay&&window.__streamReplay($x,$y)", null)
        }, 120)
    }

    fun enter(view: View, cb: WebChromeClient.CustomViewCallback) {
        if (customView != null) {
            cb.onCustomViewHidden()
            return
        }
        customView = view
        callback = cb
        container?.apply {
            addView(
                view,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            visibility = View.VISIBLE
        }
        onFullscreen(true)
    }

    fun exit() {
        val view = customView ?: return
        (view.parent as? ViewGroup)?.removeView(view)
        container?.visibility = View.GONE
        val cb = callback
        customView = null
        callback = null
        cb?.onCustomViewHidden()
        onFullscreen(false)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun StreamWebView(
    startUrl: String,
    adBlocker: AdBlocker,
    onFullscreenChange: (Boolean) -> Unit,
    onMainFrameError: () -> Unit,
    onVideoSrc: (String?) -> Unit,
    onCastControlReady: ((Boolean) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val policy = remember(startUrl) { SitePolicy(startUrl) }
    val holder = remember { WebHolder() }
    var progress by remember { mutableIntStateOf(0) }

    SideEffect {
        holder.onFullscreen = onFullscreenChange
        holder.onError = onMainFrameError
    }

    LaunchedEffect(Unit) {
        onCastControlReady { active ->
            holder.webView?.post {
                holder.webView?.evaluateJavascript(
                    "window.__streamSetCasting&&window.__streamSetCasting(${if (active) "true" else "false"})",
                    null
                )
            }
        }
    }

    BackHandler {
        when {
            holder.customView != null -> holder.exit()
            holder.webView?.canGoBack() == true -> holder.webView?.goBack()
            else -> (context as? Activity)?.finish()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            holder.exit()
            holder.webView?.let {
                (it.parent as? ViewGroup)?.removeView(it)
                it.destroy()
            }
            holder.webView = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val web = WebView(ctx)
                val swipe = SwipeRefreshLayout(ctx).apply {
                    addView(
                        web,
                        ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                    setOnRefreshListener { web.reload() }
                }
                val full = FrameLayout(ctx).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    visibility = View.GONE
                }
                val root = FrameLayout(ctx).apply {
                    val lp = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    addView(swipe, lp)
                    addView(full, lp)
                }

                holder.webView = web
                holder.container = full

                web.setBackgroundColor(android.graphics.Color.BLACK)
                web.setOnTouchListener { _, event ->
                    if (event.actionMasked == MotionEvent.ACTION_UP) {
                        holder.touchX = event.x
                        holder.touchY = event.y
                        holder.touchTime = SystemClock.uptimeMillis()
                    }
                    false
                }
                web.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(true)
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    allowFileAccess = false
                    allowContentAccess = false
                    userAgentString = userAgentString.replace("; wv", "")
                }
                CookieManager.getInstance().setAcceptCookie(true)

                web.addJavascriptInterface(
                    AdBridge(adBlocker, policy) { web.post { holder.replay() } },
                    "StreamBridge"
                )
                web.addJavascriptInterface(VideoBridge(onVideoSrc), "CastBridge")

                if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    WebViewCompat.addDocumentStartJavaScript(web, AdScripts.GUARD, setOf("*"))
                }

                web.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest
                    ): Boolean {
                        if (!request.isForMainFrame) return false
                        val uri = request.url
                        val host = uri.host
                        val block = uri.scheme?.lowercase() != "https" ||
                                host == null || !policy.isAllowed(host)
                        if (block) view.post { holder.replay() }
                        return block
                    }

                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest
                    ): WebResourceResponse? {
                        if (request.isForMainFrame) return null
                        val host = request.url.host ?: return null
                        val sameSite = Hosts.root(host) == policy.siteRoot
                        val path = request.url.path.orEmpty().lowercase()
                        val block = if (sameSite) {
                            path in Config.BLOCKED_PATHS
                        } else {
                            !policy.isAllowed(host) &&
                                    adBlocker.shouldBlockRequest(request.url.toString(), host, true)
                        }
                        if (!sameSite) adBlocker.record(host, block)
                        if (!block && isManifestPath(path)) {
                            val full = request.url.toString()
                            if (full != holder.lastManifest) {
                                holder.lastManifest = full
                                view.post { onVideoSrc(full) }
                            }
                        }
                        if (block) {
                            return WebResourceResponse(
                                "text/plain",
                                "utf-8",
                                ByteArrayInputStream(ByteArray(0))
                            )
                        }
                        return null
                    }

                    override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                        view.evaluateJavascript(AdScripts.GUARD, null)
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        swipe.isRefreshing = false
                        view.evaluateJavascript(AdScripts.GUARD, null)
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError
                    ) {
                        if (request.isForMainFrame) {
                            swipe.isRefreshing = false
                            holder.onError()
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView,
                        detail: android.webkit.RenderProcessGoneDetail
                    ): Boolean {
                        holder.onError()
                        return true
                    }
                }

                web.webChromeClient = object : WebChromeClient() {
                    override fun onCreateWindow(
                        view: WebView,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: android.os.Message
                    ): Boolean {
                        holder.replay()
                        return false
                    }

                    override fun onProgressChanged(view: WebView, newProgress: Int) {
                        progress = newProgress
                    }

                    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                        holder.enter(view, callback)
                    }

                    override fun onHideCustomView() {
                        holder.exit()
                    }

                    override fun onJsAlert(
                        view: WebView,
                        url: String?,
                        message: String?,
                        result: JsResult
                    ): Boolean {
                        result.cancel()
                        return true
                    }

                    override fun onJsConfirm(
                        view: WebView,
                        url: String?,
                        message: String?,
                        result: JsResult
                    ): Boolean {
                        result.cancel()
                        return true
                    }

                    override fun onJsPrompt(
                        view: WebView,
                        url: String?,
                        message: String?,
                        defaultValue: String?,
                        result: JsPromptResult
                    ): Boolean {
                        result.cancel()
                        return true
                    }

                    override fun onJsBeforeUnload(
                        view: WebView,
                        url: String?,
                        message: String?,
                        result: JsResult
                    ): Boolean {
                        result.confirm()
                        return true
                    }
                }

                web.loadUrl(startUrl)
                root
            }
        )

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            )
        }
    }
}