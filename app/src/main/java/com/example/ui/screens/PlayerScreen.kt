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
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.data.CommentModel
import com.example.data.VideoModel
import com.example.viewmodel.YouTubeViewModel

private class YouTubePlayerBridge(
    private val onErrorCallback: (Int) -> Unit
) {
    @JavascriptInterface
    fun onEmbedError(errorCode: Int) {
        onErrorCallback(errorCode)
    }
}

private fun buildYouTubeEmbedHtml(videoId: String, appOrigin: String): String {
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
                function triggerFallback(code) {
                    if (fallbackTriggered) return;
                    fallbackTriggered = true;
                    if (window.AndroidBridge && window.AndroidBridge.onEmbedError) {
                        window.AndroidBridge.onEmbedError(code);
                    }
                }
                function onYouTubeIframeAPIReady() {
                    player = new YT.Player('player', {
                        host: 'https://www.youtube-nocookie.com',
                        videoId: '$videoId',
                        playerVars: {
                            'autoplay': 1,
                            'playsinline': 1,
                            'rel': 0,
                            'modestbranding': 1,
                            'fs': 1,
                            'origin': '$appOrigin'
                        },
                        events: {
                            'onReady': function(event) {
                                event.target.playVideo();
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
    val likedVideos by viewModel.likedVideos.collectAsState()
    val watchLater by viewModel.watchLater.collectAsState()
    val comments by viewModel.comments.collectAsState()

    val isLiked = likedVideos.contains(video.id)
    val isSaved = watchLater.contains(video.id)

    var isDescriptionExpanded by remember { mutableStateOf(false) }
    var isSubscribed by remember { mutableStateOf(false) }
    var useWebPlayerMode by remember(video.id) { mutableStateOf(false) }
    var rendererCrashed by remember(video.id) { mutableStateOf(false) }
    var reloadNonce by remember(video.id) { mutableIntStateOf(0) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customFullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    BackHandler(enabled = customFullscreenView != null) {
        customFullscreenCallback?.onCustomViewHidden()
        customFullscreenView = null
        customFullscreenCallback = null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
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
                        IconButton(onClick = onBack) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            rendererCrashed = false
                            useWebPlayerMode = !useWebPlayerMode
                        }) {
                            Icon(
                                imageVector = Icons.Default.PlayCircle,
                                contentDescription = "Ganti Mode Pemutar"
                            )
                        }
                        IconButton(onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=${video.id}"))
                            context.startActivity(intent)
                        }) {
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
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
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
                                Button(onClick = {
                                    rendererCrashed = false
                                    reloadNonce++
                                }) {
                                    Icon(imageVector = Icons.Default.Refresh, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Muat Ulang")
                                }
                                OutlinedButton(onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=${video.id}"))
                                    context.startActivity(intent)
                                }) {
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
                                        settings.allowContentAccess = true
                                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                        settings.userAgentString = settings.userAgentString
                                            .replace("; wv", "")
                                            .replace("Version/4.0 ", "")

                                        val cookieManager = CookieManager.getInstance()
                                        cookieManager.setAcceptCookie(true)
                                        cookieManager.setAcceptThirdPartyCookies(this, true)

                                        addJavascriptInterface(
                                            YouTubePlayerBridge { _ ->
                                                Handler(Looper.getMainLooper()).post {
                                                    if (!useWebPlayerMode) {
                                                        useWebPlayerMode = true
                                                    }
                                                }
                                            },
                                            "AndroidBridge"
                                        )

                                        webViewClient = object : WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                view: WebView?,
                                                request: WebResourceRequest?
                                            ): Boolean {
                                                val url = request?.url?.toString().orEmpty()
                                                if (url.startsWith("intent://") ||
                                                    url.startsWith("vnd.youtube:") ||
                                                    url.startsWith("market://")
                                                ) {
                                                    return true
                                                }
                                                return false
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
                                        loadedMode = useWebPlayerMode
                                        if (useWebPlayerMode) {
                                            loadUrl("https://m.youtube.com/watch?v=${video.id}")
                                        } else {
                                            loadDataWithBaseURL(
                                                appOrigin,
                                                buildYouTubeEmbedHtml(video.id, appOrigin),
                                                "text/html",
                                                "UTF-8",
                                                null
                                            )
                                        }
                                    }
                                },
                                update = { webView ->
                                    if (loadedMode != useWebPlayerMode) {
                                        loadedMode = useWebPlayerMode
                                        val appOrigin = "https://${webView.context.packageName}"
                                        webView.stopLoading()
                                        if (useWebPlayerMode) {
                                            webView.loadUrl("https://m.youtube.com/watch?v=${video.id}")
                                        } else {
                                            webView.loadDataWithBaseURL(
                                                appOrigin,
                                                buildYouTubeEmbedHtml(video.id, appOrigin),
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

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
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
                                onClick = {
                                    rendererCrashed = false
                                    useWebPlayerMode = !useWebPlayerMode
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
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
                                onClick = { isSubscribed = !isSubscribed },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSubscribed) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.onBackground,
                                    contentColor = if (isSubscribed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.background
                                )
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
                                onClick = { viewModel.toggleLike(video.id) },
                                modifier = Modifier.testTag("like_button")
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
                                onClick = { viewModel.toggleWatchLater(video.id) },
                                modifier = Modifier.testTag("save_button")
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                                    contentDescription = "Save"
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isSaved) "Saved" else "Save")
                            }

                            FilledTonalButton(onClick = {
                                val sendIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, "${video.title}\nhttps://youtu.be/${video.id}")
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Video"))
                            }) {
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
                                .clickable { isDescriptionExpanded = !isDescriptionExpanded },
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
                        Text(
                            text = "Comments (${comments.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    items(comments, key = { it.id }) { comment ->
                        CommentItemView(comment = comment)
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
fun CommentItemView(comment: CommentModel) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AsyncImage(
            model = comment.authorAvatarUrl,
            contentDescription = comment.authorName,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape),
            contentScale = ContentScale.Crop
        )
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = comment.authorName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = comment.publishedAt.take(10),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = comment.text,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
