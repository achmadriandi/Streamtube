package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.*
import com.example.ui.theme.StreamTubeTheme
import com.example.ui.util.LocalIsTvDevice
import com.example.ui.util.rememberIsTvDevice
import com.example.ui.util.tvFocusHighlight
import com.example.viewmodel.YouTubeViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val isTvDevice = rememberIsTvDevice()
            StreamTubeTheme {
                CompositionLocalProvider(LocalIsTvDevice provides isTvDevice) {
                    val navController = rememberNavController()
                    val viewModel: YouTubeViewModel = viewModel()
                    val context = LocalContext.current
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = navBackStackEntry?.destination?.route
                    val availableUpdate by viewModel.availableUpdate.collectAsState()

                    fun navigateTopLevel(route: String) {
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }

                    availableUpdate?.let { update ->
                        AlertDialog(
                            onDismissRequest = { viewModel.dismissUpdateDialog() },
                            icon = { Icon(imageVector = Icons.Default.SystemUpdate, contentDescription = null) },
                            title = { Text("Update Tersedia (${update.versionName})") },
                            text = { Text(update.releaseNotes) },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        viewModel.dismissUpdateDialog()
                                        val safeUrl = com.example.data.AppUpdateChecker.sanitizeGitHubUrl(update.downloadUrl)
                                            ?: "https://github.com/achmadriandi/Streamtube/releases/latest"
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))
                                        context.startActivity(intent)
                                    },
                                    modifier = Modifier
                                        .tvFocusHighlight(shape = RoundedCornerShape(24.dp))
                                        .testTag("confirm_update_button")
                                ) {
                                    Text("Unduh & Update")
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = { viewModel.dismissUpdateDialog() },
                                    modifier = Modifier.tvFocusHighlight(shape = RoundedCornerShape(24.dp))
                                ) {
                                    Text("Nanti")
                                }
                            }
                        )
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useNavigationRail = isTvDevice || maxWidth >= 600.dp
                        val showBottomBar = !useNavigationRail &&
                            (currentRoute == "home" || currentRoute == "saved" || currentRoute == "settings")
                        val showSideRail = useNavigationRail && currentRoute != "player"

                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            bottomBar = {
                                if (showBottomBar) {
                                    NavigationBar {
                                        NavigationBarItem(
                                            icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                                            label = { Text("Home") },
                                            selected = currentRoute == "home",
                                            onClick = { navigateTopLevel("home") },
                                            modifier = Modifier.testTag("nav_home")
                                        )
                                        NavigationBarItem(
                                            icon = { Icon(Icons.Default.LibraryMusic, contentDescription = "Library") },
                                            label = { Text("Library") },
                                            selected = currentRoute == "saved",
                                            onClick = { navigateTopLevel("saved") },
                                            modifier = Modifier.testTag("nav_library")
                                        )
                                        NavigationBarItem(
                                            icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                                            label = { Text("Settings") },
                                            selected = currentRoute == "settings",
                                            onClick = { navigateTopLevel("settings") },
                                            modifier = Modifier.testTag("nav_settings")
                                        )
                                    }
                                }
                            }
                        ) { innerPadding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                                    .consumeWindowInsets(innerPadding)
                            ) {
                                if (showSideRail) {
                                    NavigationRail(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .padding(
                                                start = if (isTvDevice) 12.dp else 0.dp,
                                                top = if (isTvDevice) 16.dp else 0.dp,
                                                bottom = if (isTvDevice) 16.dp else 0.dp
                                            ),
                                        header = {
                                            Box(
                                                modifier = Modifier
                                                    .padding(vertical = 12.dp)
                                                    .size(40.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.primary),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.PlayArrow,
                                                    contentDescription = "StreamTube",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                        }
                                    ) {
                                        NavigationRailItem(
                                            icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                                            label = { Text("Home") },
                                            selected = currentRoute == "home",
                                            onClick = { navigateTopLevel("home") },
                                            modifier = Modifier
                                                .tvFocusHighlight(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.05f)
                                                .testTag("rail_home")
                                        )
                                        NavigationRailItem(
                                            icon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                                            label = { Text("Search") },
                                            selected = currentRoute == "search",
                                            onClick = { navigateTopLevel("search") },
                                            modifier = Modifier
                                                .tvFocusHighlight(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.05f)
                                                .testTag("rail_search")
                                        )
                                        NavigationRailItem(
                                            icon = { Icon(Icons.Default.LibraryMusic, contentDescription = "Library") },
                                            label = { Text("Library") },
                                            selected = currentRoute == "saved",
                                            onClick = { navigateTopLevel("saved") },
                                            modifier = Modifier
                                                .tvFocusHighlight(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.05f)
                                                .testTag("rail_library")
                                        )
                                        NavigationRailItem(
                                            icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                                            label = { Text("Settings") },
                                            selected = currentRoute == "settings",
                                            onClick = { navigateTopLevel("settings") },
                                            modifier = Modifier
                                                .tvFocusHighlight(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.05f)
                                                .testTag("rail_settings")
                                        )
                                    }
                                }

                                NavHost(
                                    navController = navController,
                                    startDestination = "home",
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    composable("home") {
                                        HomeScreen(
                                            viewModel = viewModel,
                                            onNavigateToSearch = { navController.navigate("search") },
                                            onNavigateToSettings = { navController.navigate("settings") },
                                            onVideoSelected = { video ->
                                                viewModel.selectVideo(video)
                                                navController.navigate("player")
                                            }
                                        )
                                    }
                                    composable("search") {
                                        SearchScreen(
                                            viewModel = viewModel,
                                            onBack = { navController.popBackStack() },
                                            onVideoSelected = { video ->
                                                viewModel.selectVideo(video)
                                                navController.navigate("player")
                                            }
                                        )
                                    }
                                    composable("player") {
                                        val selectedVideo by viewModel.selectedVideo.collectAsState()
                                        selectedVideo?.let { video ->
                                            PlayerScreen(
                                                video = video,
                                                viewModel = viewModel,
                                                onBack = { navController.popBackStack() }
                                            )
                                        }
                                    }
                                    composable("saved") {
                                        SavedScreen(
                                            viewModel = viewModel,
                                            onVideoSelected = { video ->
                                                viewModel.selectVideo(video)
                                                navController.navigate("player")
                                            }
                                        )
                                    }
                                    composable("settings") {
                                        SettingsScreen(
                                            viewModel = viewModel,
                                            onBack = { navController.popBackStack() }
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
}
