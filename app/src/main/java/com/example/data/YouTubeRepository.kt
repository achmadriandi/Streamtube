package com.example.data

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class YouTubeRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        })
        .build()

    private val retrofit = Retrofit.Builder()
        .baseUrl("https://www.googleapis.com/")
        .client(client)
        .addConverterFactory(MoshiConverterFactory.create())
        .build()

    private val apiService = retrofit.create(YouTubeApiService::class.java)

    // Curated high quality mock fallback videos so app works instantly
    private val fallbackVideos = listOf(
        VideoModel(
            id = "jfKfPfyJRdk",
            title = "Lofi Hip Hop Radio - Beats to Relax/Study to",
            description = "Welcome to the lofi hip hop radio stream - live study/relax/sleep beats. Enjoy your stay here!",
            thumbnailUrl = "https://img.youtube.com/vi/jfKfPfyJRdk/hqdefault.jpg",
            channelTitle = "Lofi Girl",
            publishedAt = "2024-01-01T00:00:00Z",
            viewCount = "125M views",
            likeCount = "4.2M"
        ),
        VideoModel(
            id = "9bZkp7q19f0",
            title = "PSY - GANGNAM STYLE(강남스타일) M/V",
            description = "Official music video for PSY - Gangnam Style. Over 5 billion views worldwide!",
            thumbnailUrl = "https://img.youtube.com/vi/9bZkp7q19f0/hqdefault.jpg",
            channelTitle = "officialpsy",
            publishedAt = "2012-07-15T00:00:00Z",
            viewCount = "5.1B views",
            likeCount = "28M"
        ),
        VideoModel(
            id = "kJQP7kiw5Fk",
            title = "Luis Fonsi - Despacito ft. Daddy Yankee",
            description = "Despacito is available on your favorite streaming platform: https://umusiclatam.lnk.to/DespacitoYD",
            thumbnailUrl = "https://img.youtube.com/vi/kJQP7kiw5Fk/hqdefault.jpg",
            channelTitle = "Luis Fonsi",
            publishedAt = "2017-01-12T00:00:00Z",
            viewCount = "8.4B views",
            likeCount = "52M"
        ),
        VideoModel(
            id = "jNQXAC9IVRw",
            title = "Me at the zoo",
            description = "The first ever video on YouTube, uploaded by co-founder Jawed Karim at the San Diego Zoo.",
            thumbnailUrl = "https://img.youtube.com/vi/jNQXAC9IVRw/hqdefault.jpg",
            channelTitle = "jawed",
            publishedAt = "2005-04-23T20:29:12Z",
            viewCount = "310M views",
            likeCount = "15M"
        ),
        VideoModel(
            id = "dQw4w9WgXcQ",
            title = "Rick Astley - Never Gonna Give You Up (Official Music Video)",
            description = "The official music video for 'Never Gonna Give You Up' by Rick Astley.",
            thumbnailUrl = "https://img.youtube.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            channelTitle = "Rick Astley",
            publishedAt = "2009-10-25T06:57:33Z",
            viewCount = "1.5B views",
            likeCount = "16M"
        )
    )

    private val fallbackComments = listOf(
        CommentModel(
            id = "c1",
            authorName = "Alex Developer",
            authorAvatarUrl = "https://picsum.photos/seed/alex/100",
            text = "This stream/video is absolute gold! Thanks for sharing.",
            publishedAt = "2 hours ago",
            likes = 342
        ),
        CommentModel(
            id = "c2",
            authorName = "Sarah Connor",
            authorAvatarUrl = "https://picsum.photos/seed/sarah/100",
            text = "Been listening/watching this on repeat all week. Never gets old.",
            publishedAt = "1 day ago",
            likes = 1205
        ),
        CommentModel(
            id = "c3",
            authorName = "TechEnthusiast",
            authorAvatarUrl = "https://picsum.photos/seed/tech/100",
            text = "The quality of this frontend player is top notch!",
            publishedAt = "3 days ago",
            likes = 89
        )
    )

    suspend fun getTrendingVideos(apiKey: String): List<VideoModel> {
        if (apiKey.isBlank()) return fallbackVideos
        try {
            val response = apiService.getMostPopularVideos(apiKey = apiKey)
            val items = response.items
            if (items.isNullOrEmpty()) return fallbackVideos
            return items.mapNotNull { item ->
                val id = item.id ?: return@mapNotNull null
                val snippet = item.snippet ?: return@mapNotNull null
                val stats = item.statistics
                VideoModel(
                    id = id,
                    title = snippet.title ?: "Untitled",
                    description = snippet.description ?: "",
                    thumbnailUrl = snippet.thumbnails?.high?.url ?: snippet.thumbnails?.medium?.url ?: "https://img.youtube.com/vi/$id/hqdefault.jpg",
                    channelTitle = snippet.channelTitle ?: "Unknown Channel",
                    publishedAt = snippet.publishedAt ?: "",
                    viewCount = formatViewCount(stats?.viewCount),
                    likeCount = formatLikeCount(stats?.likeCount)
                )
            }
        } catch (e: Exception) {
            Log.e("YouTubeRepo", "Error fetching trending videos: ${e.message}", e)
            return fallbackVideos
        }
    }

    suspend fun searchVideos(query: String, apiKey: String): List<VideoModel> {
        if (apiKey.isBlank()) {
            return fallbackVideos.filter { 
                it.title.contains(query, ignoreCase = true) || 
                it.channelTitle.contains(query, ignoreCase = true) 
            }.ifEmpty { fallbackVideos }
        }
        try {
            val searchResp = apiService.searchVideos(query = query, apiKey = apiKey)
            val searchItems = searchResp.items
            if (searchItems.isNullOrEmpty()) return emptyList()

            val videoIds = searchItems.mapNotNull { it.id?.videoId }.joinToString(",")
            if (videoIds.isEmpty()) return emptyList()

            val detailsResp = apiService.getVideoDetails(videoId = videoIds, apiKey = apiKey)
            val detailsItems = detailsResp.items ?: return emptyList()

            return detailsItems.mapNotNull { item ->
                val id = item.id ?: return@mapNotNull null
                val snippet = item.snippet ?: return@mapNotNull null
                val stats = item.statistics
                VideoModel(
                    id = id,
                    title = snippet.title ?: "Untitled",
                    description = snippet.description ?: "",
                    thumbnailUrl = snippet.thumbnails?.high?.url ?: snippet.thumbnails?.medium?.url ?: "https://img.youtube.com/vi/$id/hqdefault.jpg",
                    channelTitle = snippet.channelTitle ?: "Unknown Channel",
                    publishedAt = snippet.publishedAt ?: "",
                    viewCount = formatViewCount(stats?.viewCount),
                    likeCount = formatLikeCount(stats?.likeCount)
                )
            }
        } catch (e: Exception) {
            Log.e("YouTubeRepo", "Error searching videos: ${e.message}", e)
            return fallbackVideos
        }
    }

    suspend fun getComments(videoId: String, apiKey: String): List<CommentModel> {
        if (apiKey.isBlank()) return fallbackComments
        try {
            val resp = apiService.getCommentThreads(videoId = videoId, apiKey = apiKey)
            val items = resp.items
            if (items.isNullOrEmpty()) return fallbackComments
            return items.mapNotNull { thread ->
                val commentSnippet = thread.snippet?.topLevelComment?.snippet ?: return@mapNotNull null
                CommentModel(
                    id = commentSnippet.textDisplay.hashCode().toString(),
                    authorName = commentSnippet.authorDisplayName ?: "Anonymous",
                    authorAvatarUrl = commentSnippet.authorProfileImageUrl ?: "https://picsum.photos/seed/user/100",
                    text = commentSnippet.textDisplay ?: "",
                    publishedAt = commentSnippet.publishedAt ?: "Recently",
                    likes = commentSnippet.likeCount ?: 0
                )
            }
        } catch (e: Exception) {
            Log.e("YouTubeRepo", "Error fetching comments: ${e.message}", e)
            return fallbackComments
        }
    }

    private fun formatViewCount(viewCountStr: String?): String {
        val count = viewCountStr?.toLongOrNull() ?: return "10K views"
        return when {
            count >= 1_000_000_000 -> String.format("%.1fB views", count / 1_000_000_000.0)
            count >= 1_000_000 -> String.format("%.1fM views", count / 1_000_000.0)
            count >= 1_000 -> String.format("%.1fK views", count / 1_000.0)
            else -> "$count views"
        }
    }

    private fun formatLikeCount(likeCountStr: String?): String {
        val count = likeCountStr?.toLongOrNull() ?: return "1K"
        return when {
            count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000.0)
            count >= 1_000 -> String.format("%.1fK", count / 1_000.0)
            else -> "$count"
        }
    }
}
