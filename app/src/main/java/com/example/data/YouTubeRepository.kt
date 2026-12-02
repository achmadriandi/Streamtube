package com.example.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

class YouTubeRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val retrofit = Retrofit.Builder()
        .baseUrl("https://www.googleapis.com/")
        .client(client)
        .addConverterFactory(MoshiConverterFactory.create())
        .build()

    private val apiService = retrofit.create(YouTubeApiService::class.java)

    val fallbackVideos = listOf(
        VideoModel(
            id = "jfKfPfyJRdk",
            title = "Lofi Hip Hop Radio - Beats to Relax/Study to",
            description = "Welcome to the lofi hip hop radio stream - live study/relax/sleep beats. Enjoy your stay here!",
            thumbnailUrl = "https://img.youtube.com/vi/jfKfPfyJRdk/hqdefault.jpg",
            channelTitle = "Lofi Girl",
            publishedAt = "Live",
            viewCount = "25K watching",
            likeCount = "4.2M",
            duration = "LIVE"
        ),
        VideoModel(
            id = "9bZkp7q19f0",
            title = "PSY - GANGNAM STYLE(강남스타일) M/V",
            description = "Official music video for PSY - Gangnam Style. Over 5 billion views worldwide!",
            thumbnailUrl = "https://img.youtube.com/vi/9bZkp7q19f0/hqdefault.jpg",
            channelTitle = "officialpsy",
            publishedAt = "2012-07-15",
            viewCount = "5.1B views",
            likeCount = "28M",
            duration = "4:13"
        ),
        VideoModel(
            id = "kJQP7kiw5Fk",
            title = "Luis Fonsi - Despacito ft. Daddy Yankee",
            description = "Despacito is available on your favorite streaming platform.",
            thumbnailUrl = "https://img.youtube.com/vi/kJQP7kiw5Fk/hqdefault.jpg",
            channelTitle = "Luis Fonsi",
            publishedAt = "2017-01-12",
            viewCount = "8.4B views",
            likeCount = "52M",
            duration = "4:42"
        ),
        VideoModel(
            id = "jNQXAC9IVRw",
            title = "Me at the zoo",
            description = "The first ever video on YouTube, uploaded by co-founder Jawed Karim at the San Diego Zoo.",
            thumbnailUrl = "https://img.youtube.com/vi/jNQXAC9IVRw/hqdefault.jpg",
            channelTitle = "jawed",
            publishedAt = "2005-04-23",
            viewCount = "310M views",
            likeCount = "15M",
            duration = "0:19"
        ),
        VideoModel(
            id = "dQw4w9WgXcQ",
            title = "Rick Astley - Never Gonna Give You Up (Official Music Video)",
            description = "The official music video for 'Never Gonna Give You Up' by Rick Astley.",
            thumbnailUrl = "https://img.youtube.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            channelTitle = "Rick Astley",
            publishedAt = "2009-10-25",
            viewCount = "1.5B views",
            likeCount = "16M",
            duration = "3:33"
        )
    )

    private val fallbackComments = listOf(
        CommentModel(
            id = "c1",
            authorName = "Alex Developer",
            authorAvatarUrl = "https://picsum.photos/seed/alex/100",
            text = "Stream ini mantap sekali! Kualitas videonya jernih.",
            publishedAt = "2 hours ago",
            likes = 342
        ),
        CommentModel(
            id = "c2",
            authorName = "Sarah Connor",
            authorAvatarUrl = "https://picsum.photos/seed/sarah/100",
            text = "Sudah diputar berulang kali minggu ini, tetap asik.",
            publishedAt = "1 day ago",
            likes = 1205
        ),
        CommentModel(
            id = "c3",
            authorName = "TechEnthusiast",
            authorAvatarUrl = "https://picsum.photos/seed/tech/100",
            text = "Pemutar videonya responsif dan lancar.",
            publishedAt = "3 days ago",
            likes = 89
        )
    )

    suspend fun getTrendingVideos(apiKey: String): VideoFetchResult {
        if (apiKey.isNotBlank()) {
            try {
                val region = Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"
                val response = apiService.getMostPopularVideos(regionCode = region, apiKey = apiKey)
                val items = response.items.orEmpty()
                if (items.isNotEmpty()) {
                    return VideoFetchResult(videos = mapApiItemsToVideos(items))
                }
            } catch (e: Exception) {
                Log.e("YouTubeRepo", "API v3 trending error: ${e.message}", e)
                val liveFallback = browseTrendingInnerTube()
                if (liveFallback.isNotEmpty()) {
                    return VideoFetchResult(
                        videos = liveFallback,
                        errorMessage = "API Key YouTube bermasalah (${parseError(e)}). Menggunakan pencarian langsung."
                    )
                }
                return VideoFetchResult(
                    videos = fallbackVideos,
                    errorMessage = "Gagal memuat dari YouTube API (${parseError(e)})."
                )
            }
        }

        val liveTrending = browseTrendingInnerTube()
        if (liveTrending.isNotEmpty()) {
            return VideoFetchResult(videos = liveTrending)
        }

        val searchTrending = searchViaInnerTube("trending indonesia musik teknologi")
        if (searchTrending.isNotEmpty()) {
            return VideoFetchResult(videos = searchTrending)
        }

        return VideoFetchResult(
            videos = fallbackVideos,
            errorMessage = "Tidak dapat terhubung ke YouTube. Menampilkan daftar offline."
        )
    }

    suspend fun searchVideos(query: String, apiKey: String): VideoFetchResult {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty()) return VideoFetchResult(emptyList())

        if (apiKey.isNotBlank()) {
            try {
                val searchResp = apiService.searchVideos(query = trimmedQuery, apiKey = apiKey)
                val searchItems = searchResp.items.orEmpty()
                if (searchItems.isEmpty()) {
                    return VideoFetchResult(emptyList())
                }
                val videoIds = searchItems.mapNotNull { it.id?.videoId }.joinToString(",")
                if (videoIds.isEmpty()) {
                    return VideoFetchResult(emptyList())
                }
                val detailsResp = apiService.getVideoDetails(videoId = videoIds, apiKey = apiKey)
                val detailsItems = detailsResp.items.orEmpty()
                return VideoFetchResult(videos = mapApiItemsToVideos(detailsItems))
            } catch (e: Exception) {
                Log.e("YouTubeRepo", "API v3 search error: ${e.message}", e)
                val liveResults = searchLivePublic(trimmedQuery)
                if (liveResults.isNotEmpty()) {
                    return VideoFetchResult(
                        videos = liveResults,
                        errorMessage = "API Key bermasalah (${parseError(e)}), beralih ke pencarian langsung."
                    )
                }
                return VideoFetchResult(
                    videos = emptyList(),
                    errorMessage = "Gagal mencari video: ${parseError(e)}"
                )
            }
        }

        val liveResults = searchLivePublic(trimmedQuery)
        if (liveResults.isNotEmpty()) {
            return VideoFetchResult(videos = liveResults)
        }

        return VideoFetchResult(
            videos = emptyList(),
            errorMessage = "Gagal memuat hasil pencarian dari YouTube. Periksa koneksi internet Anda atau tambahkan YouTube Data API v3 Key di Settings."
        )
    }

    suspend fun getComments(videoId: String, apiKey: String): List<CommentModel> {
        val safeVideoId = sanitizeVideoId(videoId) ?: return fallbackComments
        if (apiKey.isBlank()) return fallbackComments
        return try {
            val resp = apiService.getCommentThreads(videoId = safeVideoId, apiKey = apiKey)
            val items = resp.items
            if (items.isNullOrEmpty()) return fallbackComments
            items.mapNotNull { thread ->
                val commentSnippet = thread.snippet?.topLevelComment?.snippet ?: return@mapNotNull null
                CommentModel(
                    id = "${commentSnippet.authorDisplayName}_${commentSnippet.textDisplay.hashCode()}",
                    authorName = commentSnippet.authorDisplayName ?: "Anonymous",
                    authorAvatarUrl = sanitizeHttpsUrl(commentSnippet.authorProfileImageUrl)
                        ?: "https://picsum.photos/seed/user/100",
                    text = commentSnippet.textDisplay ?: "",
                    publishedAt = commentSnippet.publishedAt ?: "Recently",
                    likes = commentSnippet.likeCount ?: 0
                )
            }
        } catch (e: Exception) {
            Log.e("YouTubeRepo", "Error fetching comments: ${e.javaClass.simpleName}")
            fallbackComments
        }
    }

    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        try {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val lang = Locale.getDefault().language.takeIf { it.isNotBlank() } ?: "id"
            val url = "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=$lang&q=$encoded"
            val request = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", USER_AGENT)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext emptyList()
                val outer = JSONArray(body)
                val suggestionsArray = outer.optJSONArray(1) ?: return@withContext emptyList()
                val list = mutableListOf<String>()
                for (i in 0 until suggestionsArray.length()) {
                    val item = suggestionsArray.optString(i).trim()
                    if (item.isNotEmpty()) list.add(item)
                }
                list
            }
        } catch (e: Exception) {
            Log.e("YouTubeRepo", "Error fetching search suggestions: ${e.message}", e)
            emptyList()
        }
    }

    private suspend fun searchLivePublic(query: String): List<VideoModel> {
        val innerTube = searchViaInnerTube(query)
        if (innerTube.isNotEmpty()) return innerTube
        return searchViaWebHtml(query)
    }

    private suspend fun searchViaInnerTube(query: String): List<VideoModel> = withContext(Dispatchers.IO) {
        try {
            val lang = Locale.getDefault().language.takeIf { it.isNotBlank() } ?: "id"
            val country = Locale.getDefault().country.takeIf { it.length == 2 } ?: "ID"

            val payload = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "WEB")
                        put("clientVersion", "2.20241126.01.00")
                        put("hl", lang)
                        put("gl", country)
                    })
                })
                put("query", query)
            }.toString()

            val request = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("User-Agent", USER_AGENT)
                .header("Content-Type", "application/json")
                .header("Origin", "https://www.youtube.com")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w("YouTubeRepo", "InnerTube search HTTP ${response.code}")
                    return@withContext emptyList()
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext emptyList()
                val root = JSONObject(body)
                parseVideoRenderersFromJson(root)
            }
        } catch (e: Exception) {
            Log.e("YouTubeRepo", "InnerTube search failed: ${e.message}", e)
            emptyList()
        }
    }

    private suspend fun browseTrendingInnerTube(): List<VideoModel> = withContext(Dispatchers.IO) {
        try {
            val lang = Locale.getDefault().language.takeIf { it.isNotBlank() } ?: "id"
            val country = Locale.getDefault().country.takeIf { it.length == 2 } ?: "ID"

            val payload = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "WEB")
                        put("clientVersion", "2.20241126.01.00")
                        put("hl", lang)
                        put("gl", country)
                    })
                })
                put("browseId", "FEtrending")
            }.toString()

            val request = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("User-Agent", USER_AGENT)
                .header("Content-Type", "application/json")
                .header("Origin", "https://www.youtube.com")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext emptyList()
                parseVideoRenderersFromJson(JSONObject(body))
            }
        } catch (e: Exception) {
            Log.e("YouTubeRepo", "InnerTube browse failed: ${e.message}", e)
            emptyList()
        }
    }

    private suspend fun searchViaWebHtml(query: String): List<VideoModel> = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val request = Request.Builder()
                .url("https://www.youtube.com/results?search_query=$encoded")
                .get()
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val html = response.body?.string().orEmpty()
                val marker = "var ytInitialData = "
                val startIdx = html.indexOf(marker)
                if (startIdx == -1) return@withContext emptyList()
                val jsonStart = startIdx + marker.length
                val endIdx = html.indexOf(";</script>", jsonStart)
                if (endIdx == -1) return@withContext emptyList()
                val jsonStr = html.substring(jsonStart, endIdx)
                parseVideoRenderersFromJson(JSONObject(jsonStr))
            }
        } catch (e: Exception) {
            Log.e("YouTubeRepo", "Web HTML search failed: ${e.message}", e)
            emptyList()
        }
    }

    private fun parseVideoRenderersFromJson(root: JSONObject): List<VideoModel> {
        val results = mutableListOf<VideoModel>()
        val seenIds = mutableSetOf<String>()

        fun traverse(node: Any?) {
            when (node) {
                is JSONObject -> {
                    val renderer = node.optJSONObject("videoRenderer")
                        ?: node.optJSONObject("gridVideoRenderer")
                    if (renderer != null) {
                        extractVideoModel(renderer)?.let { video ->
                            if (seenIds.add(video.id)) {
                                results.add(video)
                            }
                        }
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (key != "videoRenderer" && key != "gridVideoRenderer") {
                            traverse(node.opt(key))
                        }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        traverse(node.opt(i))
                    }
                }
            }
        }

        traverse(root)
        return results
    }

    private fun extractVideoModel(renderer: JSONObject): VideoModel? {
        val videoId = sanitizeVideoId(renderer.optString("videoId")) ?: return null
        val title = readTextField(renderer.optJSONObject("title")).ifBlank { return null }

        val channel = readTextField(renderer.optJSONObject("ownerText"))
            .ifBlank { readTextField(renderer.optJSONObject("longBylineText")) }
            .ifBlank { readTextField(renderer.optJSONObject("shortBylineText")) }
            .ifBlank { "YouTube Channel" }

        val views = readTextField(renderer.optJSONObject("shortViewCountText"))
            .ifBlank { readTextField(renderer.optJSONObject("viewCountText")) }
            .ifBlank { "YouTube" }

        val published = readTextField(renderer.optJSONObject("publishedTimeText"))
            .ifBlank { "Recently" }

        val duration = readTextField(renderer.optJSONObject("lengthText"))

        val description = buildString {
            val snippets = renderer.optJSONArray("detailedMetadataSnippets")
            if (snippets != null && snippets.length() > 0) {
                val snippetText = snippets.optJSONObject(0)?.optJSONObject("snippetText")
                append(readTextField(snippetText))
            }
            if (isEmpty()) {
                append(readTextField(renderer.optJSONObject("descriptionSnippet")))
            }
        }

        val thumbs = renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val rawThumbUrl = if (thumbs != null && thumbs.length() > 0) {
            thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")
        } else {
            null
        }
        val thumbUrl = sanitizeHttpsUrl(rawThumbUrl) ?: "https://img.youtube.com/vi/$videoId/hqdefault.jpg"

        return VideoModel(
            id = videoId,
            title = title,
            description = description,
            thumbnailUrl = thumbUrl,
            channelTitle = channel,
            publishedAt = published,
            viewCount = views,
            likeCount = "Like",
            duration = duration
        )
    }

    private fun readTextField(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText")
        if (simple.isNotBlank()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        return buildString {
            for (i in 0 until runs.length()) {
                append(runs.optJSONObject(i)?.optString("text").orEmpty())
            }
        }.trim()
    }

    private fun mapApiItemsToVideos(items: List<VideoItemResponse>): List<VideoModel> {
        return items.mapNotNull { item ->
            val id = sanitizeVideoId(item.id) ?: return@mapNotNull null
            val snippet = item.snippet ?: return@mapNotNull null
            val stats = item.statistics
            val thumbUrl = sanitizeHttpsUrl(
                snippet.thumbnails?.high?.url ?: snippet.thumbnails?.medium?.url
            ) ?: "https://img.youtube.com/vi/$id/hqdefault.jpg"
            VideoModel(
                id = id,
                title = snippet.title ?: "Untitled",
                description = snippet.description ?: "",
                thumbnailUrl = thumbUrl,
                channelTitle = snippet.channelTitle ?: "Unknown Channel",
                publishedAt = snippet.publishedAt ?: "",
                viewCount = formatViewCount(stats?.viewCount),
                likeCount = formatLikeCount(stats?.likeCount),
                duration = formatIsoDuration(item.contentDetails?.duration)
            )
        }
    }

    private fun sanitizeVideoId(rawId: String?): String? {
        val trimmed = rawId?.trim().orEmpty()
        return if (VIDEO_ID_REGEX.matches(trimmed)) trimmed else null
    }

    private fun sanitizeHttpsUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val normalized = if (trimmed.startsWith("http://")) {
            "https://" + trimmed.removePrefix("http://")
        } else {
            trimmed
        }
        return if (normalized.startsWith("https://")) normalized else null
    }

    private fun formatIsoDuration(iso: String?): String {
        if (iso.isNullOrBlank()) return ""
        val regex = Regex("PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?")
        val match = regex.matchEntire(iso) ?: return ""
        val hours = match.groupValues[1].toIntOrNull() ?: 0
        val minutes = match.groupValues[2].toIntOrNull() ?: 0
        val seconds = match.groupValues[3].toIntOrNull() ?: 0
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    private fun formatViewCount(viewCountStr: String?): String {
        val count = viewCountStr?.toLongOrNull() ?: return "Views"
        return when {
            count >= 1_000_000_000 -> String.format(Locale.US, "%.1fB views", count / 1_000_000_000.0)
            count >= 1_000_000 -> String.format(Locale.US, "%.1fM views", count / 1_000_000.0)
            count >= 1_000 -> String.format(Locale.US, "%.1fK views", count / 1_000.0)
            else -> "$count views"
        }
    }

    private fun formatLikeCount(likeCountStr: String?): String {
        val count = likeCountStr?.toLongOrNull() ?: return "Like"
        return when {
            count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
            count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
            else -> "$count"
        }
    }

    private fun parseError(e: Exception): String {
        return if (e is HttpException) {
            "HTTP ${e.code()}"
        } else {
            e.localizedMessage ?: "Network error"
        }
    }

    companion object {
        private val VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }
}
