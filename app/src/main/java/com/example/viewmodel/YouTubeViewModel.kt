package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CommentModel
import com.example.data.YouTubeRepository
import com.example.data.VideoModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class YouTubeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = YouTubeRepository()

    private val _videos = MutableStateFlow<List<VideoModel>>(emptyList())
    val videos: StateFlow<List<VideoModel>> = _videos.asStateFlow()

    private val _searchResults = MutableStateFlow<List<VideoModel>>(emptyList())
    val searchResults: StateFlow<List<VideoModel>> = _searchResults.asStateFlow()

    private val _selectedVideo = MutableStateFlow<VideoModel?>(null)
    val selectedVideo: StateFlow<VideoModel?> = _selectedVideo.asStateFlow()

    private val _comments = MutableStateFlow<List<CommentModel>>(emptyList())
    val comments: StateFlow<List<CommentModel>> = _comments.asStateFlow()

    private val _likedVideos = MutableStateFlow<Set<String>>(emptySet())
    val likedVideos: StateFlow<Set<String>> = _likedVideos.asStateFlow()

    private val _watchLater = MutableStateFlow<Set<String>>(emptySet())
    val watchLater: StateFlow<Set<String>> = _watchLater.asStateFlow()

    private val _apiKey = MutableStateFlow("")
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    init {
        loadTrending()
    }

    fun setApiKey(key: String) {
        _apiKey.value = key.trim()
        loadTrending()
    }

    fun loadTrending() {
        viewModelScope.launch {
            _isLoading.value = true
            val list = repository.getTrendingVideos(_apiKey.value)
            _videos.value = list
            _isLoading.value = false
        }
    }

    fun selectCategory(category: String) {
        _selectedCategory.value = category
        viewModelScope.launch {
            _isLoading.value = true
            val query = if (category == "All") "trending music tech" else category
            val list = repository.searchVideos(query, _apiKey.value)
            _videos.value = list.ifEmpty { repository.getTrendingVideos(_apiKey.value) }
            _isLoading.value = false
        }
    }

    fun search(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _isLoading.value = true
            val list = repository.searchVideos(query, _apiKey.value)
            _searchResults.value = list
            _isLoading.value = false
        }
    }

    fun selectVideo(video: VideoModel?) {
        _selectedVideo.value = video
        if (video != null) {
            loadComments(video.id)
        }
    }

    private fun loadComments(videoId: String) {
        viewModelScope.launch {
            val list = repository.getComments(videoId, _apiKey.value)
            _comments.value = list
        }
    }

    fun toggleLike(videoId: String) {
        val current = _likedVideos.value.toMutableSet()
        if (current.contains(videoId)) {
            current.remove(videoId)
        } else {
            current.add(videoId)
        }
        _likedVideos.value = current
    }

    fun toggleWatchLater(videoId: String) {
        val current = _watchLater.value.toMutableSet()
        if (current.contains(videoId)) {
            current.remove(videoId)
        } else {
            current.add(videoId)
        }
        _watchLater.value = current
    }
}
