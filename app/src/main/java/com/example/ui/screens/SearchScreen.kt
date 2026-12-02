package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.VideoModel
import com.example.ui.util.LocalIsTvDevice
import com.example.ui.util.tvFocusHighlight
import com.example.viewmodel.YouTubeViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: YouTubeViewModel,
    onBack: () -> Unit,
    onVideoSelected: (VideoModel) -> Unit
) {
    val lastQuery by viewModel.lastSearchQuery.collectAsState()
    var query by remember { mutableStateOf(lastQuery) }
    var showSuggestions by remember { mutableStateOf(lastQuery.isBlank()) }
    val isTv = LocalIsTvDevice.current

    val searchResults by viewModel.searchResults.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val isLoading by viewModel.isSearchLoading.collectAsState()
    val searchError by viewModel.searchError.collectAsState()
    val hasSearched by viewModel.hasSearched.collectAsState()

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val resultsListState = rememberLazyListState()
    val resultsGridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()

    val quickSuggestions = listOf(
        "Musik Indonesia",
        "Tutorial Kotlin Android",
        "Podcast",
        "Gaming",
        "Berita Terkini",
        "Lofi Hip Hop"
    )

    fun submitSearch(searchText: String = query) {
        val trimmed = searchText.trim()
        if (trimmed.isNotEmpty()) {
            query = trimmed
            showSuggestions = false
            focusManager.clearFocus()
            keyboardController?.hide()
            viewModel.search(trimmed)
            coroutineScope.launch {
                resultsListState.scrollToItem(0)
                resultsGridState.scrollToItem(0)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { newText ->
                            query = newText
                            showSuggestions = true
                            viewModel.onSearchQueryChanged(newText)
                        },
                        placeholder = { Text("Cari video YouTube...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 4.dp)
                            .onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.type == KeyEventType.KeyUp &&
                                    (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                                ) {
                                    submitSearch()
                                    true
                                } else {
                                    false
                                }
                            }
                            .onFocusChanged { focusState ->
                                if (focusState.isFocused && query.isNotBlank()) {
                                    showSuggestions = true
                                    viewModel.onSearchQueryChanged(query)
                                }
                            }
                            .testTag("search_text_field"),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = { submitSearch() }
                        ),
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (query.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            query = ""
                                            showSuggestions = true
                                            viewModel.onSearchQueryChanged("")
                                        },
                                        modifier = Modifier.tvFocusHighlight(shape = CircleShape, scaleOnFocus = 1.06f)
                                    ) {
                                        Icon(imageVector = Icons.Default.Clear, contentDescription = "Clear")
                                    }
                                }
                                IconButton(
                                    onClick = { submitSearch() },
                                    modifier = Modifier
                                        .tvFocusHighlight(shape = CircleShape, scaleOnFocus = 1.06f)
                                        .testTag("search_submit_button")
                                ) {
                                    Icon(imageVector = Icons.Default.Search, contentDescription = "Search")
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.secondary
                        )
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { paddingValues ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
        ) {
            val useGrid = isTv || maxWidth >= 600.dp
            val sidePadding = if (isTv) 24.dp else 12.dp

            Column(modifier = Modifier.fillMaxSize()) {
                if (isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (showSuggestions && query.isNotBlank()) {
                    val combinedSuggestions = remember(query, suggestions, searchHistory) {
                        val trimmed = query.trim()
                        val matchingHistory = searchHistory.filter {
                            it.contains(trimmed, ignoreCase = true)
                        }
                        (matchingHistory + suggestions)
                            .distinctBy { it.lowercase() }
                            .ifEmpty { listOf(trimmed) }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .imePadding()
                            .testTag("search_suggestions_list"),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(combinedSuggestions, key = { it }) { itemText ->
                            val isFromHistory = searchHistory.any { it.equals(itemText, ignoreCase = true) }
                            SuggestionRowItem(
                                suggestion = itemText,
                                typedQuery = query.trim(),
                                isHistory = isFromHistory,
                                onSelect = { submitSearch(itemText) },
                                onFillQuery = {
                                    query = "$itemText "
                                    showSuggestions = true
                                    viewModel.onSearchQueryChanged(query)
                                }
                            )
                        }
                    }
                } else if (showSuggestions && query.isBlank() && searchHistory.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .imePadding(),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        item {
                            QuickSuggestionsRow(
                                suggestions = quickSuggestions,
                                onSelect = { submitSearch(it) }
                            )
                        }
                        items(searchHistory, key = { it }) { historyItem ->
                            SuggestionRowItem(
                                suggestion = historyItem,
                                typedQuery = "",
                                isHistory = true,
                                onSelect = { submitSearch(historyItem) },
                                onFillQuery = {
                                    query = "$historyItem "
                                    showSuggestions = true
                                    viewModel.onSearchQueryChanged(query)
                                }
                            )
                        }
                    }
                } else {
                    searchError?.let { errorMsg ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = sidePadding, vertical = 8.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = errorMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (query.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { submitSearch() },
                                        modifier = Modifier.tvFocusHighlight(shape = RoundedCornerShape(24.dp))
                                    ) {
                                        Text("Coba Lagi")
                                    }
                                }
                            }
                        }
                    }

                    when {
                        isLoading && searchResults.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        !hasSearched && searchResults.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) {
                                QuickSuggestionsRow(
                                    suggestions = quickSuggestions,
                                    onSelect = { submitSearch(it) }
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(48.dp)
                                        )
                                        Text(
                                            text = "Ketik kata kunci di atas untuk mencari video YouTube secara langsung.",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.secondary,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                        hasSearched && searchResults.isEmpty() && !isLoading -> {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Tidak ada video ditemukan untuk \"$lastQuery\".",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        useGrid -> {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 280.dp),
                                state = resultsGridState,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .testTag("search_results_list"),
                                contentPadding = PaddingValues(
                                    start = sidePadding,
                                    end = sidePadding,
                                    bottom = 24.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    QuickSuggestionsRow(
                                        suggestions = quickSuggestions,
                                        onSelect = { submitSearch(it) }
                                    )
                                }
                                gridItems(searchResults, key = { it.id }) { video ->
                                    VideoCardItem(
                                        video = video,
                                        isGridCard = true,
                                        onClick = { onVideoSelected(video) }
                                    )
                                }
                            }
                        }
                        else -> {
                            LazyColumn(
                                state = resultsListState,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .testTag("search_results_list"),
                                contentPadding = PaddingValues(bottom = 24.dp)
                            ) {
                                item {
                                    QuickSuggestionsRow(
                                        suggestions = quickSuggestions,
                                        onSelect = { submitSearch(it) }
                                    )
                                }
                                items(searchResults, key = { it.id }) { video ->
                                    VideoCardItem(
                                        video = video,
                                        isGridCard = false,
                                        onClick = { onVideoSelected(video) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSuggestionsRow(
    suggestions: List<String>,
    onSelect: (String) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp)
    ) {
        items(suggestions) { suggestion ->
            SuggestionChip(
                onClick = { onSelect(suggestion) },
                label = { Text(suggestion) },
                modifier = Modifier.tvFocusHighlight(shape = RoundedCornerShape(8.dp), scaleOnFocus = 1.05f)
            )
        }
    }
}

@Composable
private fun SuggestionRowItem(
    suggestion: String,
    typedQuery: String,
    isHistory: Boolean,
    onSelect: () -> Unit,
    onFillQuery: () -> Unit
) {
    val styledText = remember(suggestion, typedQuery) {
        buildAnnotatedString {
            if (typedQuery.isNotEmpty() && suggestion.startsWith(typedQuery, ignoreCase = true)) {
                append(suggestion.substring(0, typedQuery.length))
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(suggestion.substring(typedQuery.length))
                }
            } else {
                withStyle(SpanStyle(fontWeight = FontWeight.Medium)) {
                    append(suggestion)
                }
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusHighlight(shape = RoundedCornerShape(8.dp), scaleOnFocus = 1.01f)
            .clickable(onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("suggestion_item_$suggestion"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = if (isHistory) Icons.Default.History else Icons.Default.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = styledText,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onFillQuery,
            modifier = Modifier
                .size(48.dp)
                .tvFocusHighlight(shape = CircleShape, scaleOnFocus = 1.06f)
        ) {
            Icon(
                imageVector = Icons.Default.NorthWest,
                contentDescription = "Gunakan saran kata kunci",
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
