import SwiftUI

struct NowPlayingSheet: View {
    @ObservedObject var store: RustifyStore
    @Environment(\.dismiss) private var dismiss

    @State private var activePanel: Int = 0
    @State private var isDraggingSeek = false
    @State private var seekValue: Double = 0
    @State private var volumeValue: Double = 0.8

    var body: some View {
        let state = store.playerState
        let track = state.nowPlaying

        NavigationStack {
            VStack(spacing: 16) {
                Picker("Vista", selection: $activePanel) {
                    Text("Portada").tag(0)
                    Text("Letras").tag(1)
                    Text("Cola").tag(2)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal)

                Group {
                    switch activePanel {
                    case 1:
                        lyricsPanel(state: state)
                    case 2:
                        queuePanel(state: state)
                    default:
                        artworkPanel(track: track, state: state)
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)

                if let track = track {
                    VStack(spacing: 12) {
                        HStack {
                            VStack(alignment: .leading, spacing: 3) {
                                Text(track.title)
                                    .font(.title3.bold())
                                    .foregroundColor(.white)
                                    .lineLimit(1)
                                Text(track.artistNames)
                                    .font(.subheadline)
                                    .foregroundColor(RustifyTheme.textSecondary)
                                    .lineLimit(1)
                            }
                            Spacer()
                            Button {
                                Task { await store.toggleLike(trackUri: track.uri) }
                            } label: {
                                let liked = store.likedTrackUris.contains(track.uri)
                                Image(systemName: liked ? "heart.fill" : "heart")
                                    .font(.title2)
                                    .foregroundColor(liked ? RustifyTheme.accent : .white)
                            }
                        }

                        VStack(spacing: 4) {
                            let duration = max(1.0, Double(state.durationMs))
                            Slider(
                                value: Binding(
                                    get: { isDraggingSeek ? seekValue : min(duration, Double(state.positionMs)) },
                                    set: { seekValue = $0 }
                                ),
                                in: 0...duration,
                                onEditingChanged: { editing in
                                    isDraggingSeek = editing
                                    if !editing {
                                        Task { await store.seekMs(UInt64(max(0, seekValue))) }
                                    }
                                }
                            )
                            .tint(RustifyTheme.accent)

                            HStack {
                                Text(formatMs(UInt64(max(0, isDraggingSeek ? seekValue : Double(state.positionMs)))))
                                Spacer()
                                if !state.formatLabel.isEmpty {
                                    Text(state.formatLabel)
                                        .padding(.horizontal, 6)
                                        .padding(.vertical, 2)
                                        .background(RustifyTheme.surfaceElevated)
                                        .cornerRadius(4)
                                }
                                Spacer()
                                Text(formatMs(state.durationMs))
                            }
                            .font(.caption2.monospacedDigit())
                            .foregroundColor(RustifyTheme.textSecondary)
                        }

                        HStack(spacing: 24) {
                            Button { Task { await store.toggleShuffle() } } label: {
                                Image(systemName: "shuffle")
                                    .font(.title3)
                                    .foregroundColor(state.shuffle ? RustifyTheme.accent : RustifyTheme.textSecondary)
                            }
                            Button { Task { await store.previous() } } label: {
                                Image(systemName: "backward.fill")
                                    .font(.title2)
                                    .foregroundColor(.white)
                            }
                            Button { Task { await store.togglePause() } } label: {
                                ZStack {
                                    Circle()
                                        .fill(Color.white)
                                        .frame(width: 66, height: 66)
                                    if state.audioLoading {
                                        ProgressView().tint(.black)
                                    } else {
                                        Image(systemName: (state.playing && !state.paused) ? "pause.fill" : "play.fill")
                                            .font(.title)
                                            .foregroundColor(.black)
                                    }
                                }
                            }
                            Button { Task { await store.next() } } label: {
                                Image(systemName: "forward.fill")
                                    .font(.title2)
                                    .foregroundColor(.white)
                            }
                            Button { Task { await store.cycleRepeat() } } label: {
                                let icon = state.repeatMode == "track" ? "repeat.1" : "repeat"
                                Image(systemName: icon)
                                    .font(.title3)
                                    .foregroundColor(state.repeatMode == "off" ? RustifyTheme.textSecondary : RustifyTheme.accent)
                            }
                        }

                        HStack(spacing: 10) {
                            Image(systemName: "speaker.fill")
                                .font(.caption)
                                .foregroundColor(RustifyTheme.textSecondary)
                            Slider(
                                value: $volumeValue,
                                in: 0...1,
                                onEditingChanged: { editing in
                                    if !editing {
                                        Task { await store.setVolume(Float(volumeValue)) }
                                    }
                                }
                            )
                            .tint(.white)
                            Image(systemName: "speaker.wave.3.fill")
                                .font(.caption)
                                .foregroundColor(RustifyTheme.textSecondary)
                        }
                    }
                    .padding(.horizontal, 22)
                    .padding(.bottom, 16)
                }
            }
            .background(RustifyTheme.background.ignoresSafeArea())
            .navigationTitle(state.contextLabel.isEmpty ? "Reproduciendo" : state.contextLabel)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button { dismiss() } label: {
                        Image(systemName: "chevron.down")
                    }
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button { store.showEqualizer = true } label: {
                        Image(systemName: "slider.vertical.3")
                            .foregroundColor(store.eqState.enabled ? RustifyTheme.accent : .white)
                    }
                }
            }
            .onAppear {
                volumeValue = Double(state.volume)
            }
            .onChange(of: state.volume) { newVol in
                volumeValue = Double(newVol)
            }
        }
    }

    private func artworkPanel(track: Track?, state: PlayerState) -> some View {
        VStack {
            Spacer()
            ArtworkView(url: track?.largeArtUrl ?? track?.artUrl, size: 280, cornerRadius: 20)
                .shadow(color: .black.opacity(0.6), radius: 24, y: 12)
            Spacer()
        }
    }

    private func lyricsPanel(state: PlayerState) -> some View {
        Group {
            if store.isLoadingLyrics {
                ProgressView().tint(RustifyTheme.accent)
            } else if let lyrics = store.currentLyrics, !lyrics.lines.isEmpty {
                let activeIndex = activeLyricIndex(lines: lyrics.lines, positionMs: state.positionMs, synced: lyrics.isSynced)
                ScrollViewReader { proxy in
                    ScrollView {
                        LazyVStack(alignment: lyrics.isRtl ? .trailing : .leading, spacing: 14) {
                            ForEach(Array(lyrics.lines.enumerated()), id: \.offset) { index, line in
                                let isCurrent = index == activeIndex
                                Text(line.words.isEmpty ? "♪" : line.words)
                                    .font(isCurrent ? .title3.bold() : .body.weight(.medium))
                                    .foregroundColor(isCurrent ? .white : RustifyTheme.textSecondary.opacity(0.7))
                                    .frame(maxWidth: .infinity, alignment: lyrics.isRtl ? .trailing : .leading)
                                    .id(index)
                                    .onTapGesture {
                                        if lyrics.isSynced {
                                            Task { await store.seekMs(line.startMs) }
                                        }
                                    }
                            }
                            if let provider = lyrics.provider {
                                Text("Letras: \(provider)")
                                    .font(.caption2)
                                    .foregroundColor(RustifyTheme.textSecondary.opacity(0.6))
                                    .padding(.top, 12)
                            }
                        }
                        .padding(20)
                    }
                    .onChange(of: activeIndex) { idx in
                        if let idx = idx {
                            withAnimation(.easeInOut(duration: 0.25)) {
                                proxy.scrollTo(idx, anchor: .center)
                            }
                        }
                    }
                }
            } else {
                Text("Letras no disponibles para esta canción.")
                    .font(.subheadline)
                    .foregroundColor(RustifyTheme.textSecondary)
            }
        }
    }

    private func activeLyricIndex(lines: [LyricLine], positionMs: UInt64, synced: Bool) -> Int? {
        guard synced else { return nil }
        var match: Int?
        for (i, line) in lines.enumerated() {
            if line.startMs <= positionMs {
                match = i
            } else {
                break
            }
        }
        return match
    }

    private func queuePanel(state: PlayerState) -> some View {
        Group {
            if state.upcoming.isEmpty {
                Text("No hay canciones en cola.")
                    .font(.subheadline)
                    .foregroundColor(RustifyTheme.textSecondary)
            } else {
                List {
                    ForEach(Array(state.upcoming.enumerated()), id: \.offset) { index, item in
                        Button {
                            Task { await store.playUpcoming(index: index) }
                        } label: {
                            HStack(spacing: 12) {
                                ArtworkView(url: item.track.artUrl, size: 42, cornerRadius: 6)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(item.track.title)
                                        .font(.subheadline.weight(.medium))
                                        .foregroundColor(.white)
                                        .lineLimit(1)
                                    Text(item.track.artistNames)
                                        .font(.caption)
                                        .foregroundColor(RustifyTheme.textSecondary)
                                        .lineLimit(1)
                                }
                                Spacer()
                                if item.source == "queue" {
                                    Text("Cola")
                                        .font(.caption2.bold())
                                        .foregroundColor(RustifyTheme.accent)
                                }
                            }
                        }
                        .listRowBackground(RustifyTheme.background)
                    }
                }
                .listStyle(.plain)
                .scrollContentBackground(.hidden)
            }
        }
    }
}

