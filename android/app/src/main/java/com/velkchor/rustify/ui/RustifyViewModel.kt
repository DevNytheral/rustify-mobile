package com.velkchor.rustify.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.velkchor.rustify.core.AlbumPage
import com.velkchor.rustify.core.ArtistPage
import com.velkchor.rustify.core.Card
import com.velkchor.rustify.core.DeviceLoginInfo
import com.velkchor.rustify.core.EqState
import com.velkchor.rustify.core.HomeData
import com.velkchor.rustify.core.LibraryItem
import com.velkchor.rustify.core.Lyrics
import com.velkchor.rustify.core.NativeBridge
import com.velkchor.rustify.core.PlayerState
import com.velkchor.rustify.core.PlaylistPage
import com.velkchor.rustify.core.SearchData
import com.velkchor.rustify.core.Track
import com.velkchor.rustify.core.UserProfile
import com.velkchor.rustify.service.RustifyPlaybackService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

enum class MainTab(val label: String) {
    HOME("Inicio"),
    SEARCH("Buscar"),
    LIBRARY("Biblioteca"),
    EQ("EQ"),
}

sealed interface DetailRoute {
    data object LikedSongs : DetailRoute
    data class Playlist(val uri: String, val fallbackTitle: String = "Playlist") : DetailRoute
    data class Album(val uri: String, val fallbackTitle: String = "Álbum") : DetailRoute
    data class Artist(val uri: String, val fallbackTitle: String = "Artista") : DetailRoute
}

data class RustifyUiState(
    val initializing: Boolean = true,
    val loggedIn: Boolean = false,
    val username: String? = null,
    val profile: UserProfile? = null,
    val loginInfo: DeviceLoginInfo? = null,
    val loginStatus: String = "",
    val loginBusy: Boolean = false,
    val loginError: String? = null,

    val currentTab: MainTab = MainTab.HOME,
    val backStack: List<DetailRoute> = emptyList(),

    val homeLoading: Boolean = false,
    val homeFacet: String = "",
    val homeData: HomeData = HomeData(),
    val homeError: String? = null,

    val searchQuery: String = "",
    val searchLoading: Boolean = false,
    val searchData: SearchData = SearchData(),
    val searchError: String? = null,

    val libraryLoading: Boolean = false,
    val libraryItems: List<LibraryItem> = emptyList(),
    val libraryError: String? = null,

    val detailLoading: Boolean = false,
    val detailError: String? = null,
    val playlistPage: PlaylistPage? = null,
    val albumPage: AlbumPage? = null,
    val artistPage: ArtistPage? = null,

    val playerState: PlayerState = PlayerState(),
    val nowPlayingOpen: Boolean = false,
    val settingsOpen: Boolean = false,
    val eqState: EqState = EqState(),

    val lyricsLoading: Boolean = false,
    val lyrics: Lyrics? = null,
    val lyricsTrackUri: String? = null,
    val likedMap: Map<String, Boolean> = emptyMap(),

    val snackbarMessage: String? = null,
)

class RustifyViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(RustifyUiState())
    val uiState: StateFlow<RustifyUiState> = _uiState.asStateFlow()

    private var loginPollJob: Job? = null
    private var playerPollJob: Job? = null
    private var searchJob: Job? = null
    private var lyricsJob: Job? = null
    private var lastErrorSerial: Long = 0L
    private var serviceStarted = false

    init {
        initialize()
    }

    private fun initialize() {
        viewModelScope.launch {
            val lang = Locale.getDefault().language.ifBlank { "es" }
            val result = NativeBridge.init(getApplication(), lang)
            result.onSuccess { init ->
                _uiState.update {
                    it.copy(
                        initializing = false,
                        loggedIn = init.loggedIn,
                        username = init.username,
                        eqState = init.eq,
                    )
                }
                if (init.loggedIn) {
                    onAuthenticated()
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        initializing = false,
                        loginError = "No se pudo iniciar el motor Rust: ${err.message}",
                    )
                }
            }
        }
    }

    private fun onAuthenticated() {
        loadHome("")
        loadLibrary()
        loadProfile()
        startPlayerPolling()
    }

    fun startDeviceLogin() {
        loginPollJob?.cancel()
        _uiState.update { it.copy(loginBusy = true, loginError = null, loginStatus = "Solicitando código a Spotify…") }
        viewModelScope.launch {
            NativeBridge.startDeviceLogin().onSuccess { info ->
                _uiState.update {
                    it.copy(
                        loginInfo = info,
                        loginBusy = false,
                        loginStatus = "Esperando autorización en Spotify…",
                    )
                }
                pollDeviceLogin(info)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        loginBusy = false,
                        loginError = "Error al iniciar sesión: ${err.message}",
                        loginStatus = "",
                    )
                }
            }
        }
    }

    private fun pollDeviceLogin(info: DeviceLoginInfo) {
        loginPollJob?.cancel()
        loginPollJob = viewModelScope.launch {
            val intervalMs = (info.interval.coerceIn(3L, 15L)) * 1000L
            while (isActive) {
                delay(intervalMs)
                NativeBridge.pollDeviceLogin(info.deviceCode).onSuccess { poll ->
                    when (poll.status) {
                        "approved" -> {
                            _uiState.update {
                                it.copy(
                                    loggedIn = true,
                                    username = poll.username,
                                    loginInfo = null,
                                    loginStatus = "",
                                    loginError = null,
                                )
                            }
                            onAuthenticated()
                            return@launch
                        }
                        "expired" -> {
                            _uiState.update {
                                it.copy(
                                    loginInfo = null,
                                    loginStatus = "",
                                    loginError = "El código expiró. Genera uno nuevo.",
                                )
                            }
                            return@launch
                        }
                        "denied" -> {
                            _uiState.update {
                                it.copy(
                                    loginInfo = null,
                                    loginStatus = "",
                                    loginError = "Acceso denegado en Spotify.",
                                )
                            }
                            return@launch
                        }
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(loginStatus = "Reintentando conexión… (${err.message})")
                    }
                }
            }
        }
    }

    fun logout() {
        loginPollJob?.cancel()
        playerPollJob?.cancel()
        lyricsJob?.cancel()
        viewModelScope.launch {
            NativeBridge.logout()
            runCatching { RustifyPlaybackService.stop(getApplication()) }
            serviceStarted = false
            _uiState.value = RustifyUiState(initializing = false, loggedIn = false)
        }
    }

    private fun loadProfile() {
        viewModelScope.launch {
            NativeBridge.getProfile().onSuccess { profile ->
                _uiState.update { it.copy(profile = profile, username = profile.username.ifBlank { it.username }) }
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update {
            it.copy(currentTab = tab, backStack = emptyList())
        }
        when (tab) {
            MainTab.HOME -> if (_uiState.value.homeData.sections.isEmpty()) loadHome(_uiState.value.homeFacet)
            MainTab.LIBRARY -> if (_uiState.value.libraryItems.isEmpty()) loadLibrary()
            MainTab.EQ -> refreshEqualizer()
            MainTab.SEARCH -> Unit
        }
    }

    fun popDetail(): Boolean {
        val stack = _uiState.value.backStack
        if (stack.isEmpty()) return false
        val newStack = stack.dropLast(1)
        _uiState.update { it.copy(backStack = newStack) }
        if (newStack.isNotEmpty()) {
            loadDetail(newStack.last())
        }
        return true
    }

    fun openRoute(route: DetailRoute) {
        _uiState.update { it.copy(backStack = it.backStack + route) }
        loadDetail(route)
    }

    fun openCard(card: Card) {
        when {
            card.track != null -> playTrack(card.track)
            card.uri.startsWith("spotify:track:") -> {
                showMessage("Cargando pista…")
            }
            card.uri.startsWith("spotify:playlist:") -> openRoute(DetailRoute.Playlist(card.uri, card.title))
            card.uri.startsWith("spotify:album:") -> openRoute(DetailRoute.Album(card.uri, card.title))
            card.uri.startsWith("spotify:artist:") -> openRoute(DetailRoute.Artist(card.uri, card.title))
            card.kind == "playlist" -> openRoute(DetailRoute.Playlist(card.uri, card.title))
            card.kind == "album" -> openRoute(DetailRoute.Album(card.uri, card.title))
            card.kind == "artist" -> openRoute(DetailRoute.Artist(card.uri, card.title))
        }
    }

    fun openLibraryItem(item: LibraryItem) {
        when (item.kind) {
            "liked_songs" -> openRoute(DetailRoute.LikedSongs)
            "playlist" -> openRoute(DetailRoute.Playlist(item.uri, item.name))
            "album" -> openRoute(DetailRoute.Album(item.uri, item.name))
            "artist" -> openRoute(DetailRoute.Artist(item.uri, item.name))
            else -> {
                if (item.uri.startsWith("spotify:playlist:")) openRoute(DetailRoute.Playlist(item.uri, item.name))
                else if (item.uri.startsWith("spotify:album:")) openRoute(DetailRoute.Album(item.uri, item.name))
                else if (item.uri.startsWith("spotify:artist:")) openRoute(DetailRoute.Artist(item.uri, item.name))
                else showMessage("Tipo no soportado aún en móvil: ${item.name}")
            }
        }
    }

    private fun loadDetail(route: DetailRoute) {
        _uiState.update {
            it.copy(
                detailLoading = true,
                detailError = null,
                playlistPage = if (route is DetailRoute.Playlist || route is DetailRoute.LikedSongs) null else it.playlistPage,
                albumPage = if (route is DetailRoute.Album) null else it.albumPage,
                artistPage = if (route is DetailRoute.Artist) null else it.artistPage,
            )
        }
        viewModelScope.launch {
            when (route) {
                is DetailRoute.LikedSongs -> {
                    NativeBridge.loadLikedSongs().onSuccess { page ->
                        _uiState.update { it.copy(detailLoading = false, playlistPage = page) }
                        val likes = page.tracks.associate { t -> t.uri to true }
                        _uiState.update { it.copy(likedMap = it.likedMap + likes) }
                    }.onFailure { err ->
                        _uiState.update { it.copy(detailLoading = false, detailError = err.message) }
                    }
                }
                is DetailRoute.Playlist -> {
                    NativeBridge.loadPlaylist(route.uri).onSuccess { page ->
                        _uiState.update { it.copy(detailLoading = false, playlistPage = page) }
                        checkLikes(page.tracks.take(40).map { it.uri })
                    }.onFailure { err ->
                        _uiState.update { it.copy(detailLoading = false, detailError = err.message) }
                    }
                }
                is DetailRoute.Album -> {
                    NativeBridge.loadAlbum(route.uri).onSuccess { page ->
                        _uiState.update { it.copy(detailLoading = false, albumPage = page) }
                        checkLikes(page.tracks.take(40).map { it.uri })
                    }.onFailure { err ->
                        _uiState.update { it.copy(detailLoading = false, detailError = err.message) }
                    }
                }
                is DetailRoute.Artist -> {
                    NativeBridge.loadArtist(route.uri).onSuccess { page ->
                        _uiState.update { it.copy(detailLoading = false, artistPage = page) }
                        checkLikes(page.topTracks.map { it.uri })
                    }.onFailure { err ->
                        _uiState.update { it.copy(detailLoading = false, detailError = err.message) }
                    }
                }
            }
        }
    }

    fun loadHome(facet: String) {
        _uiState.update { it.copy(homeLoading = true, homeFacet = facet, homeError = null) }
        viewModelScope.launch {
            NativeBridge.loadHome(facet).onSuccess { data ->
                _uiState.update { it.copy(homeLoading = false, homeData = data) }
            }.onFailure { err ->
                _uiState.update { it.copy(homeLoading = false, homeError = err.message) }
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query, searchError = null) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(searchLoading = false, searchData = SearchData()) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(380L)
            _uiState.update { it.copy(searchLoading = true) }
            NativeBridge.search(query.trim()).onSuccess { data ->
                _uiState.update { it.copy(searchLoading = false, searchData = data) }
                checkLikes(data.tracks.take(25).map { it.uri })
            }.onFailure { err ->
                _uiState.update { it.copy(searchLoading = false, searchError = err.message) }
            }
        }
    }

    fun loadLibrary() {
        _uiState.update { it.copy(libraryLoading = true, libraryError = null) }
        viewModelScope.launch {
            NativeBridge.loadLibrary().onSuccess { items ->
                _uiState.update { it.copy(libraryLoading = false, libraryItems = items) }
            }.onFailure { err ->
                _uiState.update { it.copy(libraryLoading = false, libraryError = err.message) }
            }
        }
    }

    private fun startPlayerPolling() {
        playerPollJob?.cancel()
        playerPollJob = viewModelScope.launch {
            while (isActive) {
                NativeBridge.getPlayerState().onSuccess { st ->
                    val prevUri = _uiState.value.playerState.nowPlaying?.uri
                    val newUri = st.nowPlaying?.uri
                    _uiState.update { it.copy(playerState = st) }
                    if (newUri != null && newUri != prevUri) {
                        fetchLyrics(newUri)
                        checkLikes(listOf(newUri))
                    }
                    if (st.errorSerial > lastErrorSerial && !st.error.isNullOrBlank()) {
                        lastErrorSerial = st.errorSerial
                        showMessage(st.error)
                    }
                    if (st.isActivelyPlaying && !serviceStarted) {
                        serviceStarted = true
                        RustifyPlaybackService.start(getApplication())
                    }
                }
                delay(350L)
            }
        }
    }

    private fun fetchLyrics(trackUri: String) {
        lyricsJob?.cancel()
        _uiState.update { it.copy(lyricsLoading = true, lyrics = null, lyricsTrackUri = trackUri) }
        lyricsJob = viewModelScope.launch {
            NativeBridge.loadLyrics(trackUri).onSuccess { lyr ->
                if (_uiState.value.lyricsTrackUri == trackUri) {
                    _uiState.update { it.copy(lyricsLoading = false, lyrics = lyr) }
                }
            }.onFailure {
                if (_uiState.value.lyricsTrackUri == trackUri) {
                    _uiState.update { it.copy(lyricsLoading = false, lyrics = null) }
                }
            }
        }
    }

    private fun checkLikes(uris: List<String>) {
        val trackUris = uris.filter { it.startsWith("spotify:track:") }.distinct()
        if (trackUris.isEmpty()) return
        viewModelScope.launch {
            NativeBridge.checkLiked(trackUris).onSuccess { map ->
                _uiState.update { it.copy(likedMap = it.likedMap + map) }
            }
        }
    }

    fun toggleLike(track: Track) {
        val currentlyLiked = _uiState.value.likedMap[track.uri] ?: false
        val target = !currentlyLiked
        _uiState.update { it.copy(likedMap = it.likedMap + (track.uri to target)) }
        viewModelScope.launch {
            NativeBridge.toggleLike(track.uri, target).onSuccess {
                showMessage(if (target) "Guardado en Me gusta" else "Eliminado de Me gusta")
            }.onFailure { err ->
                _uiState.update { it.copy(likedMap = it.likedMap + (track.uri to currentlyLiked)) }
                showMessage("Error: ${err.message}")
            }
        }
    }

    private fun ensureServiceRunning() {
        if (!serviceStarted) {
            serviceStarted = true
        }
        RustifyPlaybackService.start(getApplication())
    }

    fun playContext(label: String, uri: String, tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty()) return
        ensureServiceRunning()
        viewModelScope.launch {
            NativeBridge.playContext(label, uri, tracks, startIndex).onFailure {
                showMessage("Error de reproducción: ${it.message}")
            }
        }
    }

    fun playTrack(track: Track) {
        ensureServiceRunning()
        viewModelScope.launch {
            NativeBridge.playTrack(track).onFailure {
                showMessage("Error de reproducción: ${it.message}")
            }
        }
    }

    fun togglePause() {
        ensureServiceRunning()
        viewModelScope.launch { NativeBridge.togglePause() }
    }

    fun next() = viewModelScope.launch { NativeBridge.next() }
    fun previous() = viewModelScope.launch { NativeBridge.previous() }
    fun seekTo(ms: Long) = viewModelScope.launch { NativeBridge.seekMs(ms) }
    fun setVolume(vol: Float) = viewModelScope.launch { NativeBridge.setVolume(vol) }
    fun toggleShuffle() = viewModelScope.launch { NativeBridge.toggleShuffle() }
    fun cycleRepeat() = viewModelScope.launch { NativeBridge.cycleRepeat() }

    fun addToQueue(track: Track) {
        viewModelScope.launch {
            NativeBridge.addToQueue(track).onSuccess { showMessage("Añadida a la cola") }
        }
    }

    fun playNext(track: Track) {
        viewModelScope.launch {
            NativeBridge.playNext(track).onSuccess { showMessage("Se reproducirá a continuación") }
        }
    }

    fun playUpcoming(index: Int) {
        ensureServiceRunning()
        viewModelScope.launch { NativeBridge.playUpcoming(index) }
    }

    fun setNowPlayingOpen(open: Boolean) {
        _uiState.update { it.copy(nowPlayingOpen = open) }
    }

    fun setSettingsOpen(open: Boolean) {
        _uiState.update { it.copy(settingsOpen = open) }
    }

    fun refreshEqualizer() {
        viewModelScope.launch {
            NativeBridge.getEqualizer().onSuccess { eq ->
                _uiState.update { it.copy(eqState = eq) }
            }
        }
    }

    fun updateEqualizer(
        enabled: Boolean = _uiState.value.eqState.enabled,
        gains: List<Float> = _uiState.value.eqState.gains,
        preampAuto: Boolean = _uiState.value.eqState.preampAuto,
        preampDb: Float = _uiState.value.eqState.preampDb,
        effectIndex: Int = _uiState.value.eqState.effectIndex,
    ) {
        _uiState.update {
            it.copy(
                eqState = it.eqState.copy(
                    enabled = enabled,
                    gains = gains,
                    preampAuto = preampAuto,
                    preampDb = preampDb,
                    effectIndex = effectIndex,
                )
            )
        }
        viewModelScope.launch {
            NativeBridge.setEqualizer(enabled, gains, preampAuto, preampDb, effectIndex)
                .onSuccess { eq -> _uiState.update { it.copy(eqState = eq) } }
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            NativeBridge.clearCache().onSuccess {
                showMessage("Caché de audio vaciada")
            }.onFailure { err ->
                showMessage("Error al limpiar caché: ${err.message}")
            }
        }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }
}
