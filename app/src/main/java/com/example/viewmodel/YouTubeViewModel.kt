package com.example.viewmodel

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppUpdateChecker
import com.example.data.AppUpdateInfo
import com.example.data.VideoModel
import com.example.data.YouTubeRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private val Context.dataStore by preferencesDataStore(name = "streamtube_settings")

private data class WatchBehaviorEntry(
    val video: VideoModel,
    val playCount: Int,
    val lastPlayedAt: Long
)

class YouTubeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = YouTubeRepository()
    private val updateChecker = AppUpdateChecker()
    private val apiKeyPref = stringPreferencesKey("youtube_api_key")
    private val searchHistoryPref = stringPreferencesKey("search_history")
    private val watchBehaviorPref = stringPreferencesKey("watch_behavior_json")
    private val likedIdsPref = stringPreferencesKey("liked_video_ids")
    private val watchLaterIdsPref = stringPreferencesKey("watch_later_ids")
    private val autoPlayPref = booleanPreferencesKey("auto_play_next")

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

    private val _upNextVideos = MutableStateFlow<List<VideoModel>>(emptyList())
    val upNextVideos: StateFlow<List<VideoModel>> = _upNextVideos.asStateFlow()

    private val _autoPlayEnabled = MutableStateFlow(true)
    val autoPlayEnabled: StateFlow<Boolean> = _autoPlayEnabled.asStateFlow()

    private val _personalizationHint = MutableStateFlow<String?>(null)
    val personalizationHint: StateFlow<String?> = _personalizationHint.asStateFlow()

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

    private val watchHistoryMap = LinkedHashMap<String, WatchBehaviorEntry>()
    private var homeDirtyFromWatch = false
    private var suggestionJob: Job? = null

    init {
        viewModelScope.launch {
            val prefs = getApplication<Application>().dataStore.data.first()
            _apiKey.value = prefs[apiKeyPref].orEmpty()
            _autoPlayEnabled.value = prefs[autoPlayPref] ?: true

            val savedHistory = prefs[searchHistoryPref].orEmpty()
            if (savedHistory.isNotBlank()) {
                _searchHistory.value = savedHistory.split("\n").filter { it.isNotBlank() }
            }

            val savedLiked = prefs[likedIdsPref].orEmpty()
            if (savedLiked.isNotBlank()) {
                _likedVideos.value = savedLiked.split("\n").filter { it.isNotBlank() }.toSet()
            }

            val savedLater = prefs[watchLaterIdsPref].orEmpty()
            if (savedLater.isNotBlank()) {
                _watchLater.value = savedLater.split("\n").filter { it.isNotBlank() }.toSet()
            }

            restoreWatchBehavior(prefs[watchBehaviorPref].orEmpty())
            updatePersonalizationHint()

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

    fun toggleAutoPlay() {
        val next = !_autoPlayEnabled.value
        _autoPlayEnabled.value = next
        viewModelScope.launch {
            getApplication<Application>().dataStore.edit { prefs ->
                prefs[autoPlayPref] = next
            }
        }
    }

    fun refreshHomeIfBehaviorUpdated() {
        if (homeDirtyFromWatch && _selectedCategory.value == "All") {
            homeDirtyFromWatch = false
            loadTrending()
        }
    }

    fun loadTrending() {
        viewModelScope.launch {
            _isLoading.value = true
            _homeError.value = null
            homeDirtyFromWatch = false
            val behaviorQueries = buildBehaviorQueries()
            val result = repository.getPersonalizedHomeFeed(behaviorQueries, _apiKey.value)
            val ranked = rankVideosByBehavior(result.videos)
            _videos.value = ranked
            cacheVideos(ranked)
            _homeError.value = result.errorMessage
            _isLoading.value = false
            updateUpNextQueue()
        }
    }

    fun selectCategory(category: String) {
        _selectedCategory.value = category
        viewModelScope.launch {
            _isLoading.value = true
            _homeError.value = null
            val result = if (category == "All") {
                homeDirtyFromWatch = false
                repository.getPersonalizedHomeFeed(buildBehaviorQueries(), _apiKey.value)
            } else {
                repository.searchVideos(category, _apiKey.value)
            }
            if (result.videos.isNotEmpty()) {
                val ranked = rankVideosByBehavior(result.videos)
                _videos.value = ranked
                cacheVideos(ranked)
            }
            _homeError.value = result.errorMessage
            _isLoading.value = false
            updateUpNextQueue()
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
            updateUpNextQueue()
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
            recordVideoWatch(video)
            updateUpNextQueue()
        } else {
            _upNextVideos.value = emptyList()
        }
    }

    fun playNextVideo(): Boolean {
        val next = _upNextVideos.value.firstOrNull() ?: return false
        selectVideo(next)
        return true
    }

    fun toggleLike(videoId: String) {
        val current = _likedVideos.value.toMutableSet()
        if (current.contains(videoId)) {
            current.remove(videoId)
        } else {
            current.add(videoId)
        }
        _likedVideos.value = current
        persistIdSet(likedIdsPref, current)
        updatePersonalizationHint()
    }

    fun toggleWatchLater(videoId: String) {
        val current = _watchLater.value.toMutableSet()
        if (current.contains(videoId)) {
            current.remove(videoId)
        } else {
            current.add(videoId)
        }
        _watchLater.value = current
        persistIdSet(watchLaterIdsPref, current)
        updatePersonalizationHint()
    }

    private fun persistIdSet(
        key: androidx.datastore.preferences.core.Preferences.Key<String>,
        values: Set<String>
    ) {
        viewModelScope.launch {
            getApplication<Application>().dataStore.edit { prefs ->
                prefs[key] = values.joinToString("\n")
            }
        }
    }

    private fun recordVideoWatch(video: VideoModel) {
        val existing = watchHistoryMap[video.id]
        val nextCount = (existing?.playCount ?: 0) + 1
        watchHistoryMap[video.id] = WatchBehaviorEntry(
            video = video,
            playCount = nextCount,
            lastPlayedAt = System.currentTimeMillis()
        )
        trimWatchHistoryIfNeeded()
        homeDirtyFromWatch = true
        updatePersonalizationHint()
        if (_selectedCategory.value == "All" && _videos.value.isNotEmpty()) {
            _videos.value = rankVideosByBehavior(_videos.value)
        }
        persistWatchBehavior()
    }

    private fun trimWatchHistoryIfNeeded() {
        if (watchHistoryMap.size <= MAX_WATCH_HISTORY) return
        val keep = watchHistoryMap.values
            .sortedByDescending { scoreEntry(it) }
            .take(MAX_WATCH_HISTORY)
        watchHistoryMap.clear()
        keep.forEach { watchHistoryMap[it.video.id] = it }
    }

    private fun persistWatchBehavior() {
        val snapshot = watchHistoryMap.values.toList()
        viewModelScope.launch {
            val array = JSONArray()
            snapshot.forEach { entry ->
                val obj = JSONObject().apply {
                    put("id", entry.video.id)
                    put("title", entry.video.title)
                    put("description", entry.video.description)
                    put("thumbnailUrl", entry.video.thumbnailUrl)
                    put("channelTitle", entry.video.channelTitle)
                    put("publishedAt", entry.video.publishedAt)
                    put("viewCount", entry.video.viewCount)
                    put("likeCount", entry.video.likeCount)
                    put("duration", entry.video.duration)
                    put("playCount", entry.playCount)
                    put("lastPlayedAt", entry.lastPlayedAt)
                }
                array.put(obj)
            }
            getApplication<Application>().dataStore.edit { prefs ->
                prefs[watchBehaviorPref] = array.toString()
            }
        }
    }

    private fun restoreWatchBehavior(rawJson: String) {
        if (rawJson.isBlank()) return
        try {
            val array = JSONArray(rawJson)
            val restoredVideos = mutableListOf<VideoModel>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isEmpty()) continue
                val video = VideoModel(
                    id = id,
                    title = obj.optString("title").ifBlank { "Untitled" },
                    description = obj.optString("description"),
                    thumbnailUrl = obj.optString("thumbnailUrl"),
                    channelTitle = obj.optString("channelTitle").ifBlank { "YouTube" },
                    publishedAt = obj.optString("publishedAt"),
                    viewCount = obj.optString("viewCount").ifBlank { "YouTube" },
                    likeCount = obj.optString("likeCount").ifBlank { "Like" },
                    duration = obj.optString("duration")
                )
                val playCount = obj.optInt("playCount", 1).coerceAtLeast(1)
                val lastPlayedAt = obj.optLong("lastPlayedAt", 0L)
                watchHistoryMap[id] = WatchBehaviorEntry(video, playCount, lastPlayedAt)
                restoredVideos.add(video)
            }
            cacheVideos(restoredVideos)
        } catch (_: Exception) {
            // ignore corrupted local preference data
        }
    }

    private fun scoreEntry(entry: WatchBehaviorEntry): Double {
        val likeBonus = if (_likedVideos.value.contains(entry.video.id)) 3.0 else 0.0
        val saveBonus = if (_watchLater.value.contains(entry.video.id)) 1.5 else 0.0
        val ageHours = ((System.currentTimeMillis() - entry.lastPlayedAt).coerceAtLeast(0L)) / 3_600_000.0
        val recencyBoost = 2.0 / (1.0 + ageHours / 24.0)
        return (entry.playCount * 3.0) + likeBonus + saveBonus + recencyBoost
    }

    private fun buildBehaviorQueries(): List<String> {
        if (watchHistoryMap.isEmpty()) return emptyList()

        val rankedEntries = watchHistoryMap.values.sortedByDescending { scoreEntry(it) }
        val channelScores = LinkedHashMap<String, Double>()
        val keywordScores = LinkedHashMap<String, Double>()

        rankedEntries.forEach { entry ->
            val weight = scoreEntry(entry)
            val ch = entry.video.channelTitle.trim()
            if (ch.isNotBlank() &&
                !ch.equals("YouTube", ignoreCase = true) &&
                !ch.equals("YouTube Channel", ignoreCase = true)
            ) {
                channelScores[ch] = (channelScores[ch] ?: 0.0) + weight
            }

            extractKeywords(entry.video.title).forEach { token ->
                keywordScores[token] = (keywordScores[token] ?: 0.0) + weight
            }
        }

        val topKeywords = keywordScores.entries
            .sortedByDescending { it.value }
            .take(3)
            .map { it.key }
        val topicQuery = topKeywords.joinToString(" ").trim()
        val topChannel = channelScores.entries
            .maxByOrNull { it.value }
            ?.key
            .orEmpty()

        val queries = mutableListOf<String>()
        if (topChannel.isNotBlank() && topKeywords.isNotEmpty()) {
            queries.add("$topChannel ${topKeywords.first()}")
        } else if (topChannel.isNotBlank()) {
            queries.add(topChannel)
        }
        if (topicQuery.isNotBlank() && !queries.any { it.equals(topicQuery, ignoreCase = true) }) {
            queries.add(topicQuery)
        }
        if (queries.size < 2 && _searchHistory.value.isNotEmpty()) {
            queries.add(_searchHistory.value.first())
        }
        return queries.distinctBy { it.lowercase(Locale.ROOT) }.take(2)
    }

    private fun updatePersonalizationHint() {
        val queries = buildBehaviorQueries()
        _personalizationHint.value = queries.firstOrNull()?.let {
            "Dipersonalisasi dari tontonan Anda: $it"
        }
    }

    private fun rankVideosByBehavior(candidates: List<VideoModel>): List<VideoModel> {
        if (watchHistoryMap.isEmpty() || candidates.isEmpty()) return candidates

        val channelWeights = HashMap<String, Double>()
        val keywordWeights = HashMap<String, Double>()
        watchHistoryMap.values.forEach { entry ->
            val w = scoreEntry(entry)
            val chKey = entry.video.channelTitle.trim().lowercase(Locale.ROOT)
            if (chKey.isNotBlank()) {
                channelWeights[chKey] = (channelWeights[chKey] ?: 0.0) + w
            }
            extractKeywords(entry.video.title).forEach { kw ->
                keywordWeights[kw] = (keywordWeights[kw] ?: 0.0) + w
            }
        }

        val lastWatchedId = watchHistoryMap.values.maxByOrNull { it.lastPlayedAt }?.video?.id
        return candidates.mapIndexed { index, video ->
            val chKey = video.channelTitle.trim().lowercase(Locale.ROOT)
            val chScore = (channelWeights[chKey] ?: 0.0) * 1.4
            val kwScore = extractKeywords(video.title).sumOf { keywordWeights[it] ?: 0.0 } * 0.45
            val rewatchBonus = (watchHistoryMap[video.id]?.playCount ?: 0) * 0.5
            val recentPenalty = if (video.id == lastWatchedId) -2.5 else 0.0
            val positionTieBreaker = (candidates.size - index) * 0.05
            val total = chScore + kwScore + rewatchBonus + recentPenalty + positionTieBreaker
            video to total
        }.sortedByDescending { it.second }.map { it.first }
    }

    private fun updateUpNextQueue() {
        val current = _selectedVideo.value
        if (current == null) {
            _upNextVideos.value = emptyList()
            return
        }

        val activeList = when {
            _searchResults.value.any { it.id == current.id } -> _searchResults.value
            else -> _videos.value
        }

        val orderedQueue = LinkedHashMap<String, VideoModel>()
        val currentIndex = activeList.indexOfFirst { it.id == current.id }
        if (currentIndex >= 0) {
            activeList.drop(currentIndex + 1).forEach { orderedQueue.putIfAbsent(it.id, it) }
            activeList.take(currentIndex).forEach { orderedQueue.putIfAbsent(it.id, it) }
        } else {
            activeList.forEach { orderedQueue.putIfAbsent(it.id, it) }
        }

        _videos.value.forEach { orderedQueue.putIfAbsent(it.id, it) }
        _knownVideos.value.values.forEach { orderedQueue.putIfAbsent(it.id, it) }
        orderedQueue.remove(current.id)

        _upNextVideos.value = orderedQueue.values.take(15)
    }

    private fun extractKeywords(title: String): List<String> {
        return title.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 && !STOP_WORDS.contains(it) }
            .distinct()
    }

    private fun cacheVideos(list: List<VideoModel>) {
        if (list.isEmpty()) return
        val updated = _knownVideos.value.toMutableMap()
        list.forEach { updated[it.id] = it }
        _knownVideos.value = updated
    }

    companion object {
        private const val MAX_WATCH_HISTORY = 60
        private val STOP_WORDS = setOf(
            "the", "and", "for", "with", "this", "that", "from", "you", "your",
            "official", "video", "music", "audio", "lyric", "lyrics", "live",
            "full", "hd", "4k", "feat", "ft", "vs", "episode", "part",
            "yang", "dan", "untuk", "dari", "ini", "itu", "dengan", "pada",
            "video", "resmi", "terbaru", "cara", "lagu", "podcast"
        )
    }
}
