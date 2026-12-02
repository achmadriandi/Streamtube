package com.example.data

import retrofit2.http.GET
import retrofit2.http.Query

interface YouTubeApiService {

    @GET("youtube/v3/videos")
    suspend fun getMostPopularVideos(
        @Query("part") part: String = "snippet,statistics,contentDetails",
        @Query("chart") chart: String = "mostPopular",
        @Query("regionCode") regionCode: String = "US",
        @Query("maxResults") maxResults: Int = 25,
        @Query("key") apiKey: String
    ): YouTubeVideosResponse

    @GET("youtube/v3/search")
    suspend fun searchVideos(
        @Query("part") part: String = "snippet",
        @Query("type") type: String = "video",
        @Query("maxResults") maxResults: Int = 25,
        @Query("q") query: String,
        @Query("key") apiKey: String
    ): YouTubeSearchResponse

    @GET("youtube/v3/videos")
    suspend fun getVideoDetails(
        @Query("part") part: String = "snippet,statistics,contentDetails",
        @Query("id") videoId: String,
        @Query("key") apiKey: String
    ): YouTubeVideosResponse

    @GET("youtube/v3/commentThreads")
    suspend fun getCommentThreads(
        @Query("part") part: String = "snippet",
        @Query("videoId") videoId: String,
        @Query("textFormat") textFormat: String = "plainText",
        @Query("maxResults") maxResults: Int = 20,
        @Query("key") apiKey: String
    ): CommentThreadsResponse
}
