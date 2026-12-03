package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.VideoModel
import com.example.ui.util.LocalIsTvDevice
import com.example.ui.util.tvFocusHighlight
import com.example.viewmodel.YouTubeViewModel

private class YouTubePlayerBridge(
    private val onErrorCallback: (Int) -> Unit,
    private val onEndedCallback: () -> Unit
) {
    @JavascriptInterface
    fun onEmbedError(errorCode: Int) {
        onErrorCallback(errorCode)
    }

    @JavascriptInterface
    fun onVideoEnded() {
        onEndedCallback()
    }
}

private val SAFE_VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")

private fun sanitizeVideoId(rawId: String): String {
    val trimmed = rawId.trim()
    return if (SAFE_VIDEO_ID_REGEX.matches(trimmed)) trimmed else ""
}

private fun isAllowedWebViewUrl(urlString: String): Boolean {
    if (urlString == "about:blank") return true
    return try {
        val uri = Uri.parse(urlString)
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase() ?: return false
        if (scheme != "https") return false
        host == "youtube.com" ||
            host.endsWith(".youtube.com") ||
            host == "youtube-nocookie.com" ||
            host.endsWith(".youtube-nocookie.com") ||
            host == "youtu.be" ||
            host == "googlevideo.com" ||
            host.endsWith(".googlevideo.com") ||
            host == "ytimg.com" ||
            host.endsWith(".ytimg.com") ||
            host == "accounts.google.com" ||
            host == "gstatic.com" ||
            host.endsWith(".gstatic.com")
    } catch (_: Exception) {
        false
    }
}

