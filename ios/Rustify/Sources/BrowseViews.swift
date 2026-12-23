import SwiftUI

struct HomeView: View {
    @ObservedObject var store: RustifyStore
    let onNavigate: (BrowseDestination) -> Void

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 20) {
                HStack {
                    Text(store.homeData?.greeting.isEmpty == false ? store.homeData!.greeting : "Inicio")
                        .font(.title2.bold())
                        .foregroundColor(.white)
                    Spacer()
                    Button { store.showEqualizer = true } label: {
                        Image(systemName: "slider.vertical.3")
                            .font(.title3)
                            .foregroundColor(store.eqState.enabled ? RustifyTheme.accent : .white)
                    }
                    .padding(.trailing, 8)
                    Button { store.showSettings = true } label: {
                        Image(systemName: "gearshape.fill")
                            .font(.title3)
                            .foregroundColor(.white)
                    }
                }
                .padding(.horizontal)

                if let chips = store.homeData?.chips, !chips.isEmpty {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            facetChip(title: "Todo", facet: "")
                            ForEach(chips) { chip in
                                facetChip(title: chip.label, facet: chip.id)
                            }
                        }
                        .padding(.horizontal)
                    }
                }

                if store.isLoadingHome && store.homeData == nil {
                    HStack {
                        Spacer()
                        ProgressView().tint(RustifyTheme.accent).padding(.top, 60)
                        Spacer()
                    }
                } else if let sections = store.homeData?.sections {
                    ForEach(sections) { section in
                        if !section.cards.isEmpty {
                            VStack(alignment: .leading, spacing: 12) {
                                Text(section.title)
                                    .font(.title3.bold())
                                    .foregroundColor(.white)
                                    .padding(.horizontal)

                                ScrollView(.horizontal, showsIndicators: false) {
                                    LazyHStack(alignment: .top, spacing: 14) {
                                        ForEach(section.cards) { card in
                                            Button {
                                                openCard(card)
                                            } label: {
                                                MediaCardView(card: card)
                                            }
                                            .buttonStyle(.plain)
                                        }
                                    }
                                    .padding(.horizontal)
                                }
                            }
                        }
                    }
                }
            }
            .padding(.top, 8)
            .padding(.bottom, 100)
        }
        .background(RustifyTheme.background.ignoresSafeArea())
        .refreshable {
            await store.loadHome(facet: store.activeFacet)
        }
    }

    private func facetChip(title: String, facet: String) -> some View {
        let selected = store.activeFacet == facet
        return Button {
            Task { await store.loadHome(facet: facet) }
        } label: {
            Text(title)
                .font(.subheadline.weight(.medium))
                .foregroundColor(selected ? .black : .white)
                .padding(.horizontal, 14)
                .padding(.vertical, 7)
                .background(selected ? RustifyTheme.accent : RustifyTheme.surfaceElevated)
                .clipShape(Capsule())
        }
        .buttonStyle(.plain)
    }

    private func openCard(_ card: Card) {
        if let track = card.track {
            Task { await store.playTrack(track) }
            return
        }
        switch card.kind {
        case "album":
            onNavigate(.album(uri: card.uri))
        case "artist":
            onNavigate(.artist(uri: card.uri))
        case "playlist":
            onNavigate(.playlist(uri: card.uri))
        default:
            break
        }
    }
}

