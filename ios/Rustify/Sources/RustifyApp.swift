import SwiftUI

@main
struct RustifyApp: App {
    @StateObject private var store = RustifyStore()

    var body: some Scene {
        WindowGroup {
            RootView(store: store)
                .preferredColorScheme(.dark)
                .tint(RustifyTheme.accent)
        }
    }
}

struct RootView: View {
    @ObservedObject var store: RustifyStore
    @State private var selectedTab: Int = 0
    @State private var homePath = NavigationPath()
    @State private var searchPath = NavigationPath()
    @State private var libraryPath = NavigationPath()

    var body: some View {
        ZStack {
            RustifyTheme.background.ignoresSafeArea()

            if store.isInitializing {
                VStack(spacing: 14) {
                    ProgressView().tint(RustifyTheme.accent)
                    Text("Iniciando motor Rustify...")
                        .font(.subheadline)
                        .foregroundColor(RustifyTheme.textSecondary)
                }
            } else if !store.isLoggedIn {
                LoginView(store: store)
            } else {
                ZStack(alignment: .bottom) {
                    TabView(selection: $selectedTab) {
                        NavigationStack(path: $homePath) {
                            HomeView(store: store) { dest in homePath.append(dest) }
                                .navigationDestination(for: BrowseDestination.self) { dest in
                                    destinationView(dest, path: $homePath)
                                }
                        }
                        .tabItem {
                            Label("Inicio", systemImage: "house.fill")
                        }
                        .tag(0)

                        NavigationStack(path: $searchPath) {
                            SearchView(store: store) { dest in searchPath.append(dest) }
                                .navigationDestination(for: BrowseDestination.self) { dest in
                                    destinationView(dest, path: $searchPath)
                                }
                        }
                        .tabItem {
                            Label("Buscar", systemImage: "magnifyingglass")
                        }
                        .tag(1)

                        NavigationStack(path: $libraryPath) {
                            LibraryView(store: store) { dest in libraryPath.append(dest) }
                                .navigationDestination(for: BrowseDestination.self) { dest in
                                    destinationView(dest, path: $libraryPath)
                                }
                        }
                        .tabItem {
                            Label("Biblioteca", systemImage: "books.vertical.fill")
                        }
                        .tag(2)
                    }

                    if store.playerState.nowPlaying != nil {
                        MiniPlayerBar(
                            state: store.playerState,
                            onTap: { store.showNowPlaying = true },
                            onTogglePause: { Task { await store.togglePause() } },
                            onNext: { Task { await store.next() } }
                        )
                        .padding(.bottom, 52)
                    }
                }
            }
        }
        .sheet(isPresented: $store.showNowPlaying) {
            NowPlayingSheet(store: store)
        }
        .sheet(isPresented: $store.showEqualizer) {
            EqualizerSheet(store: store)
        }
        .sheet(isPresented: $store.showSettings) {
            SettingsSheet(store: store)
        }
        .alert(
            "Aviso",
            isPresented: Binding(
                get: { store.bannerError != nil },
                set: { if !$0 { store.bannerError = nil } }
            )
        ) {
            Button("OK", role: .cancel) { store.bannerError = nil }
        } message: {
            Text(store.bannerError ?? "")
        }
    }

    @ViewBuilder
    private func destinationView(_ dest: BrowseDestination, path: Binding<NavigationPath>) -> some View {
        switch dest {
        case .likedSongs:
            PlaylistDetailView(store: store, uri: nil) { next in path.wrappedValue.append(next) }
        case .playlist(let uri):
            PlaylistDetailView(store: store, uri: uri) { next in path.wrappedValue.append(next) }
        case .album(let uri):
            AlbumDetailView(store: store, uri: uri) { next in path.wrappedValue.append(next) }
        case .artist(let uri):
            ArtistDetailView(store: store, uri: uri) { next in path.wrappedValue.append(next) }
        }
    }
}