private fun buildYouTubeEmbedHtml(videoId: String, appOrigin: String): String {
    val safeVideoId = sanitizeVideoId(videoId)
    val safeOrigin = Uri.encode(appOrigin).takeIf { appOrigin.startsWith("https://") }
        ?.let { appOrigin }
        ?: "https://localhost"
    return """
        <!DOCTYPE html>
        <html>
        <head>
        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
        <style>
            html, body { margin: 0; padding: 0; width: 100%; height: 100%; background-color: #000; overflow: hidden; }
            #player { position: absolute; top: 0; left: 0; width: 100%; height: 100%; border: 0; }
        </style>
        </head>
        <body>
            <div id="player"></div>
            <script src="https://www.youtube.com/iframe_api"></script>
            <script>
                var player;
                var fallbackTriggered = false;
                var endedNotified = false;
                var initialUnmuteApplied = false;
                function triggerFallback(code) {
                    if (fallbackTriggered) return;
                    fallbackTriggered = true;
                    if (window.AndroidBridge && window.AndroidBridge.onEmbedError) {
                        window.AndroidBridge.onEmbedError(code);
                    }
                }
                function ensureUnmuted(target) {
                    try {
                        if (target && typeof target.unMute === 'function') {
                            target.unMute();
                        }
                        if (target && typeof target.setVolume === 'function') {
                            target.setVolume(100);
                        }
                    } catch (e) {}
                }
                function togglePlayPause() {
                    if (player && typeof player.getPlayerState === 'function') {
                        var state = player.getPlayerState();
                        if (state === 1) { player.pauseVideo(); } else { player.playVideo(); }
                    } else {
                        var v = document.querySelector('video');
                        if (v) { if (v.paused) v.play(); else v.pause(); }
                    }
                }
                function onYouTubeIframeAPIReady() {
                    player = new YT.Player('player', {
                        host: 'https://www.youtube-nocookie.com',
                        videoId: '$safeVideoId',
                        playerVars: {
                            'autoplay': 1,
                            'mute': 0,
                            'playsinline': 1,
                            'rel': 0,
                            'modestbranding': 1,
                            'fs': 1,
                            'origin': '$safeOrigin'
                        },
                        events: {
                            'onReady': function(event) {
                                ensureUnmuted(event.target);
                                event.target.playVideo();
                            },
                            'onStateChange': function(event) {
                                if (event.data === 1 && !initialUnmuteApplied) {
                                    initialUnmuteApplied = true;
                                    try {
                                        if (typeof event.target.isMuted === 'function' && event.target.isMuted()) {
                                            event.target.unMute();
                                        }
                                        if (typeof event.target.getVolume === 'function' && event.target.getVolume() === 0) {
                                            event.target.setVolume(100);
                                        }
                                    } catch (e) {}
                                } else if (event.data === 0 && !endedNotified) {
                                    endedNotified = true;
                                    if (window.AndroidBridge && window.AndroidBridge.onVideoEnded) {
                                        window.AndroidBridge.onVideoEnded();
                                    }
                                }
                            },
                            'onError': function(event) {
                                if (event.data === 100 || event.data === 101 || event.data === 150 || event.data === 152 || event.data === 153) {
                                    triggerFallback(event.data);
                                }
                            }
                        }
                    });
                }
            </script>
        </body>
        </html>
    """.trimIndent()
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    video: VideoModel,
    viewModel: YouTubeViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isTv = LocalIsTvDevice.current
    val safeVideoId = remember(video.id) { sanitizeVideoId(video.id) }
    val likedVideos by viewModel.likedVideos.collectAsState()
    val watchLater by viewModel.watchLater.collectAsState()
    val upNextVideos by viewModel.upNextVideos.collectAsState()
    val autoPlayEnabled by viewModel.autoPlayEnabled.collectAsState()
    val currentAutoPlayEnabled by rememberUpdatedState(autoPlayEnabled)

    val isLiked = likedVideos.contains(video.id)
    val isSaved = watchLater.contains(video.id)

    var isDescriptionExpanded by remember { mutableStateOf(false) }
    var isSubscribed by remember { mutableStateOf(false) }
    var useWebPlayerMode by remember(video.id) { mutableStateOf(false) }
    var rendererCrashed by remember(video.id) { mutableStateOf(false) }
    var reloadNonce by remember(video.id) { mutableIntStateOf(0) }
    var isComposeFullscreen by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customFullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var activeWebView by remember { mutableStateOf<WebView?>(null) }

    fun togglePlaybackInWebView() {
        activeWebView?.evaluateJavascript(
            "if (typeof togglePlayPause === 'function') { togglePlayPause(); } else { var v = document.querySelector('video'); if (v) { v.muted = false; if (v.paused) v.play(); else v.pause(); } }",
            null
        )
    }

    BackHandler(enabled = customFullscreenView != null || isComposeFullscreen) {
        if (customFullscreenView != null) {
            customFullscreenCallback?.onCustomViewHidden()
            customFullscreenView = null
            customFullscreenCallback = null
        } else {
            isComposeFullscreen = false
        }
    }

    val playerViewportContent = remember(video.id, reloadNonce) {
        movableContentOf {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (rendererCrashed) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Pemutar WebView mengalami gangguan grafis pada perangkat ini.",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = {
                                    rendererCrashed = false
                                    reloadNonce++
                                },
                                modifier = Modifier.tvFocusHighlight(shape = RoundedCornerShape(24.dp))
                            ) {
                                Icon(imageVector = Icons.Default.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Muat Ulang")
                            }
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=${video.id}"))
                                    context.startActivity(intent)
                                },
                                modifier = Modifier.tvFocusHighlight(shape = RoundedCornerShape(24.dp))
                            ) {
                                Text("Buka di YouTube")
                            }
                        }
                    }
                } else {
                    key(video.id, reloadNonce) {
                        var webViewRef by remember { mutableStateOf<WebView?>(null) }
                        var loadedMode by remember { mutableStateOf<Boolean?>(null) }

                        DisposableEffect(video.id, reloadNonce) {
                            onDispose {
                                webViewRef?.let { wv ->
                                    wv.stopLoading()
                                    wv.onPause()
                                    wv.removeJavascriptInterface("AndroidBridge")
                                    wv.webChromeClient = null
                                    wv.loadUrl("about:blank")
                                    (wv.parent as? ViewGroup)?.removeView(wv)
                                    wv.destroy()
                                }
                                if (activeWebView === webViewRef) {
                                    activeWebView = null
                                }
                                webViewRef = null
                            }
                        }

                        AndroidView(
                            factory = { ctx ->
                                val appOrigin = "https://${ctx.packageName}"
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                                    }
                                    val isEmulator = Build.HARDWARE.contains("ranchu", ignoreCase = true) ||
                                        Build.HARDWARE.contains("goldfish", ignoreCase = true) ||
                                        Build.FINGERPRINT.contains("generic", ignoreCase = true) ||
                                        Build.PRODUCT.contains("sdk", ignoreCase = true)
                                    if (isEmulator) {
                                        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                                    }
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.loadWithOverviewMode = true
                                    settings.useWideViewPort = true
                                    settings.mediaPlaybackRequiresUserGesture = false
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    @Suppress("DEPRECATION")
                                    settings.allowFileAccessFromFileURLs = false
                                    @Suppress("DEPRECATION")
                                    settings.allowUniversalAccessFromFileURLs = false
                                    @Suppress("DEPRECATION")
                                    settings.setGeolocationEnabled(false)
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        settings.safeBrowsingEnabled = true
                                    }
                                    settings.userAgentString = settings.userAgentString
                                        .replace("; wv", "")
                                        .replace("Version/4.0 ", "")

                                    val cookieManager = CookieManager.getInstance()
                                    cookieManager.setAcceptCookie(true)
                                    cookieManager.setAcceptThirdPartyCookies(this, true)

                                    addJavascriptInterface(
                                        YouTubePlayerBridge(
                                            onErrorCallback = { _ ->
                                                Handler(Looper.getMainLooper()).post {
                                                    if (!useWebPlayerMode) {
                                                        useWebPlayerMode = true
                                                    }
                                                }
                                            },
                                            onEndedCallback = {
                                                Handler(Looper.getMainLooper()).post {
                                                    if (currentAutoPlayEnabled) {
                                                        viewModel.playNextVideo()
                                                    }
                                                }
                                            }
                                        ),
                                        "AndroidBridge"
                                    )

                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val url = request?.url?.toString().orEmpty()
                                            return !isAllowedWebViewUrl(url)
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            super.onPageFinished(view, url)
                                            if (useWebPlayerMode) {
                                                view?.evaluateJavascript(
                                                    "(function(){var v=document.querySelector('video');if(v){v.muted=false;if(v.volume===0)v.volume=1.0;}})();",
                                                    null
                                                )
                                            }
                                        }

                                        override fun onRenderProcessGone(
                                            view: WebView?,
                                            detail: RenderProcessGoneDetail?
                                        ): Boolean {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                Handler(Looper.getMainLooper()).post {
                                                    rendererCrashed = true
                                                }
                                                return true
                                            }
                                            return super.onRenderProcessGone(view, detail)
                                        }
                                    }

                                    webChromeClient = object : WebChromeClient() {
                                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                            customFullscreenView = view
                                            customFullscreenCallback = callback
                                        }

                                        override fun onHideCustomView() {
                                            customFullscreenCallback?.onCustomViewHidden()
                                            customFullscreenView = null
                                            customFullscreenCallback = null
                                        }
                                    }

                                    webViewRef = this
                                    activeWebView = this
                                    loadedMode = useWebPlayerMode
                                    if (safeVideoId.isNotEmpty()) {
                                        if (useWebPlayerMode) {
                                            loadUrl("https://m.youtube.com/watch?v=$safeVideoId")
                                        } else {
                                            loadDataWithBaseURL(
                                                appOrigin,
                                                buildYouTubeEmbedHtml(safeVideoId, appOrigin),
                                                "text/html",
                                                "UTF-8",
                                                null
                                            )
                                        }
                                    }
                                }
                            },
                            update = { webView ->
                                activeWebView = webView
                                if (loadedMode != useWebPlayerMode && safeVideoId.isNotEmpty()) {
                                    loadedMode = useWebPlayerMode
                                    val appOrigin = "https://${webView.context.packageName}"
                                    webView.stopLoading()
                                    if (useWebPlayerMode) {
                                        webView.loadUrl("https://m.youtube.com/watch?v=$safeVideoId")
                                    } else {
                                        webView.loadDataWithBaseURL(
                                            appOrigin,
                                            buildYouTubeEmbedHtml(safeVideoId, appOrigin),
                                            "text/html",
                                            "UTF-8",
                                            null
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyUp) {
                    when (keyEvent.key) {
                        Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> {
                            togglePlaybackInWebView()
                            true
                        }
                        Key.MediaNext -> {
                            viewModel.playNextVideo()
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
    ) {
        Scaffold(
            topBar = {
                if (!isComposeFullscreen) {
                    TopAppBar(
                        title = {
                            Text(
                                text = video.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 16.sp
                            )
                        },
                        navigationIcon = {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.tvFocusHighlight(shape = CircleShape, scaleOnFocus = 1.08f)
                            ) {
                                Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        },
                        actions = {
                            if (upNextVideos.isNotEmpty()) {
                                IconButton(
                                    onClick = { viewModel.playNextVideo() },
                                    modifier = Modifier
                                        .tvFocusHighlight(shape = CircleShape, scaleOnFocus = 1.08f)
                                        .testTag("next_video_topbar_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SkipNext,
                                        contentDescription = "Video Selanjutnya"
                                    )
                                }
                            }
                            IconButton(
                                onClick = { isComposeFullscreen = true },
                                modifier = Modifier
                                    .tvFocusHighlight(shape = CircleShape, scaleOnFocus = 1.08f)
                                    .testTag("fullscreen_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Fullscreen,
                                    contentDescription = "Layar Penuh"
                                )
                            }
                            IconButton(
                                onClick = {
                                    rendererCrashed = false
                                    useWebPlayerMode = !useWebPlayerMode
                                },
                                modifier = Modifier.tvFocusHighlight(shape = CircleShape, scaleOnFocus = 1.08f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayCircle,
                                    contentDescription = "Ganti Mode Pemutar"
                                )
                            }
                            IconButton(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=${video.id}"))
                                    context.startActivity(intent)
                                },
                                modifier = Modifier.tvFocusHighlight(shape = CircleShape, scaleOnFocus = 1.08f)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open in YouTube"
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                }
            }
        ) { paddingValues ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                val useSideBySide = !isComposeFullscreen && (isTv || maxWidth >= 720.dp)

                if (isComposeFullscreen) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        playerViewportContent()
                        IconButton(
                            onClick = { isComposeFullscreen = false },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(16.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.6f))
                                .tvFocusHighlight(shape = CircleShape, scaleOnFocus = 1.08f)
                                .testTag("exit_fullscreen_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FullscreenExit,
                                contentDescription = "Keluar Layar Penuh",
                                tint = Color.White
                            )
                        }
                    }
                } else if (useSideBySide) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                horizontal = if (isTv) 24.dp else 16.dp,
                                vertical = if (isTv) 16.dp else 12.dp
                            ),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(0.62f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black)
                            ) {
                                playerViewportContent()
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalButton(
                                    onClick = { togglePlaybackInWebView() },
                                    modifier = Modifier.tvFocusHighlight(shape = RoundedCornerShape(24.dp))
                                ) {
                                    Icon(imageVector = Icons.Default.PlayArrow, contentDescription = "Play/Pause")
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Play / Pause")
                                }
                                if (upNextVideos.isNotEmpty()) {
                                    FilledTonalButton(
                                        onClick = { viewModel.playNextVideo() },
                                        modifier = Modifier.tvFocusHighlight(shape = RoundedCornerShape(24.dp))
                                    ) {
                                        Icon(imageVector = Icons.Default.SkipNext, contentDescription = "Selanjutnya")
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Selanjutnya")
                                    }
                                }
                                FilledTonalButton(
                                    onClick = { isComposeFullscreen = true },
                                    modifier = Modifier.tvFocusHighlight(shape = RoundedCornerShape(24.dp))
                                ) {
                                    Icon(imageVector = Icons.Default.Fullscreen, contentDescription = "Layar Penuh")
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Layar Penuh")
                                }
                                OutlinedButton(
                                    onClick = {
                                        rendererCrashed = false
                                        useWebPlayerMode = !useWebPlayerMode
                                    },
                                    modifier = Modifier.tvFocusHighlight(shape = RoundedCornerShape(24.dp))
                                ) {
                                    Text(if (useWebPlayerMode) "Mode: Web" else "Mode: Embed")
                                }
                            }
                        }

                        PlayerDetailsList(
                            video = video,
                            upNextVideos = upNextVideos,
                            autoPlayEnabled = autoPlayEnabled,
                            isLiked = isLiked,
                            isSaved = isSaved,
                            isSubscribed = isSubscribed,
                            isDescriptionExpanded = isDescriptionExpanded,
                            useWebPlayerMode = useWebPlayerMode,
                            onToggleMode = {
                                rendererCrashed = false
                                useWebPlayerMode = !useWebPlayerMode
                            },
                            onToggleAutoPlay = { viewModel.toggleAutoPlay() },
                            onSelectNextVideo = { nextVideo -> viewModel.selectVideo(nextVideo) },
                            onToggleSubscribe = { isSubscribed = !isSubscribed },
                            onToggleLike = { viewModel.toggleLike(video.id) },
                            onToggleSave = { viewModel.toggleWatchLater(video.id) },
                            onToggleDescription = { isDescriptionExpanded = !isDescriptionExpanded },
                            onShare = {
                                val sendIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, "${video.title}\nhttps://youtu.be/${video.id}")
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Video"))
                            },
                            modifier = Modifier
                                .weight(0.38f)
                                .fillMaxHeight()
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp)
                                .background(Color.Black)
                        ) {
                            playerViewportContent()
                        }

                        PlayerDetailsList(
                            video = video,
                            upNextVideos = upNextVideos,
                            autoPlayEnabled = autoPlayEnabled,
                            isLiked = isLiked,
                            isSaved = isSaved,
                            isSubscribed = isSubscribed,
                            isDescriptionExpanded = isDescriptionExpanded,
                            useWebPlayerMode = useWebPlayerMode,
                            onToggleMode = {
                                rendererCrashed = false
                                useWebPlayerMode = !useWebPlayerMode
                            },
                            onToggleAutoPlay = { viewModel.toggleAutoPlay() },
                            onSelectNextVideo = { nextVideo -> viewModel.selectVideo(nextVideo) },
                            onToggleSubscribe = { isSubscribed = !isSubscribed },
                            onToggleLike = { viewModel.toggleLike(video.id) },
                            onToggleSave = { viewModel.toggleWatchLater(video.id) },
                            onToggleDescription = { isDescriptionExpanded = !isDescriptionExpanded },
                            onShare = {
                                val sendIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, "${video.title}\nhttps://youtu.be/${video.id}")
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Video"))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            }
        }

        customFullscreenView?.let { fsView ->
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(android.graphics.Color.BLACK)
                        (fsView.parent as? ViewGroup)?.removeView(fsView)
                        addView(fsView)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            )
        }
    }
}

