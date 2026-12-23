import Foundation

struct ApiEnvelope<T: Decodable>: Decodable {
    let ok: Bool
    let data: T?
    let error: String?
}

struct ImageSource: Codable, Hashable {
    let url: String
    let width: Int?
    let height: Int?
}

struct ImageSet: Codable, Hashable {
    let sources: [ImageSource]

    init(sources: [ImageSource] = []) {
        self.sources = sources
    }

    func pick(target: Int = 320) -> String? {
        let valid = sources.filter { !$0.url.isEmpty }
        guard !valid.isEmpty else { return nil }
        let atLeast = valid.filter { ($0.width ?? $0.height ?? 0) >= target }
        if let best = atLeast.min(by: { ($0.width ?? $0.height ?? 0) < ($1.width ?? $1.height ?? 0) }) {
            return best.url
        }
        return valid.max(by: { ($0.width ?? $0.height ?? 0) < ($1.width ?? $1.height ?? 0) })?.url
    }
}

struct ArtistRef: Codable, Hashable {
    let uri: String
    let name: String
}

struct AlbumRef: Codable, Hashable {
    let uri: String
    let name: String
}

/// Mirrors `rustify_core::catalog::Track` which serializes in snake_case.
struct Track: Codable, Hashable, Identifiable {
    let uri: String
    let title: String
    let artists: [ArtistRef]
    let artistNames: String
    let album: AlbumRef?
    let durationMs: Int64
    let art: ImageSet
    let color: UInt32?
    let playable: Bool
    let explicit: Bool
    let trackNumber: Int
    let discNumber: Int
    let playcount: UInt64?

    var id: String { uri }
    var artUrl: String? { art.pick(target: 320) }
    var largeArtUrl: String? { art.pick(target: 640) }

    enum CodingKeys: String, CodingKey {
        case uri
        case title
        case artists
        case artistNames = "artist_names"
        case album
        case durationMs = "duration_ms"
        case art
        case color
        case playable
        case explicit
        case trackNumber = "track_number"
        case discNumber = "disc_number"
        case playcount
    }
}

struct Card: Codable, Hashable, Identifiable {
    let uri: String
    let kind: String
    let title: String
    let subtitle: String
    let artUrl: String?
    let color: UInt32?
    let round: Bool
    let track: Track?

    var id: String { "\(kind):\(uri):\(title)" }
}

struct HomeChip: Codable, Hashable, Identifiable {
    let id: String
    let label: String
}

struct HomeSection: Codable, Hashable, Identifiable {
    let title: String
    let subtitle: String
    let cards: [Card]

    var id: String { "\(title):\(subtitle)" }
}

struct HomeData: Codable, Hashable {
    let greeting: String
    let chips: [HomeChip]
    let sections: [HomeSection]
}

struct SearchData: Codable, Hashable {
    let query: String
    let topCard: Card?
    let topTrack: Track?
    let tracks: [Track]
    let albums: [Card]
    let artists: [Card]
    let playlists: [Card]
}

struct LibraryItem: Codable, Hashable, Identifiable {
    let uri: String
    let kind: String
    let name: String
    let subtitle: String
    let artUrl: String?
    let color: UInt32?
    let pinned: Bool
    let count: UInt64?

    var id: String { uri }
}

struct PlaylistPage: Codable, Hashable {
    let uri: String
    let title: String
    let description: String
    let owner: String
    let artUrl: String?
    let color: UInt32?
    let tracks: [Track]
    let totalTracks: UInt64
    let totalMs: UInt64
}

struct AlbumPage: Codable, Hashable {
    let uri: String
    let title: String
    let artistNames: String
    let artUrl: String?
    let color: UInt32?
    let tracks: [Track]
    let totalMs: UInt64
    let year: String
    let albumType: String
    let label: String
}

struct ArtistPage: Codable, Hashable {
    let uri: String
    let name: String
    let bio: String
    let monthlyListeners: UInt64
    let followers: UInt64
    let artUrl: String?
    let headerArtUrl: String?
    let color: UInt32?
    let topTracks: [Track]
    let albums: [Card]
    let singles: [Card]
    let verified: Bool
}

struct LyricLine: Codable, Hashable, Identifiable {
    let startMs: UInt64
    let endMs: UInt64?
    let words: String

    var id: String { "\(startMs):\(words)" }
}

struct LyricsData: Codable, Hashable {
    let syncType: String
    let lines: [LyricLine]
    let provider: String?
    let isRtl: Bool

    var isSynced: Bool {
        syncType == "LINE_SYNCED" || syncType == "SYLLABLE_SYNCED"
    }
}

struct UpcomingItem: Codable, Hashable, Identifiable {
    let source: String
    let track: Track

    var id: String { "\(source):\(track.uri)" }
}

struct PlayerState: Codable, Hashable {
    let nowPlaying: Track?
    let contextUri: String
    let contextLabel: String
    let contextLen: Int
    let contextIndex: Int
    let shuffle: Bool
    let repeatMode: String
    let audioLoading: Bool
    let playing: Bool
    let paused: Bool
    let positionMs: UInt64
    let durationMs: UInt64
    let volume: Float
    let error: String?
    let errorSerial: UInt64
    let formatLabel: String
    let upcoming: [UpcomingItem]

