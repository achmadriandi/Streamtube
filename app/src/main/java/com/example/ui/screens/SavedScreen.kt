package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.VideoModel
import com.example.ui.util.LocalIsTvDevice
import com.example.ui.util.tvFocusHighlight
import com.example.viewmodel.YouTubeViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedScreen(
    viewModel: YouTubeViewModel,
    onVideoSelected: (VideoModel) -> Unit
) {
    val knownVideos by viewModel.knownVideos.collectAsState()
    val likedIds by viewModel.likedVideos.collectAsState()
    val savedIds by viewModel.watchLater.collectAsState()
    val isTv = LocalIsTvDevice.current

    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf("Liked (${likedIds.size})", "Watch Later (${savedIds.size})")

    val displayedVideos = remember(knownVideos, likedIds, savedIds, selectedTab) {
        val targetIds = if (selectedTab == 0) likedIds else savedIds
        targetIds.mapNotNull { knownVideos[it] }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Library & Saved", fontWeight = FontWeight.Bold) },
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
                TabRow(selectedTabIndex = selectedTab) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(title) },
                            modifier = Modifier.tvFocusHighlight(
                                shape = RoundedCornerShape(8.dp),
                                scaleOnFocus = 1.02f
                            )
                        )
                    }
                }

                if (displayedVideos.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (selectedTab == 0) "No liked videos yet." else "No saved videos in Watch Later.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                } else if (useGrid) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 280.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = sidePadding,
                            end = sidePadding,
                            top = 12.dp,
                            bottom = 24.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        gridItems(displayedVideos, key = { it.id }) { video ->
                            VideoCardItem(
                                video = video,
                                isGridCard = true,
                                onClick = { onVideoSelected(video) }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(displayedVideos, key = { it.id }) { video ->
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