@Composable
private fun PlayerDetailsList(
    video: VideoModel,
    upNextVideos: List<VideoModel>,
    autoPlayEnabled: Boolean,
    isLiked: Boolean,
    isSaved: Boolean,
    isSubscribed: Boolean,
    isDescriptionExpanded: Boolean,
    useWebPlayerMode: Boolean,
    onToggleMode: () -> Unit,
    onToggleAutoPlay: () -> Unit,
    onSelectNextVideo: (VideoModel) -> Unit,
    onToggleSubscribe: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleSave: () -> Unit,
    onToggleDescription: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp)
    ) {
        item {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${video.viewCount} • ${video.publishedAt.take(10)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                TextButton(
                    onClick = onToggleMode,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.tvFocusHighlight(shape = RoundedCornerShape(16.dp))
                ) {
                    Text(
                        text = if (useWebPlayerMode) "Mode: Web Player" else "Mode: Embed",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = video.channelTitle.take(1).uppercase(),
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column {
                        Text(
                            text = video.channelTitle,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "YouTube Channel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                Button(
                    onClick = onToggleSubscribe,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSubscribed) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.onBackground,
                        contentColor = if (isSubscribed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.background
                    ),
                    modifier = Modifier.tvFocusHighlight(shape = RoundedCornerShape(24.dp))
                ) {
                    Text(if (isSubscribed) "Subscribed" else "Subscribe")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                FilledTonalButton(
                    onClick = onToggleLike,
                    modifier = Modifier
                        .tvFocusHighlight(shape = RoundedCornerShape(24.dp))
                        .testTag("like_button")
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (isLiked) MaterialTheme.colorScheme.primary else LocalContentColor.current
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(video.likeCount)
                }

                FilledTonalButton(
                    onClick = onToggleSave,
                    modifier = Modifier
                        .tvFocusHighlight(shape = RoundedCornerShape(24.dp))
                        .testTag("save_button")
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                        contentDescription = "Save"
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isSaved) "Saved" else "Save")
                }

                FilledTonalButton(
                    onClick = onShare,
                    modifier = Modifier.tvFocusHighlight(shape = RoundedCornerShape(24.dp))
                ) {
                    Icon(imageVector = Icons.Default.Share, contentDescription = "Share")
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }

        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .tvFocusHighlight(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.01f)
                    .clickable(onClick = onToggleDescription),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp)
                ) {
                    Text(
                        text = video.description.ifEmpty { "No description provided." },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = if (isDescriptionExpanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isDescriptionExpanded) "Show less" else "...more",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Video Selanjutnya",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Putar Otomatis",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Switch(
                        checked = autoPlayEnabled,
                        onCheckedChange = { onToggleAutoPlay() },
                        modifier = Modifier
                            .tvFocusHighlight(shape = RoundedCornerShape(16.dp))
                            .testTag("autoplay_switch")
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        items(upNextVideos, key = { it.id }) { nextVideo ->
            UpNextVideoItem(
                video = nextVideo,
                onClick = { onSelectNextVideo(nextVideo) }
            )
        }
    }
}

@Composable
private fun UpNextVideoItem(
    video: VideoModel,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .tvFocusHighlight(shape = RoundedCornerShape(10.dp), scaleOnFocus = 1.02f)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp)
            .testTag("up_next_${video.id}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(128.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black)
        ) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = video.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            if (video.duration.isNotBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                ) {
                    Text(
                        text = video.duration,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${video.channelTitle} • ${video.viewCount}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
