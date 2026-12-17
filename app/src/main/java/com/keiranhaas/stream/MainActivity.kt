package com.keiranhaas.stream

import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.ContextThemeWrapper
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastButtonFactory
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener

class MainActivity : FragmentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private var videoFullscreen = false
    private var inPip by mutableStateOf(false)

    private var videoUrl: String? = null
    private var castControl: ((Boolean) -> Unit)? = null

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) {}
        override fun onSessionStarted(session: CastSession, sessionId: String) = onCastConnected()
        override fun onSessionStartFailed(session: CastSession, error: Int) {}
        override fun onSessionEnding(session: CastSession) {}
        override fun onSessionEnded(session: CastSession, error: Int) = onCastDisconnected()
        override fun onSessionResuming(session: CastSession, sessionId: String) {}
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = onCastConnected()
        override fun onSessionResumeFailed(session: CastSession, error: Int) {}
        override fun onSessionSuspended(session: CastSession, reason: Int) = onCastDisconnected()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try { CastContext.getSharedInstance(this) } catch (e: Exception) {}
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        setContent {
            StreamTheme {
                Root(
                    viewModel,
                    inPip,
                    ::enterPip,
                    ::setFullscreen,
                    ::onVideoChanged,
                    { fn -> castControl = fn }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        try {
            CastContext.getSharedInstance(this).sessionManager
                .addSessionManagerListener(sessionListener, CastSession::class.java)
        } catch (e: Exception) {}
    }

    override fun onStop() {
        try {
            CastContext.getSharedInstance(this).sessionManager
                .removeSessionManagerListener(sessionListener, CastSession::class.java)
        } catch (e: Exception) {}
        if (isInPictureInPictureMode) finishAndRemoveTask()
        super.onStop()
    }

    private fun onCastConnected() {
        castControl?.invoke(true)
        loadCurrentVideo()
    }

    private fun onCastDisconnected() {
        castControl?.invoke(false)
    }

    private fun onVideoChanged(url: String?) {
        videoUrl = url
        if (url == null) return
        val session = try {
            CastContext.getSharedInstance(this).sessionManager.currentCastSession
        } catch (e: Exception) {
            null
        }
        if (session != null) loadCurrentVideo()
    }

    private fun loadCurrentVideo() {
        val url = videoUrl ?: return
        val session = try {
            CastContext.getSharedInstance(this).sessionManager.currentCastSession
        } catch (e: Exception) {
            null
        } ?: return
        val contentType = when {
            url.contains(".m3u8") -> "application/x-mpegurl"
            url.contains(".mpd") -> "application/dash+xml"
            else -> "video/mp4"
        }
        val streamType = if (contentType == "video/mp4") {
            MediaInfo.STREAM_TYPE_BUFFERED
        } else {
            MediaInfo.STREAM_TYPE_LIVE
        }
        val metadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
            putString(MediaMetadata.KEY_TITLE, "Stream")
        }
        val mediaInfo = MediaInfo.Builder(url)
            .setStreamType(streamType)
            .setContentType(contentType)
            .setMetadata(metadata)
            .build()
        session.remoteMediaClient?.load(
            MediaLoadRequestData.Builder().setMediaInfo(mediaInfo).setAutoplay(true).build()
        )
    }

    private fun pipParams(autoEnter: Boolean): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(false)
        }
        return builder.build()
    }

    private fun enterPip() {
        if (!videoFullscreen) return
        enterPictureInPictureMode(pipParams(true))
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && videoFullscreen && !isInPictureInPictureMode) enterPip()
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    private fun setFullscreen(enabled: Boolean) {
        videoFullscreen = enabled
        if (Build.VERSION.SDK_INT >= 31) setPictureInPictureParams(pipParams(enabled))
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (enabled) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@Composable
private fun Root(
    viewModel: MainViewModel,
    inPip: Boolean,
    onPip: () -> Unit,
    onFullscreen: (Boolean) -> Unit,
    onVideoChanged: (String?) -> Unit,
    onCastControlReady: ((Boolean) -> Unit) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var fullscreen by remember { mutableStateOf(false) }
    var videoUrl by remember { mutableStateOf<String?>(null) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(if (fullscreen) Modifier else Modifier.safeDrawingPadding())
    ) {
        when (val s = state) {
            is UiState.Loading -> CenterColumn {
                CircularProgressIndicator()
                Spacer(Modifier.height(24.dp))
                Text(s.status, color = Color.White, textAlign = TextAlign.Center)
            }

            is UiState.Failed -> CenterColumn {
                Text(s.message, color = Color.White, textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                Button(onClick = viewModel::resolve) { Text("Retry") }
            }

            is UiState.Ready -> key(s.url) {
                LaunchedEffect(s.url) {
                    videoUrl = null
                    onVideoChanged(null)
                }
                StreamWebView(
                    startUrl = s.url,
                    adBlocker = viewModel.adBlocker,
                    onFullscreenChange = {
                        fullscreen = it
                        onFullscreen(it)
                    },
                    onMainFrameError = viewModel::onSiteError,
                    onVideoSrc = {
                        videoUrl = it
                        onVideoChanged(it)
                    },
                    onCastControlReady = onCastControlReady
                )
            }
        }

        if (videoUrl != null) {
            CastButton(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = if (fullscreen && !inPip) 56.dp else 12.dp)
            )
        }

        if (fullscreen && !inPip) {
            PipButton(
                onClick = onPip,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            )
        }
    }
}

@Composable
private fun CastButton(modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier.size(40.dp),
        factory = { ctx ->
            val themed = ContextThemeWrapper(ctx, R.style.Theme_Stream_Cast)
            MediaRouteButton(themed).apply {
                CastButtonFactory.setUpMediaRouteButton(themed, this)
            }
        }
    )
}

@Composable
private fun PipButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(40.dp)
            .background(Color(0x88000000), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(22.dp)) {
            drawRoundRect(
                color = Color.White,
                size = Size(size.width, size.height),
                cornerRadius = CornerRadius(3.dp.toPx()),
                style = Stroke(width = 2.dp.toPx())
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(size.width * 0.5f, size.height * 0.5f),
                size = Size(size.width * 0.38f, size.height * 0.3f),
                cornerRadius = CornerRadius(1.5.dp.toPx())
            )
        }
    }
}

@Composable
private fun CenterColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content
    )
}