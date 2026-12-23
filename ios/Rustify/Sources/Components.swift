import SwiftUI

enum RustifyTheme {
    static let background = Color(red: 11.0 / 255.0, green: 14.0 / 255.0, blue: 17.0 / 255.0)
    static let surface = Color(red: 20.0 / 255.0, green: 25.0 / 255.0, blue: 31.0 / 255.0)
    static let surfaceElevated = Color(red: 30.0 / 255.0, green: 36.0 / 255.0, blue: 44.0 / 255.0)
    static let accent = Color(red: 29.0 / 255.0, green: 185.0 / 255.0, blue: 84.0 / 255.0)
    static let textPrimary = Color.white
    static let textSecondary = Color(white: 0.68)
}

struct ArtworkView: View {
    let url: String?
    var size: CGFloat = 56
    var cornerRadius: CGFloat = 8
    var round: Bool = false

    var body: some View {
        Group {
            if let urlString = url, let parsed = URL(string: urlString) {
                AsyncImage(url: parsed) { phase in
                    switch phase {
                    case .success(let image):
                        image
                            .resizable()
                            .scaledToFill()
                    default:
                        placeholder
                    }
                }
            } else {
                placeholder
            }
        }
        .frame(width: size, height: size)
        .clipShape(round ? AnyShape(Circle()) : AnyShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)))
    }

    private var placeholder: some View {
        ZStack {
            RustifyTheme.surfaceElevated
            Image(systemName: round ? "person.fill" : "music.note")
                .font(.system(size: size * 0.36))
                .foregroundColor(RustifyTheme.textSecondary)
        }
    }
}

struct MediaCardView: View {
    let card: Card
    var width: CGFloat = 148

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            ArtworkView(
                url: card.artUrl,
                size: width,
                cornerRadius: 12,
                round: card.round || card.kind == "artist"
            )
            Text(card.title)
                .font(.subheadline.weight(.semibold))
                .foregroundColor(RustifyTheme.textPrimary)
                .lineLimit(1)
            if !card.subtitle.isEmpty {
                Text(card.subtitle)
                    .font(.caption)
                    .foregroundColor(RustifyTheme.textSecondary)
                    .lineLimit(2)
            }
        }
        .frame(width: width, alignment: .leading)
    }
}

struct TrackRowView: View {
    let track: Track
    let isCurrent: Bool
    let isLiked: Bool
    let onTap: () -> Void
    let onToggleLike: () -> Void
    let onPlayNext: () -> Void
    let onAddToQueue: () -> Void
    var onOpenAlbum: ((String) -> Void)?
    var onOpenArtist: ((String) -> Void)?

    var body: some View {
        Button(action: onTap) {
            HStack(spacing: 12) {
                ArtworkView(url: track.artUrl, size: 48, cornerRadius: 6)
                VStack(alignment: .leading, spacing: 3) {
                    Text(track.title)
                        .font(.body.weight(isCurrent ? .semibold : .regular))
                        .foregroundColor(isCurrent ? RustifyTheme.accent : RustifyTheme.textPrimary)
                        .lineLimit(1)
                    HStack(spacing: 4) {
                        if track.explicit {
                            Text("E")
                                .font(.system(size: 9, weight: .bold))
                                .padding(.horizontal, 4)
                                .padding(.vertical, 1)
                                .background(RustifyTheme.textSecondary.opacity(0.35))
                                .cornerRadius(3)
                                .foregroundColor(RustifyTheme.textPrimary)
                        }
                        Text(track.artistNames)
                            .font(.caption)
                            .foregroundColor(RustifyTheme.textSecondary)
                            .lineLimit(1)
                    }
                }
                Spacer(minLength: 8)
                Text(formatMs(track.durationMs))
                    .font(.caption2.monospacedDigit())
                    .foregroundColor(RustifyTheme.textSecondary)
                Button(action: onToggleLike) {
                    Image(systemName: isLiked ? "heart.fill" : "heart")
                        .foregroundColor(isLiked ? RustifyTheme.accent : RustifyTheme.textSecondary)
                        .frame(width: 28, height: 28)
                }
                .buttonStyle(.plain)
            }
            .padding(.vertical, 6)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .contextMenu {
            Button(action: onPlayNext) {
                Label("Reproducir siguiente", systemImage: "text.insert")
            }
            Button(action: onAddToQueue) {
                Label("Agregar a la cola", systemImage: "text.badge.plus")
            }
            Button(action: onToggleLike) {
                Label(isLiked ? "Quitar de Me gusta" : "Guardar en Me gusta", systemImage: isLiked ? "heart.slash" : "heart")
            }
            if let albumUri = track.album?.uri, !albumUri.isEmpty, let openAlbum = onOpenAlbum {
                Button(action: { openAlbum(albumUri) }) {
                    Label("Ir al álbum", systemImage: "square.stack")
                }
            }
            if let artistUri = track.artists.first?.uri, !artistUri.isEmpty, let openArtist = onOpenArtist {
                Button(action: { openArtist(artistUri) }) {
                    Label("Ir al artista", systemImage: "person.wave.2")
                }
            }
        }
    }
}

struct MiniPlayerBar: View {
    let state: PlayerState
    let onTap: () -> Void
    let onTogglePause: () -> Void
    let onNext: () -> Void

    var body: some View {
        if let track = state.nowPlaying {
            let progress = state.durationMs > 0
                ? min(1.0, Double(state.positionMs) / Double(state.durationMs))
                : 0.0
            VStack(spacing: 0) {
                HStack(spacing: 10) {
                    ArtworkView(url: track.artUrl, size: 42, cornerRadius: 6)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(track.title)
                            .font(.subheadline.weight(.semibold))
                            .foregroundColor(RustifyTheme.textPrimary)
                            .lineLimit(1)
                        Text(track.artistNames)
                            .font(.caption2)
                            .foregroundColor(RustifyTheme.textSecondary)
                            .lineLimit(1)
                    }
                    Spacer()
                    if state.audioLoading {
                        ProgressView()
                            .tint(RustifyTheme.accent)
                            .scaleEffect(0.8)
                    } else {
                        Button(action: onTogglePause) {
                            Image(systemName: (state.playing && !state.paused) ? "pause.fill" : "play.fill")
                                .font(.title3)
                                .foregroundColor(.white)
                                .frame(width: 36, height: 36)
                        }
                        .buttonStyle(.plain)
                    }
                    Button(action: onNext) {
                        Image(systemName: "forward.fill")
                            .font(.body)
                            .foregroundColor(.white)
                            .frame(width: 34, height: 36)
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 8)

                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Rectangle().fill(Color.white.opacity(0.12))
                        Rectangle()
                            .fill(RustifyTheme.accent)
                            .frame(width: geo.size.width * progress)
                    }
                }
                .frame(height: 2)
            }
            .background(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .fill(RustifyTheme.surfaceElevated.opacity(0.96))
                    .shadow(color: .black.opacity(0.45), radius: 10, y: 4)
            )
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            .padding(.horizontal, 10)
            .padding(.bottom, 6)
            .onTapGesture(perform: onTap)
        }
    }
}
