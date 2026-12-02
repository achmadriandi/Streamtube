package com.example.viewmodel

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppUpdateChecker
import com.example.data.AppUpdateInfo
import com.example.data.CommentModel
import com.example.data.VideoModel
import com.example.data.YouTubeRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.dataStore by preferencesDataStore(name = "streamtube_settings")

class YouTubeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = YouTubeRepository()
    private val updateChecker = AppUpdateChecker()
    private val apiKeyPref = stringPreferencesKey("youtube_api_key")
    private val searchHistoryPref = stringPreferencesKey("search_history")

    private val _videos = MutableStateFlow<List<VideoModel>>(emptyList())
    val videos: StateFlow<List<VideoModel>> = _videos.asStateFlow()

    private val _searchResults = MutableStateFlow<List<VideoModel>>(emptyList())
    val searchResults: StateFlow<List<VideoModel>> = _searchResults.asStateFlow()

    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _selectedVideo = MutableStateFlow<VideoModel?>(null)
    val selectedVideo: StateFlow<VideoModel?> = _selectedVideo.asStateFlow()

    private val _comments = MutableStateFlow<List<CommentModel>>(emptyList())
    val comments: StateFlow<List<CommentModel>> = _comments.asStateFlow()

    private val _likedVideos = MutableStateFlow<Set<String>>(emptySet())
    val likedVideos: StateFlow<Set<String>> = _likedVideos.asStateFlow()

    private val _watchLater = MutableStateFlow<Set<String>>(emptySet())
    val watchLater: StateFlow<Set<String>> = _watchLater.asStateFlow()

    private val _knownVideos = MutableStateFlow<Map<String, VideoModel>>(emptyMap())
    val knownVideos: StateFlow<Map<String, VideoModel>> = _knownVideos.asStateFlow()

    private val _apiKey = MutableStateFlow("")
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isSearchLoading = MutableStateFlow(false)
    val isSearchLoading: StateFlow<Boolean> = _isSearchLoading.asStateFlow()

    private val _homeError = MutableStateFlow<String?>(null)
    val homeError: StateFlow<String?> = _homeError.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private val _hasSearched = MutableStateFlow(false)
    val hasSearched: StateFlow<Boolean> = _hasSearched.asStateFlow()

    private val _lastSearchQuery = MutableStateFlow("")
    val lastSearchQuery: StateFlow<String> = _lastSearchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _updateStatusMessage = MutableStateFlow<String?>(null)
    val updateStatusMessage: StateFlow<String?> = _updateStatusMessage.asStateFlow()

    private var suggestionJob: Job? = null

    init {
        viewModelScope.launch {
            val prefs = getApplication<Application>().dataStore.data.first()
            _apiKey.value = prefs[apiKeyPref].orEmpty()
            val savedHistory = prefs[searchHistoryPref].orEmpty()
            if (savedHistory.isNotBlank()) {
                _searchHistory.value = savedHistory.split("\n").filter { it.isNotBlank() }
            }
            loadTrending()
            checkForUpdates(manual = false)
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            if (manual) _updateStatusMessage.value = null
            val result = updateChecker.checkLatestRelease()
            result.onSuccess { info ->
                _availableUpdate.value = info
                if (manual) {
                    _updateStatusMessage.value = if (info != null) {
                        "Versi baru tersedia: ${info.versionName}"
                    } else {
                        "Aplikasi sudah menggunakan versi terbaru."
                    }
                }
            }.onFailure { err ->
                if (manual) {
                    _updateStatusMessage.value = "Gagal mengecek pembaruan: ${err.localizedMessage ?: "Periksa koneksi"}"
                }
            }
            _isCheckingUpdate.value = false
        }
    }

    fun dismissUpdateDialog() {
        _availableUpdate.value = null
    }

    fun setApiKey(key: String) {
        val trimmed = key.trim()
        _apiKey.value = trimmed
        viewModelScope.launch {
            getApplication<Application>().dataStore.edit { prefs ->
                prefs[apiKeyPref] = trimmed
            }
            loadTrending()
            if (_lastSearchQuery.value.isNotBlank()) {
                search(_lastSearchQuery.value)
            }
        }
    }

    fun loadTrending() {
        viewModelScope.launch {
            _isLoading.value = true
            _homeError.value = null
            val result = repository.getTrendingVideos(_apiKey.value)
            _videos.value = result.videos
            cacheVideos(result.videos)
            _homeError.value = result.errorMessage
            _isLoading.value = false
        }
    }

    fun selectCategory(category: String) {
        _selectedCategory.value = category
        viewModelScope.launch {
            _isLoading.value = true
            _homeError.value = null
            val result = if (category == "All") {
                repository.getTrendingVideos(_apiKey.value)
            } else {
                repository.searchVideos(category, _apiKey.value)
            }
            if (result.videos.isNotEmpty()) {
                _videos.value = result.videos
                cacheVideos(result.videos)
            }
            _homeError.value = result.errorMessage
            _isLoading.value = false
        }
    }

    fun onSearchQueryChanged(query: String) {
        suggestionJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _suggestions.value = emptyList()
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(220)
            val liveSuggestions = repository.getSearchSuggestions(trimmed)
            _suggestions.value = liveSuggestions
        }
    }

    fun search(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        suggestionJob?.cancel()
        _lastSearchQuery.value = trimmed
        _hasSearched.value = true
        addToSearchHistory(trimmed)
        viewModelScope.launch {
            _isSearchLoading.value = true
            _searchError.value = null
            val result = repository.searchVideos(trimmed, _apiKey.value)
            _searchResults.value = result.videos
            cacheVideos(result.videos)
            _searchError.value = result.errorMessage
            _isSearchLoading.value = false
        }
    }

    fun removeSearchHistoryItem(query: String) {
        val updated = _searchHistory.value.filterNot { it.equals(query, ignoreCase = true) }
        _searchHistory.value = updated
        viewModelScope.launch {
            getApplication<Application>().dataStore.edit { prefs ->
                prefs[searchHistoryPref] = updated.joinToString("\n")
            }
        }
    }

    private fun addToSearchHistory(query: String) {
        val updated = (listOf(query) + _searchHistory.value.filterNot { it.equals(query, ignoreCase = true) }).take(10)
        _searchHistory.value = updated
        viewModelScope.launch {
            getApplication<Application>().dataStore.edit { prefs ->
                prefs[searchHistoryPref] = updated.joinToString("\n")
            }
        }
    }

    fun selectVideo(video: VideoModel?) {
        _selectedVideo.value = video
        if (video != null) {
            cacheVideos(listOf(video))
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

    private fun cacheVideos(list: List<VideoModel>) {
        if (list.isEmpty()) return
        val updated = _knownVideos.value.toMutableMap()
        list.forEach { updated[it.id] = it }
        _knownVideos.value = updated
    }
}