struct EqualizerSheet: View {
    @ObservedObject var store: RustifyStore
    @Environment(\.dismiss) private var dismiss

    @State private var enabled = false
    @State private var proMode = false
    @State private var gains: [Float] = Array(repeating: 0, count: 12)
    @State private var preampAuto = true
    @State private var preampDb: Float = 0
    @State private var effectIndex = 0

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Toggle("Ecualizador activo", isOn: $enabled)
                        .tint(RustifyTheme.accent)
                        .onChange(of: enabled) { _ in push() }

                    Toggle("Modo Pro (12 bandas)", isOn: $proMode)
                        .tint(RustifyTheme.accent)
                }

                Section("Presets") {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(EqPreset.all) { preset in
                                Button(preset.name) {
                                    gains = preset.gains
                                    enabled = true
                                    push()
                                }
                                .buttonStyle(.bordered)
                                .tint(RustifyTheme.accent)
                            }
                        }
                        .padding(.vertical, 4)
                    }
                }

                Section("Bandas (-6 dB a +6 dB)") {
                    let indices = proMode ? Array(0..<12) : EqState.basicBandIndices
                    let freqs = store.eqState.frequencies.count == 12
                        ? store.eqState.frequencies
                        : EqState.defaultFrequencies
                    ForEach(indices, id: \.self) { idx in
                        VStack(spacing: 2) {
                            HStack {
                                Text("\(formatFreq(freqs[idx])) Hz")
                                    .font(.caption.monospacedDigit())
                                Spacer()
                                Text(String(format: "%+.1f dB", gains[idx]))
                                    .font(.caption.monospacedDigit())
                                    .foregroundColor(RustifyTheme.accent)
                            }
                            Slider(
                                value: Binding(
                                    get: { Double(gains[idx]) },
                                    set: { gains[idx] = Float($0) }
                                ),
                                in: -6...6,
                                step: 0.5,
                                onEditingChanged: { editing in
                                    if !editing { push() }
                                }
                            )
                            .tint(RustifyTheme.accent)
                        }
                    }
                }

                Section("Preamplificador") {
                    Toggle("Automático (anti-clipping)", isOn: $preampAuto)
                        .tint(RustifyTheme.accent)
                        .onChange(of: preampAuto) { _ in push() }

                    if !preampAuto {
                        VStack(spacing: 2) {
                            HStack {
                                Text("Ganancia")
                                Spacer()
                                Text(String(format: "%+.1f dB", preampDb))
                                    .font(.caption.monospacedDigit())
                            }
                            Slider(
                                value: Binding(
                                    get: { Double(preampDb) },
                                    set: { preampDb = Float($0) }
                                ),
                                in: -18...6,
                                step: 0.5,
                                onEditingChanged: { editing in
                                    if !editing { push() }
                                }
                            )
                            .tint(RustifyTheme.accent)
                        }
                    }
                }

                Section("Efecto DSP") {
                    Picker("Efecto", selection: $effectIndex) {
                        ForEach(Array(EqState.effectLabels.enumerated()), id: \.offset) { idx, label in
                            Text(label).tag(idx)
                        }
                    }
                    .onChange(of: effectIndex) { _ in push() }
                }
            }
            .navigationTitle("Ecualizador")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Listo") { dismiss() }
                }
            }
            .onAppear {
                let st = store.eqState
                enabled = st.enabled
                gains = st.gains.count == 12 ? st.gains : Array(repeating: 0, count: 12)
                preampAuto = st.preampAuto
                preampDb = st.preampDb
                effectIndex = st.effectIndex
            }
        }
    }

    private func push() {
        Task {
            await store.updateEqualizer(
                enabled: enabled,
                gains: gains,
                preampAuto: preampAuto,
                preampDb: preampDb,
                effectIndex: effectIndex
            )
        }
    }
}

