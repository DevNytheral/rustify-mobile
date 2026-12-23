import Foundation
import SwiftUI

@MainActor
final class RustifyStore: ObservableObject {
    @Published var isInitializing = true
    @Published var isLoggedIn = false
    @Published var username: String?
    @Published var profile: UserProfile?

    @Published var deviceLogin: DeviceLoginInfo?
    @Published var loginStatusText: String?
    @Published var isRequestingCode = false

    @Published var homeData: HomeData?
    @Published var activeFacet: String = ""
    @Published var isLoadingHome = false

    @Published var searchQuery: String = ""
    @Published var searchData: SearchData?
    @Published var isSearching = false

    @Published var libraryItems: [LibraryItem] = []
    @Published var isLoadingLibrary = false

    @Published var likedCache: PlaylistPage?
    @Published var likedTrackUris: Set<String> = []

    @Published var playerState: PlayerState = .empty
    @Published var currentLyrics: LyricsData?
    @Published var isLoadingLyrics = false
    @Published var eqState: EqState = .default

    @Published var bannerError: String?
    @Published var showNowPlaying = false
    @Published var showEqualizer = false
    @Published var showSettings = false

    private let bridge = RustifyBridge.shared
    private let audio = AudioSessionManager.shared
    private var pollTask: Task<Void, Never>?
    private var loginPollTask: Task<Void, Never>?
    private var lastLyricsTrackUri: String?
    private var lastErrorSerial: UInt64 = 0

    init() {
        setupAudioCallbacks()
        Task {
            await bootstrap()
        }
    }

    deinit {
        pollTask?.cancel()
        loginPollTask?.cancel()
    }

    private func setupAudioCallbacks() {
        audio.onPlay = { [weak self] in
            Task { @MainActor in await self?.setPaused(false) }
        }
        audio.onPause = { [weak self] in
            Task { @MainActor in await self?.setPaused(true) }
        }
        audio.onTogglePause = { [weak self] in
            Task { @MainActor in await self?.togglePause() }
        }
        audio.onNext = { [weak self] in
            Task { @MainActor in await self?.next() }
        }
        audio.onPrevious = { [weak self] in
            Task { @MainActor in await self?.previous() }
        }
        audio.onSeek = { [weak self] ms in
            Task { @MainActor in await self?.seekMs(ms) }
        }
    }

    func bootstrap() async {
        isInitializing = true
        audio.configure()

        let baseDir = FileManager.default
            .urls(for: .applicationSupportDirectory, in: .userDomainMask)
            .first?
            .appendingPathComponent("rustify", isDirectory: true)
            ?? FileManager.default.temporaryDirectory.appendingPathComponent("rustify", isDirectory: true)
        try? FileManager.default.createDirectory(at: baseDir, withIntermediateDirectories: true)

        let locale = Locale.preferredLanguages.first ?? "es-CO"
        do {
            let initRes = try await bridge.initialize(dataDir: baseDir.path, locale: locale)
            eqState = initRes.eq
            isLoggedIn = initRes.loggedIn
            username = initRes.username
            if initRes.loggedIn {
                await onSignedIn()
            }
        } catch {
            bannerError = error.localizedDescription
        }
        isInitializing = false
    }

    private func onSignedIn() async {
        loginPollTask?.cancel()
        deviceLogin = nil
        loginStatusText = nil
        startPlayerPolling()
        async let p: Void = loadProfile()
        async let h: Void = loadHome(facet: activeFacet)
        async let l: Void = loadLibrary()
        _ = await (p, h, l)
    }

    // MARK: - Login / Logout

    func startDeviceLogin() async {
        isRequestingCode = true
        loginStatusText = nil
        bannerError = nil
        do {
            let info = try await bridge.startDeviceLogin()
            deviceLogin = info
            loginStatusText = "Esperando autorización en Spotify..."
            beginLoginPolling(info: info)
        } catch {
            bannerError = error.localizedDescription
        }
        isRequestingCode = false
    }

    func cancelDeviceLogin() {
        loginPollTask?.cancel()
        deviceLogin = nil
        loginStatusText = nil
    }