    static let empty = PlayerState(
        nowPlaying: nil,
        contextUri: "",
        contextLabel: "",
        contextLen: 0,
        contextIndex: 0,
        shuffle: false,
        repeatMode: "off",
        audioLoading: false,
        playing: false,
        paused: false,
        positionMs: 0,
        durationMs: 0,
        volume: 0.8,
        error: nil,
        errorSerial: 0,
        formatLabel: "",
        upcoming: []
    )

    var isActivelyPlaying: Bool {
        playing && !paused && nowPlaying != nil
    }

    enum CodingKeys: String, CodingKey {
        case nowPlaying
        case contextUri
        case contextLabel
        case contextLen
        case contextIndex
        case shuffle
        case repeatMode = "repeat"
        case audioLoading
        case playing
        case paused
        case positionMs
        case durationMs
        case volume
        case error
        case errorSerial
        case formatLabel
        case upcoming
    }
}

struct EqState: Codable, Hashable {
    let enabled: Bool
    let gains: [Float]
    let preampAuto: Bool
    let preampDb: Float
    let effectIndex: Int
    let effectLabel: String
    let frequencies: [Float]

    static let defaultFrequencies: [Float] = [
        30, 60, 95, 150, 250, 400, 630, 1000, 2400, 4800, 8000, 15000
    ]

    static let basicBandIndices: [Int] = [1, 3, 5, 7, 8, 11]

    static let effectLabels: [String] = [
        "None",
        "Underwater",
        "Underwater Wave",
        "Lo-Fi",
        "Telephone",
        "Echo",
        "Chorus",
        "Reverb"
    ]

    static let `default` = EqState(
        enabled: false,
        gains: Array(repeating: 0, count: 12),
        preampAuto: true,
        preampDb: 0,
        effectIndex: 0,
        effectLabel: "None",
        frequencies: defaultFrequencies
    )
}

struct EqPreset: Identifiable {
    let name: String
    let gains: [Float]
    var id: String { name }

    static let all: [EqPreset] = [
        EqPreset(name: "Flat", gains: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]),
        EqPreset(name: "Bass", gains: [5, 5, 4, 3, 1.5, 0, 0, 0, 0, 0, 0.5, 1]),
        EqPreset(name: "Vocal", gains: [-2, -1.5, -1, 0, 1.5, 3, 4, 4, 2.5, 1, 0, -1]),
        EqPreset(name: "Acoustic", gains: [2.5, 2, 1.5, 0.5, 0, 0.5, 1, 1.5, 2.5, 2, 1.5, 1]),
        EqPreset(name: "Electronic", gains: [4.5, 4, 2.5, 0.5, -1, -1, 0, 1, 2.5, 3.5, 4, 4]),
        EqPreset(name: "Rock", gains: [3.5, 3, 2, 0.5, -1, -0.5, 0.5, 1.5, 2.5, 3, 3.5, 3]),
        EqPreset(name: "Late Night", gains: [2, 2.5, 1.5, 0.5, 0, 0, 0.5, 1, 0, -1, -2, -2.5])
    ]
}

struct UserProfile: Codable, Hashable {
    let uri: String
    let username: String
    let displayName: String
    let avatarUrl: String?
    let product: String
    let country: String
}

struct DeviceLoginInfo: Codable, Hashable {
    let deviceCode: String
    let userCode: String
    let verificationUri: String
    let verificationUriComplete: String
    let expiresIn: UInt64
    let interval: UInt64
}

struct DevicePollResult: Codable, Hashable {
    let status: String
    let username: String?
}

struct InitResult: Codable, Hashable {
    let loggedIn: Bool
    let username: String?
    let eq: EqState
}

struct LikeStatus: Codable, Hashable {
    let uri: String
    let liked: Bool
}

enum BrowseDestination: Hashable {
    case likedSongs
    case playlist(uri: String)
    case album(uri: String)
    case artist(uri: String)
}

func formatMs(_ ms: UInt64) -> String {
    let totalSec = ms / 1000
    let minutes = totalSec / 60
    let seconds = totalSec % 60
    return String(format: "%d:%02d", minutes, seconds)
}

func formatMs(_ ms: Int64) -> String {
    formatMs(UInt64(max(0, ms)))
}

func formatCount(_ value: UInt64) -> String {
    let n = Double(value)
    if n >= 1_000_000_000 {
        return String(format: "%.1fB", n / 1_000_000_000)
    } else if n >= 1_000_000 {
        return String(format: "%.1fM", n / 1_000_000)
    } else if n >= 1_000 {
        return String(format: "%.1fK", n / 1_000)
    }
    return "\(value)"
}

func formatFreq(_ hz: Float) -> String {
    if hz >= 1000 {
        let khz = hz / 1000
        return khz.truncatingRemainder(dividingBy: 1) == 0
            ? "\(Int(khz))k"
            : String(format: "%.1fk", khz)
    }
    return "\(Int(hz))"
}