struct SettingsSheet: View {
    @ObservedObject var store: RustifyStore
    @Environment(\.dismiss) private var dismiss
    @State private var cacheCleared = false

    var body: some View {
        NavigationStack {
            Form {
                if let profile = store.profile {
                    Section("Cuenta") {
                        HStack(spacing: 14) {
                            ArtworkView(url: profile.avatarUrl, size: 54, cornerRadius: 27, round: true)
                            VStack(alignment: .leading, spacing: 3) {
                                Text(profile.displayName.isEmpty ? profile.username : profile.displayName)
                                    .font(.headline)
                                Text("@\(profile.username)")
                                    .font(.caption)
                                    .foregroundColor(RustifyTheme.textSecondary)
                                HStack(spacing: 8) {
                                    if !profile.product.isEmpty {
                                        Text(profile.product.uppercased())
                                            .font(.caption2.bold())
                                            .foregroundColor(RustifyTheme.accent)
                                    }
                                    if !profile.country.isEmpty {
                                        Text(profile.country)
                                            .font(.caption2)
                                            .foregroundColor(RustifyTheme.textSecondary)
                                    }
                                }
                            }
                        }
                        .padding(.vertical, 4)
                    }
                } else if let name = store.username {
                    Section("Cuenta") {
                        Text(name)
                    }
                }

                Section("Audio") {
                    Button {
                        store.showEqualizer = true
                    } label: {
                        Label("Abrir ecualizador y efectos DSP", systemImage: "slider.vertical.3")
                    }
                    Button {
                        Task {
                            cacheCleared = await store.clearCache()
                        }
                    } label: {
                        Label(cacheCleared ? "Caché de audio limpiada" : "Limpiar caché de audio", systemImage: "trash")
                    }
                }

                Section("Acerca de") {
                    LabeledContent("Versión", value: "0.1.5 (iOS)")
                    LabeledContent("Motor", value: "velkchor/rustify (Rust)")
                    Text("Licencia MIT para el código principal. Los recursos clean-room de PlayPlay en rustify-core incluyen aviso CC BY-NC-SA 4.0 (uso no comercial).")
                        .font(.caption2)
                        .foregroundColor(RustifyTheme.textSecondary)
                }

                Section {
                    Button(role: .destructive) {
                        Task { await store.logout() }
                    } label: {
                        Label("Cerrar sesión", systemImage: "rectangle.portrait.and.arrow.right")
                    }
                }
            }
            .navigationTitle("Ajustes")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Cerrar") { dismiss() }
                }
            }
        }
    }
}