    private func beginLoginPolling(info: DeviceLoginInfo) {
        loginPollTask?.cancel()
        let intervalNs = UInt64(max(2, info.interval)) * 1_000_000_000
        loginPollTask = Task { [weak self] in
            guard let self = self else { return }
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: intervalNs)
                if Task.isCancelled { break }
                do {
                    let poll = try await self.bridge.pollDeviceLogin(deviceCode: info.deviceCode)
                    switch poll.status {
                    case "approved":
                        self.isLoggedIn = true
                        self.username = poll.username
                        await self.onSignedIn()
                        return
                    case "expired":
                        self.loginStatusText = "El código expiró. Genera uno nuevo."
                        self.deviceLogin = nil
                        return
                    case "denied":
                        self.loginStatusText = "Acceso denegado en Spotify."
                        self.deviceLogin = nil
                        return
                    default:
                        self.loginStatusText = "Esperando autorización en Spotify..."
                    }
                } catch {
                    self.loginStatusText = "Reintentando conexión..."
                }
            }
        }
    }

    func logout() async {
        pollTask?.cancel()
        loginPollTask?.cancel()
        do {
            _ = try await bridge.logout()
        } catch {
            bannerError = error.localizedDescription
        }
        isLoggedIn = false
        username = nil
        profile = nil
        homeData = nil
        searchData = nil
        libraryItems = []
        likedCache = nil
        likedTrackUris = []
        playerState = .empty
        currentLyrics = nil
        lastLyricsTrackUri = nil
        showNowPlaying = false
        showSettings = false
        showEqualizer = false
        audio.updateNowPlaying(state: .empty)
    }

    // MARK: - Data Loading

    func loadProfile() async {
        do {
            profile = try await bridge.getProfile()
            if let name = profile?.username, !name.isEmpty {
                username = name
            }
        } catch {
            // Keep existing username if profile request fails transiently.
        }
    }

    func loadHome(facet: String = "") async {
        activeFacet = facet
        isLoadingHome = true
        do {
            homeData = try await bridge.loadHome(facet: facet)
        } catch {
            bannerError = error.localizedDescription
        }
        isLoadingHome = false
    }

    func performSearch() async {
        let trimmed = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            searchData = nil
            return
        }
        isSearching = true
        do {
            let data = try await bridge.search(query: trimmed)
            searchData = data
            await refreshLikedStatuses(tracks: data.tracks)
        } catch {
            bannerError = error.localizedDescription
        }
        isSearching = false
    }

    func loadLibrary() async {
        isLoadingLibrary = true
        do {
            libraryItems = try await bridge.loadLibrary()
        } catch {
            bannerError = error.localizedDescription
        }
        isLoadingLibrary = false
    }

    func fetchLikedSongs() async throws -> PlaylistPage {
        let page = try await bridge.loadLikedSongs()
        likedCache = page
        for track in page.tracks {
            likedTrackUris.insert(track.uri)
        }
        return page
    }

    func fetchPlaylist(uri: String) async throws -> PlaylistPage {
        let page = try await bridge.loadPlaylist(uri: uri)
        await refreshLikedStatuses(tracks: page.tracks)
        return page
    }

    func fetchAlbum(uri: String) async throws -> AlbumPage {
        let page = try await bridge.loadAlbum(uri: uri)
        await refreshLikedStatuses(tracks: page.tracks)
        return page
    }

    func fetchArtist(uri: String) async throws -> ArtistPage {
        let page = try await bridge.loadArtist(uri: uri)
        await refreshLikedStatuses(tracks: page.topTracks)
        return page
    }

    func refreshLikedStatuses(tracks: [Track]) async {
        let uris = Array(Set(tracks.map(\.uri))).prefix(50)
        guard !uris.isEmpty else { return }
        if let res = try? await bridge.checkLiked(uris: Array(uris)) {
            for item in res {
                if item.liked {
                    likedTrackUris.insert(item.uri)
                } else {
                    likedTrackUris.remove(item.uri)
                }
            }
        }
    }

    func toggleLike(trackUri: String) async {
        let shouldLike = !likedTrackUris.contains(trackUri)
        if shouldLike {
            likedTrackUris.insert(trackUri)
        } else {
            likedTrackUris.remove(trackUri)
        }
        do {
            _ = try await bridge.toggleLike(trackUri: trackUri, like: shouldLike)
        } catch {
            if shouldLike {
                likedTrackUris.remove(trackUri)
            } else {
                likedTrackUris.insert(trackUri)
            }
            bannerError = error.localizedDescription
        }
    }

    // MARK: - Player Polling & Controls

    private func startPlayerPolling() {
        pollTask?.cancel()
        pollTask = Task { [weak self] in
            guard let self = self else { return }
            while !Task.isCancelled {
                if let st = try? await self.bridge.getPlayerState() {
                    self.playerState = st
                    self.audio.updateNowPlaying(state: st)

                    if let err = st.error, !err.isEmpty, st.errorSerial != self.lastErrorSerial {
                        self.lastErrorSerial = st.errorSerial
                        self.bannerError = err
                    }

                    let trackUri = st.nowPlaying?.uri
                    if trackUri != self.lastLyricsTrackUri {
                        self.lastLyricsTrackUri = trackUri
                        self.currentLyrics = nil
                        if let uri = trackUri {
                            Task { await self.loadLyrics(for: uri) }
                        }
                    }
                }
                try? await Task.sleep(nanoseconds: 500_000_000)
            }
        }
    }

    private func loadLyrics(for trackUri: String) async {
        isLoadingLyrics = true
        do {
            let lyrics = try await bridge.loadLyrics(trackUri: trackUri)
            if lastLyricsTrackUri == trackUri {
                currentLyrics = lyrics
            }
        } catch {
            if lastLyricsTrackUri == trackUri {
                currentLyrics = nil
            }
        }
        isLoadingLyrics = false
    }

    func playContext(label: String, uri: String, tracks: [Track], startIndex: Int) async {
        audio.activateSession()
        do {
            _ = try await bridge.playContext(label: label, uri: uri, tracks: tracks, startIndex: startIndex)
        } catch {
            bannerError = error.localizedDescription
        }
    }

    func playTrack(_ track: Track) async {
        audio.activateSession()
        do {
            _ = try await bridge.playTrack(track)
        } catch {
            bannerError = error.localizedDescription
        }
    }

    func togglePause() async {
        audio.activateSession()
        do { _ = try await bridge.togglePause() } catch { bannerError = error.localizedDescription }
    }

    func setPaused(_ paused: Bool) async {
        if !paused { audio.activateSession() }
        do { _ = try await bridge.setPaused(paused) } catch { bannerError = error.localizedDescription }
    }

    func next() async {
        do { _ = try await bridge.next() } catch { bannerError = error.localizedDescription }
    }

    func previous() async {
        do { _ = try await bridge.previous() } catch { bannerError = error.localizedDescription }
    }

    func seekMs(_ ms: UInt64) async {
        do { _ = try await bridge.seekMs(ms) } catch { bannerError = error.localizedDescription }
    }

    func setVolume(_ volume: Float) async {
        do { _ = try await bridge.setVolume(volume) } catch { bannerError = error.localizedDescription }
    }

    func toggleShuffle() async {
        do { _ = try await bridge.toggleShuffle() } catch { bannerError = error.localizedDescription }
    }

    func cycleRepeat() async {
        do { _ = try await bridge.cycleRepeat() } catch { bannerError = error.localizedDescription }
    }

    func addToQueue(_ track: Track) async {
        do { _ = try await bridge.addToQueue(track) } catch { bannerError = error.localizedDescription }
    }

    func playNext(_ track: Track) async {
        do { _ = try await bridge.playNext(track) } catch { bannerError = error.localizedDescription }
    }

    func playUpcoming(index: Int) async {
        do { _ = try await bridge.playUpcoming(index: index) } catch { bannerError = error.localizedDescription }
    }

    func updateEqualizer(enabled: Bool, gains: [Float], preampAuto: Bool, preampDb: Float, effectIndex: Int) async {
        do {
            eqState = try await bridge.setEqualizer(
                enabled: enabled,
                gains: gains,
                preampAuto: preampAuto,
                preampDb: preampDb,
                effectIndex: effectIndex
            )
        } catch {
            bannerError = error.localizedDescription
        }
    }

    func clearCache() async -> Bool {
        do {
            return try await bridge.clearCache()
        } catch {
            bannerError = error.localizedDescription
            return false
        }
    }
}
