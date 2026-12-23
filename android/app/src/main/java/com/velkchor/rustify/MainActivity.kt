package com.velkchor.rustify

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.velkchor.rustify.ui.DetailRoute
import com.velkchor.rustify.ui.MainTab
import com.velkchor.rustify.ui.RustifyViewModel
import com.velkchor.rustify.ui.screens.AlbumScreen
import com.velkchor.rustify.ui.screens.ArtistScreen
import com.velkchor.rustify.ui.screens.DetailLoadingOrError
import com.velkchor.rustify.ui.screens.EqualizerScreen
import com.velkchor.rustify.ui.screens.HomeScreen
import com.velkchor.rustify.ui.screens.LibraryScreen
import com.velkchor.rustify.ui.screens.LoginScreen
import com.velkchor.rustify.ui.screens.MiniPlayerBar
import com.velkchor.rustify.ui.screens.NowPlayingSheet
import com.velkchor.rustify.ui.screens.PlaylistScreen
import com.velkchor.rustify.ui.screens.SearchScreen
import com.velkchor.rustify.ui.screens.SettingsSheet
import com.velkchor.rustify.ui.theme.EmeraldAccent
import com.velkchor.rustify.ui.theme.GlassSurface
import com.velkchor.rustify.ui.theme.ObsidianBg
import com.velkchor.rustify.ui.theme.RustifyTheme
import com.velkchor.rustify.ui.theme.TextPrimary
import com.velkchor.rustify.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {
    private val viewModel: RustifyViewModel by viewModels()

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* playback still works even if denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            RustifyTheme {
                RustifyRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun RustifyRoot(viewModel: RustifyViewModel) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeMessage()
        }
    }

    BackHandler(enabled = state.nowPlayingOpen || state.backStack.isNotEmpty()) {
        if (state.nowPlayingOpen) {
            viewModel.setNowPlayingOpen(false)
        } else {
            viewModel.popDetail()
        }
    }

    when {
        state.initializing -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBg),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = EmeraldAccent)
            }
        }
        !state.loggedIn -> {
            Scaffold(
                containerColor = ObsidianBg,
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { padding ->
                Box(modifier = Modifier.padding(padding)) {
                    LoginScreen(
                        loginInfo = state.loginInfo,
                        status = state.loginStatus,
                        busy = state.loginBusy,
                        error = state.loginError,
                        onStartLogin = { viewModel.startDeviceLogin() },
                        onCopied = { viewModel.showMessage("Código copiado al portapapeles") },
                    )
                }
            }
        }
        else -> {
            Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
                Scaffold(
                    containerColor = ObsidianBg,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        Column(modifier = Modifier.background(Color.Transparent)) {
                            if (state.playerState.nowPlaying != null) {
                                MiniPlayerBar(
                                    playerState = state.playerState,
                                    onOpen = { viewModel.setNowPlayingOpen(true) },
                                    onTogglePause = { viewModel.togglePause() },
                                    onNext = { viewModel.next() },
                                )
                            }
                            NavigationBar(containerColor = GlassSurface) {
                                MainTab.entries.forEach { tab ->
                                    val icon = when (tab) {
                                        MainTab.HOME -> Icons.Rounded.Home
                                        MainTab.SEARCH -> Icons.Rounded.Search
                                        MainTab.LIBRARY -> Icons.Rounded.LibraryMusic
                                        MainTab.EQ -> Icons.Rounded.Equalizer
                                    }
                                    NavigationBarItem(
                                        selected = state.currentTab == tab && state.backStack.isEmpty(),
                                        onClick = { viewModel.selectTab(tab) },
                                        icon = { Icon(icon, contentDescription = tab.label) },
                                        label = { Text(tab.label) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = EmeraldAccent,
                                            selectedTextColor = EmeraldAccent,
                                            indicatorColor = EmeraldAccent.copy(alpha = 0.14f),
                                            unselectedIconColor = TextSecondary,
                                            unselectedTextColor = TextSecondary,
                                        ),
                                    )
                                }
                            }
                        }
                    },
                ) { padding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                    ) {
                        val activeDetail = state.backStack.lastOrNull()
                        if (activeDetail != null) {
                            when (activeDetail) {
                                is DetailRoute.LikedSongs, is DetailRoute.Playlist -> {
                                    val page = state.playlistPage
                                    if (page != null && !state.detailLoading) {
                                        PlaylistScreen(
                                            page = page,
                                            currentTrackUri = state.playerState.nowPlaying?.uri,
                                            likedMap = state.likedMap,
                                            onBack = { viewModel.popDetail() },
                                            onPlayTracks = { label, uri, tracks, idx ->
                                                viewModel.playContext(label, uri, tracks, idx)
                                            },
                                            onShufflePlay = { label, uri, tracks ->
                                                if (!state.playerState.shuffle) viewModel.toggleShuffle()
                                                val idx = tracks.indices.randomOrNull() ?: 0
                                                viewModel.playContext(label, uri, tracks, idx)
                                            },
                                            onPlayNext = { viewModel.playNext(it) },
                                            onAddToQueue = { viewModel.addToQueue(it) },
                                            onToggleLike = { viewModel.toggleLike(it) },
                                        )
                                    } else {
                                        val title = if (activeDetail is DetailRoute.Playlist) activeDetail.fallbackTitle else "Canciones que te gustan"
                                        DetailLoadingOrError(state.detailLoading, state.detailError, { viewModel.popDetail() }, title)
                                    }
                                }
                                is DetailRoute.Album -> {
                                    val page = state.albumPage
                                    if (page != null && !state.detailLoading) {
                                        AlbumScreen(
                                            page = page,
                                            currentTrackUri = state.playerState.nowPlaying?.uri,
                                            likedMap = state.likedMap,
                                            onBack = { viewModel.popDetail() },
                                            onPlayTracks = { label, uri, tracks, idx ->
                                                viewModel.playContext(label, uri, tracks, idx)
                                            },
                                            onShufflePlay = { label, uri, tracks ->
                                                if (!state.playerState.shuffle) viewModel.toggleShuffle()
                                                val idx = tracks.indices.randomOrNull() ?: 0
                                                viewModel.playContext(label, uri, tracks, idx)
                                            },
                                            onPlayNext = { viewModel.playNext(it) },
                                            onAddToQueue = { viewModel.addToQueue(it) },
                                            onToggleLike = { viewModel.toggleLike(it) },
                                        )
                                    } else {
                                        DetailLoadingOrError(state.detailLoading, state.detailError, { viewModel.popDetail() }, activeDetail.fallbackTitle)
                                    }
                                }
                                is DetailRoute.Artist -> {
                                    val page = state.artistPage
                                    if (page != null && !state.detailLoading) {
                                        ArtistScreen(
                                            page = page,
                                            currentTrackUri = state.playerState.nowPlaying?.uri,
                                            likedMap = state.likedMap,
                                            onBack = { viewModel.popDetail() },
                                            onPlayTracks = { label, uri, tracks, idx ->
                                                viewModel.playContext(label, uri, tracks, idx)
                                            },
                                            onPlayNext = { viewModel.playNext(it) },
                                            onAddToQueue = { viewModel.addToQueue(it) },
                                            onToggleLike = { viewModel.toggleLike(it) },
                                            onCardClick = { viewModel.openCard(it) },
                                        )
                                    } else {
                                        DetailLoadingOrError(state.detailLoading, state.detailError, { viewModel.popDetail() }, activeDetail.fallbackTitle)
                                    }
                                }
                            }
                        } else {
                            when (state.currentTab) {
                                MainTab.HOME -> HomeScreen(
                                    homeData = state.homeData,
                                    selectedFacet = state.homeFacet,
                                    loading = state.homeLoading,
                                    error = state.homeError,
                                    onSelectFacet = { viewModel.loadHome(it) },
                                    onCardClick = { viewModel.openCard(it) },
                                    onRefresh = { viewModel.loadHome(state.homeFacet) },
                                    onOpenSettings = { viewModel.setSettingsOpen(true) },
                                )
                                MainTab.SEARCH -> SearchScreen(
                                    query = state.searchQuery,
                                    loading = state.searchLoading,
                                    error = state.searchError,
                                    results = state.searchData,
                                    currentTrackUri = state.playerState.nowPlaying?.uri,
                                    likedMap = state.likedMap,
                                    onQueryChange = { viewModel.onSearchQueryChange(it) },
                                    onPlayTrack = { viewModel.playTrack(it) },
                                    onPlayNext = { viewModel.playNext(it) },
                                    onAddToQueue = { viewModel.addToQueue(it) },
                                    onToggleLike = { viewModel.toggleLike(it) },
                                    onCardClick = { viewModel.openCard(it) },
                                )
                                MainTab.LIBRARY -> LibraryScreen(
                                    items = state.libraryItems,
                                    loading = state.libraryLoading,
                                    error = state.libraryError,
                                    onItemClick = { viewModel.openLibraryItem(it) },
                                    onOpenLiked = { viewModel.openRoute(DetailRoute.LikedSongs) },
                                    onRefresh = { viewModel.loadLibrary() },
                                    onOpenSettings = { viewModel.setSettingsOpen(true) },
                                )
                                MainTab.EQ -> EqualizerScreen(
                                    eqState = state.eqState,
                                    onUpdateEq = { en, gains, auto, db, fx ->
                                        viewModel.updateEqualizer(en, gains, auto, db, fx)
                                    },
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = state.nowPlayingOpen,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                ) {
                    val currentUri = state.playerState.nowPlaying?.uri
                    NowPlayingSheet(
                        playerState = state.playerState,
                        lyrics = if (state.lyricsTrackUri == currentUri) state.lyrics else null,
                        lyricsLoading = state.lyricsLoading && state.lyricsTrackUri == currentUri,
                        isLiked = if (currentUri != null) state.likedMap[currentUri] ?: false else false,
                        onClose = { viewModel.setNowPlayingOpen(false) },
                        onTogglePause = { viewModel.togglePause() },
                        onNext = { viewModel.next() },
                        onPrevious = { viewModel.previous() },
                        onSeek = { viewModel.seekTo(it) },
                        onVolumeChange = { viewModel.setVolume(it) },
                        onToggleShuffle = { viewModel.toggleShuffle() },
                        onCycleRepeat = { viewModel.cycleRepeat() },
                        onToggleLike = { viewModel.toggleLike(it) },
                        onPlayUpcoming = { viewModel.playUpcoming(it) },
                        onOpenEq = { viewModel.selectTab(MainTab.EQ) },
                    )
                }

                if (state.settingsOpen) {
                    SettingsSheet(
                        profile = state.profile,
                        username = state.username,
                        onClearCache = { viewModel.clearCache() },
                        onLogout = { viewModel.logout() },
                        onDismiss = { viewModel.setSettingsOpen(false) },
                    )
                }
            }
        }
    }
}