struct SearchView: View {
    @ObservedObject var store: RustifyStore
    let onNavigate: (BrowseDestination) -> Void

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 18) {
                if store.isSearching {
                    HStack {
                        Spacer()
                        ProgressView().tint(RustifyTheme.accent).padding(.top, 40)
                        Spacer()
                    }
                } else if let data = store.searchData {
                    if let topCard = data.topCard {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("Resultado principal")
                                .font(.headline)
                                .foregroundColor(.white)
                            Button { openCard(topCard) } label: {
                                HStack(spacing: 14) {
                                    ArtworkView(
                                        url: topCard.artUrl,
                                        size: 68,
                                        cornerRadius: 10,
                                        round: topCard.round || topCard.kind == "artist"
                                    )
                                    VStack(alignment: .leading, spacing: 4) {
                                        Text(topCard.title)
                                            .font(.title3.bold())
                                            .foregroundColor(.white)
                                            .lineLimit(1)
                                        Text(topCard.subtitle)
                                            .font(.subheadline)
                                            .foregroundColor(RustifyTheme.textSecondary)
                                            .lineLimit(1)
                                    }
                                    Spacer()
                                }
                                .padding(12)
                                .background(RustifyTheme.surface)
                                .cornerRadius(14)
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(.horizontal)
                    } else if let topTrack = data.topTrack {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("Resultado principal")
                                .font(.headline)
                                .foregroundColor(.white)
                            TrackRowView(
                                track: topTrack,
                                isCurrent: store.playerState.nowPlaying?.uri == topTrack.uri,
                                isLiked: store.likedTrackUris.contains(topTrack.uri),
                                onTap: { Task { await store.playTrack(topTrack) } },
                                onToggleLike: { Task { await store.toggleLike(trackUri: topTrack.uri) } },
                                onPlayNext: { Task { await store.playNext(topTrack) } },
                                onAddToQueue: { Task { await store.addToQueue(topTrack) } },
                                onOpenAlbum: { onNavigate(.album(uri: $0)) },
                                onOpenArtist: { onNavigate(.artist(uri: $0)) }
                            )
                        }
                        .padding(.horizontal)
                    }

                    if !data.tracks.isEmpty {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("Canciones")
                                .font(.headline)
                                .foregroundColor(.white)
                                .padding(.horizontal)
                            ForEach(Array(data.tracks.enumerated()), id: \.element.uri) { index, track in
                                TrackRowView(
                                    track: track,
                                    isCurrent: store.playerState.nowPlaying?.uri == track.uri,
                                    isLiked: store.likedTrackUris.contains(track.uri),
                                    onTap: {
                                        Task {
                                            await store.playContext(
                                                label: "Búsqueda: \(data.query)",
                                                uri: "spotify:search:\(data.query)",
                                                tracks: data.tracks,
                                                startIndex: index
                                            )
                                        }
                                    },
                                    onToggleLike: { Task { await store.toggleLike(trackUri: track.uri) } },
                                    onPlayNext: { Task { await store.playNext(track) } },
                                    onAddToQueue: { Task { await store.addToQueue(track) } },
                                    onOpenAlbum: { onNavigate(.album(uri: $0)) },
                                    onOpenArtist: { onNavigate(.artist(uri: $0)) }
                                )
                                .padding(.horizontal)
                            }
                        }
                    }

                    cardShelf(title: "Álbumes", cards: data.albums)
                    cardShelf(title: "Artistas", cards: data.artists)
                    cardShelf(title: "Playlists", cards: data.playlists)
                } else {
                    VStack(spacing: 12) {
                        Image(systemName: "magnifyingglass")
                            .font(.system(size: 40))
                            .foregroundColor(RustifyTheme.textSecondary)
                        Text("Busca canciones, artistas, álbumes o playlists")
                            .font(.subheadline)
                            .foregroundColor(RustifyTheme.textSecondary)
                            .multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.top, 90)
                }
            }
            .padding(.bottom, 100)
        }
        .background(RustifyTheme.background.ignoresSafeArea())
        .navigationTitle("Buscar")
        .searchable(text: $store.searchQuery, prompt: "Canciones, artistas, álbumes...")
        .onSubmit(of: .search) {
            Task { await store.performSearch() }
        }
    }

    @ViewBuilder
    private func cardShelf(title: String, cards: [Card]) -> some View {
        if !cards.isEmpty {
            VStack(alignment: .leading, spacing: 10) {
                Text(title)
                    .font(.headline)
                    .foregroundColor(.white)
                    .padding(.horizontal)
                ScrollView(.horizontal, showsIndicators: false) {
                    LazyHStack(alignment: .top, spacing: 14) {
                        ForEach(cards) { card in
                            Button { openCard(card) } label: {
                                MediaCardView(card: card, width: 136)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal)
                }
            }
        }
    }

    private func openCard(_ card: Card) {
        if let track = card.track {
            Task { await store.playTrack(track) }
            return
        }
        switch card.kind {
        case "album": onNavigate(.album(uri: card.uri))
        case "artist": onNavigate(.artist(uri: card.uri))
        case "playlist": onNavigate(.playlist(uri: card.uri))
        default: break
        }
    }
}

struct LibraryView: View {
    @ObservedObject var store: RustifyStore
    let onNavigate: (BrowseDestination) -> Void

    var body: some View {
        List {
            Button {
                onNavigate(.likedSongs)
            } label: {
                HStack(spacing: 12) {
                    ZStack {
                        LinearGradient(
                            colors: [Color.purple, Color.blue.opacity(0.85)],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                        Image(systemName: "heart.fill")
                            .foregroundColor(.white)
                    }
                    .frame(width: 52, height: 52)
                    .cornerRadius(8)

                    VStack(alignment: .leading, spacing: 2) {
                        Text("Canciones que te gustan")
                            .font(.body.weight(.semibold))
                            .foregroundColor(.white)
                        Text("Playlist fijada")
                            .font(.caption)
                            .foregroundColor(RustifyTheme.textSecondary)
                    }
                }
                .padding(.vertical, 4)
            }
            .listRowBackground(RustifyTheme.background)

            ForEach(store.libraryItems.filter { $0.kind != "liked_songs" }) { item in
                Button {
                    openItem(item)
                } label: {
                    HStack(spacing: 12) {
                        ArtworkView(
                            url: item.artUrl,
                            size: 52,
                            cornerRadius: 8,
                            round: item.kind == "artist"
                        )
                        VStack(alignment: .leading, spacing: 2) {
                            Text(item.name)
                                .font(.body.weight(.medium))
                                .foregroundColor(.white)
                                .lineLimit(1)
                            HStack(spacing: 6) {
                                Text(item.subtitle.isEmpty ? item.kind.capitalized : item.subtitle)
                                    .font(.caption)
                                    .foregroundColor(RustifyTheme.textSecondary)
                                    .lineLimit(1)
                                if let count = item.count, count > 0 {
                                    Text("· \(count)")
                                        .font(.caption)
                                        .foregroundColor(RustifyTheme.textSecondary)
                                }
                            }
                        }
                    }
                    .padding(.vertical, 4)
                }
                .listRowBackground(RustifyTheme.background)
            }
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .background(RustifyTheme.background.ignoresSafeArea())
        .navigationTitle("Biblioteca")
        .refreshable {
            await store.loadLibrary()
        }
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                Button { store.showSettings = true } label: {
                    Image(systemName: "gearshape.fill")
                }
            }
        }
    }

    private func openItem(_ item: LibraryItem) {
        switch item.kind {
        case "liked_songs": onNavigate(.likedSongs)
        case "playlist": onNavigate(.playlist(uri: item.uri))
        case "album": onNavigate(.album(uri: item.uri))
        case "artist": onNavigate(.artist(uri: item.uri))
        default: break
        }
    }
}

struct PlaylistDetailView: View {
    @ObservedObject var store: RustifyStore
    let uri: String?
    let onNavigate: (BrowseDestination) -> Void

    @State private var page: PlaylistPage?
    @State private var isLoading = true
    @State private var errorMessage: String?

    var body: some View {
        ScrollView {
            if isLoading {
                ProgressView().tint(RustifyTheme.accent).padding(.top, 80)
            } else if let errorMessage = errorMessage {
                Text(errorMessage)
                    .foregroundColor(.red)
                    .padding()
            } else if let page = page {
                LazyVStack(alignment: .leading, spacing: 14) {
                    VStack(spacing: 12) {
                        if uri == nil {
                            ZStack {
                                LinearGradient(
                                    colors: [Color.purple, Color.blue],
                                    startPoint: .topLeading,
                                    endPoint: .bottomTrailing
                                )
                                Image(systemName: "heart.fill")
                                    .font(.system(size: 56))
                                    .foregroundColor(.white)
                            }
                            .frame(width: 190, height: 190)
                            .cornerRadius(16)
                        } else {
                            ArtworkView(url: page.artUrl, size: 190, cornerRadius: 16)
                        }

                        Text(page.title)
                            .font(.title2.bold())
                            .foregroundColor(.white)
                            .multilineTextAlignment(.center)

                        if !page.description.isEmpty {
                            Text(page.description)
                                .font(.caption)
                                .foregroundColor(RustifyTheme.textSecondary)
                                .multilineTextAlignment(.center)
                                .lineLimit(3)
                        }

                        Text("\(page.owner) · \(page.tracks.count) canciones")
                            .font(.caption)
                            .foregroundColor(RustifyTheme.textSecondary)

                        Button {
                            guard !page.tracks.isEmpty else { return }
                            Task {
                                await store.playContext(label: page.title, uri: page.uri, tracks: page.tracks, startIndex: 0)
                            }
                        } label: {
                            Label("Reproducir", systemImage: "play.fill")
                                .font(.headline)
                                .foregroundColor(.black)
                                .padding(.horizontal, 28)
                                .padding(.vertical, 11)
                                .background(RustifyTheme.accent)
                                .clipShape(Capsule())
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .padding()

                    ForEach(Array(page.tracks.enumerated()), id: \.element.uri) { index, track in
                        TrackRowView(
                            track: track,
                            isCurrent: store.playerState.nowPlaying?.uri == track.uri,
                            isLiked: store.likedTrackUris.contains(track.uri),
                            onTap: {
                                Task {
                                    await store.playContext(label: page.title, uri: page.uri, tracks: page.tracks, startIndex: index)
                                }
                            },
                            onToggleLike: { Task { await store.toggleLike(trackUri: track.uri) } },
                            onPlayNext: { Task { await store.playNext(track) } },
                            onAddToQueue: { Task { await store.addToQueue(track) } },
                            onOpenAlbum: { onNavigate(.album(uri: $0)) },
                            onOpenArtist: { onNavigate(.artist(uri: $0)) }
                        )
                        .padding(.horizontal)
                    }
                }
                .padding(.bottom, 100)
            }
        }
        .background(RustifyTheme.background.ignoresSafeArea())
        .navigationBarTitleDisplayMode(.inline)
        .task {
            await load()
        }
    }

    private func load() async {
        isLoading = true
        errorMessage = nil
        do {
            if let uri = uri {
                page = try await store.fetchPlaylist(uri: uri)
            } else {
                page = try await store.fetchLikedSongs()
            }
        } catch {
            errorMessage = error.localizedDescription
        }
        isLoading = false
    }
}

struct AlbumDetailView: View {
    @ObservedObject var store: RustifyStore
    let uri: String
    let onNavigate: (BrowseDestination) -> Void

    @State private var page: AlbumPage?
    @State private var isLoading = true
    @State private var errorMessage: String?

    var body: some View {
        ScrollView {
            if isLoading {
                ProgressView().tint(RustifyTheme.accent).padding(.top, 80)
            } else if let errorMessage = errorMessage {
                Text(errorMessage).foregroundColor(.red).padding()
            } else if let page = page {
                LazyVStack(alignment: .leading, spacing: 14) {
                    VStack(spacing: 12) {
                        ArtworkView(url: page.artUrl, size: 200, cornerRadius: 16)
                        Text(page.title)
                            .font(.title2.bold())
                            .foregroundColor(.white)
                            .multilineTextAlignment(.center)
                        Text("\(page.artistNames) · \(page.year)")
                            .font(.subheadline)
                            .foregroundColor(RustifyTheme.textSecondary)

                        Button {
                            guard !page.tracks.isEmpty else { return }
                            Task {
                                await store.playContext(label: page.title, uri: page.uri, tracks: page.tracks, startIndex: 0)
                            }
                        } label: {
                            Label("Reproducir", systemImage: "play.fill")
                                .font(.headline)
                                .foregroundColor(.black)
                                .padding(.horizontal, 28)
                                .padding(.vertical, 11)
                                .background(RustifyTheme.accent)
                                .clipShape(Capsule())
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .padding()

                    ForEach(Array(page.tracks.enumerated()), id: \.element.uri) { index, track in
                        TrackRowView(
                            track: track,
                            isCurrent: store.playerState.nowPlaying?.uri == track.uri,
                            isLiked: store.likedTrackUris.contains(track.uri),
                            onTap: {
                                Task {
                                    await store.playContext(label: page.title, uri: page.uri, tracks: page.tracks, startIndex: index)
                                }
                            },
                            onToggleLike: { Task { await store.toggleLike(trackUri: track.uri) } },
                            onPlayNext: { Task { await store.playNext(track) } },
                            onAddToQueue: { Task { await store.addToQueue(track) } },
                            onOpenAlbum: { onNavigate(.album(uri: $0)) },
                            onOpenArtist: { onNavigate(.artist(uri: $0)) }
                        )
                        .padding(.horizontal)
                    }
                }
                .padding(.bottom, 100)
            }
        }
        .background(RustifyTheme.background.ignoresSafeArea())
        .navigationBarTitleDisplayMode(.inline)
        .task {
            isLoading = true
            do {
                page = try await store.fetchAlbum(uri: uri)
            } catch {
                errorMessage = error.localizedDescription
            }
            isLoading = false
        }
    }
}

struct ArtistDetailView: View {
    @ObservedObject var store: RustifyStore
    let uri: String
    let onNavigate: (BrowseDestination) -> Void

    @State private var page: ArtistPage?
    @State private var isLoading = true
    @State private var errorMessage: String?

    var body: some View {
        ScrollView {
            if isLoading {
                ProgressView().tint(RustifyTheme.accent).padding(.top, 80)
            } else if let errorMessage = errorMessage {
                Text(errorMessage).foregroundColor(.red).padding()
            } else if let page = page {
                LazyVStack(alignment: .leading, spacing: 18) {
                    VStack(spacing: 12) {
                        ArtworkView(url: page.artUrl ?? page.headerArtUrl, size: 170, cornerRadius: 85, round: true)
                        HStack(spacing: 6) {
                            Text(page.name)
                                .font(.title.bold())
                                .foregroundColor(.white)
                            if page.verified {
                                Image(systemName: "checkmark.seal.fill")
                                    .foregroundColor(.blue)
                            }
                        }
                        if page.monthlyListeners > 0 {
                            Text("\(formatCount(page.monthlyListeners)) oyentes mensuales")
                                .font(.caption)
                                .foregroundColor(RustifyTheme.textSecondary)
                        }
                        Button {
                            guard !page.topTracks.isEmpty else { return }
                            Task {
                                await store.playContext(label: page.name, uri: page.uri, tracks: page.topTracks, startIndex: 0)
                            }
                        } label: {
                            Label("Reproducir populares", systemImage: "play.fill")
                                .font(.headline)
                                .foregroundColor(.black)
                                .padding(.horizontal, 24)
                                .padding(.vertical, 11)
                                .background(RustifyTheme.accent)
                                .clipShape(Capsule())
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .padding()

                    if !page.topTracks.isEmpty {
                        VStack(alignment: .leading, spacing: 6) {
                            Text("Populares")
                                .font(.headline)
                                .foregroundColor(.white)
                                .padding(.horizontal)
                            ForEach(Array(page.topTracks.enumerated()), id: \.element.uri) { index, track in
                                TrackRowView(
                                    track: track,
                                    isCurrent: store.playerState.nowPlaying?.uri == track.uri,
                                    isLiked: store.likedTrackUris.contains(track.uri),
                                    onTap: {
                                        Task {
                                            await store.playContext(label: page.name, uri: page.uri, tracks: page.topTracks, startIndex: index)
                                        }
                                    },
                                    onToggleLike: { Task { await store.toggleLike(trackUri: track.uri) } },
                                    onPlayNext: { Task { await store.playNext(track) } },
                                    onAddToQueue: { Task { await store.addToQueue(track) } },
                                    onOpenAlbum: { onNavigate(.album(uri: $0)) },
                                    onOpenArtist: { onNavigate(.artist(uri: $0)) }
                                )
                                .padding(.horizontal)
                            }
                        }
                    }

                    discographyShelf(title: "Álbumes", cards: page.albums)
                    discographyShelf(title: "Sencillos y EPs", cards: page.singles)

                    if !page.bio.isEmpty {
                        VStack(alignment: .leading, spacing: 6) {
                            Text("Acerca de")
                                .font(.headline)
                                .foregroundColor(.white)
                            Text(page.bio)
                                .font(.caption)
                                .foregroundColor(RustifyTheme.textSecondary)
                        }
                        .padding(.horizontal)
                    }
                }
                .padding(.bottom, 100)
            }
        }
        .background(RustifyTheme.background.ignoresSafeArea())
        .navigationBarTitleDisplayMode(.inline)
        .task {
            isLoading = true
            do {
                page = try await store.fetchArtist(uri: uri)
            } catch {
                errorMessage = error.localizedDescription
            }
            isLoading = false
        }
    }

    @ViewBuilder
    private func discographyShelf(title: String, cards: [Card]) -> some View {
        if !cards.isEmpty {
            VStack(alignment: .leading, spacing: 10) {
                Text(title)
                    .font(.headline)
                    .foregroundColor(.white)
                    .padding(.horizontal)
                ScrollView(.horizontal, showsIndicators: false) {
                    LazyHStack(alignment: .top, spacing: 14) {
                        ForEach(cards) { card in
                            Button { onNavigate(.album(uri: card.uri)) } label: {
                                MediaCardView(card: card, width: 136)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal)
                }
            }
        }
    }
}
