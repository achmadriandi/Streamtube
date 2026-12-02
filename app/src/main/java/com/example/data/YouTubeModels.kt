package com.example.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class YouTubeSearchResponse(
    @Json(name = "items") val items: List<SearchItem>?
)

@JsonClass(generateAdapter = true)
data class SearchItem(
    @Json(name = "id") val id: ResourceId?,
    @Json(name = "snippet") val snippet: Snippet?
)

@JsonClass(generateAdapter = true)
data class ResourceId(
    @Json(name = "videoId") val videoId: String?
)

@JsonClass(generateAdapter = true)
data class YouTubeVideosResponse(
    @Json(name = "items") val items: List<VideoItemResponse>?
)

@JsonClass(generateAdapter = true)
data class VideoItemResponse(
    @Json(name = "id") val id: String?,
    @Json(name = "snippet") val snippet: Snippet?,
    @Json(name = "statistics") val statistics: Statistics?,
    @Json(name = "contentDetails") val contentDetails: ContentDetails?
)

@JsonClass(generateAdapter = true)
data class Snippet(
    @Json(name = "publishedAt") val publishedAt: String?,
    @Json(name = "channelId") val channelId: String?,
    @Json(name = "title") val title: String?,
    @Json(name = "description") val description: String?,
    @Json(name = "thumbnails") val thumbnails: Thumbnails?,
    @Json(name = "channelTitle") val channelTitle: String?
)

@JsonClass(generateAdapter = true)
data class Thumbnails(
    @Json(name = "medium") val medium: ThumbnailDetail?,
    @Json(name = "high") val high: ThumbnailDetail?
)

@JsonClass(generateAdapter = true)
data class ThumbnailDetail(
    @Json(name = "url") val url: String?
)

@JsonClass(generateAdapter = true)
data class Statistics(
    @Json(name = "viewCount") val viewCount: String?,
    @Json(name = "likeCount") val likeCount: String?,
    @Json(name = "commentCount") val commentCount: String?
)

@JsonClass(generateAdapter = true)
data class ContentDetails(
    @Json(name = "duration") val duration: String?
)

@JsonClass(generateAdapter = true)
data class CommentThreadsResponse(
    @Json(name = "items") val items: List<CommentThreadItem>?
)

@JsonClass(generateAdapter = true)
data class CommentThreadItem(
    @Json(name = "snippet") val snippet: CommentThreadSnippet?
)

@JsonClass(generateAdapter = true)
data class CommentThreadSnippet(
    @Json(name = "topLevelComment") val topLevelComment: TopLevelComment?
)

@JsonClass(generateAdapter = true)
data class TopLevelComment(
    @Json(name = "snippet") val snippet: CommentSnippet?
)

@JsonClass(generateAdapter = true)
data class CommentSnippet(
    @Json(name = "authorDisplayName") val authorDisplayName: String?,
    @Json(name = "authorProfileImageUrl") val authorProfileImageUrl: String?,
    @Json(name = "textDisplay") val textDisplay: String?,
    @Json(name = "publishedAt") val publishedAt: String?,
    @Json(name = "likeCount") val likeCount: Int?
)

// UI Model for Video
data class VideoModel(
    val id: String,
    val title: String,
    val description: String,
    val thumbnailUrl: String,
    val channelTitle: String,
    val publishedAt: String,
    val viewCount: String,
    val likeCount: String,
    val duration: String = ""
)

data class CommentModel(
    val id: String,
    val authorName: String,
    val authorAvatarUrl: String,
    val text: String,
    val publishedAt: String,
    val likes: Int
)

data class VideoFetchResult(
    val videos: List<VideoModel>,
    val errorMessage: String? = null
)
