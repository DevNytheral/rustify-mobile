import Foundation

enum RustifyBridgeError: LocalizedError {
    case engine(String)
    case decoding(String)
    case encoding(String)

    var errorDescription: String? {
        switch self {
        case .engine(let msg): return msg
        case .decoding(let msg): return "Error leyendo respuesta: \(msg)"
        case .encoding(let msg): return "Error codificando petición: \(msg)"
        }
    }
}

final class RustifyBridge {
    static let shared = RustifyBridge()

    private let queue = DispatchQueue(label: "com.velkchor.rustify.ffi", qos: .userInitiated, attributes: .concurrent)
    private let decoder = JSONDecoder()
    private let encoder = JSONEncoder()

    private init() {}

    private func invokeRaw(method: String, argsJson: String) -> String {
        method.withCString { mPtr in
            argsJson.withCString { aPtr in
                guard let rawPtr = rustify_ios_call(mPtr, aPtr) else {
                    return "{\"ok\":false,\"error\":\"null pointer from rustify_ios_call\"}"
                }
                defer { rustify_ios_free_string(rawPtr) }
                return String(cString: rawPtr)
            }
        }
    }

    private func call<Response: Decodable>(_ method: String, argsJson: String = "{}") async throws -> Response {
        let jsonString: String = await withCheckedContinuation { continuation in
            queue.async {
                let raw = self.invokeRaw(method: method, argsJson: argsJson)
                continuation.resume(returning: raw)
            }
        }
        guard let data = jsonString.data(using: .utf8) else {
            throw RustifyBridgeError.decoding("UTF-8 inválido")
        }
        let envelope: ApiEnvelope<Response>
        do {
            envelope = try decoder.decode(ApiEnvelope<Response>.self, from: data)
        } catch {
            throw RustifyBridgeError.decoding("\(method): \(error.localizedDescription)")
        }
        if envelope.ok, let payload = envelope.data {
            return payload
        }
        throw RustifyBridgeError.engine(envelope.error ?? "Error desconocido en \(method)")
    }

    private func call<Args: Encodable, Response: Decodable>(_ method: String, args: Args) async throws -> Response {
        let encoded: String
        do {
            let data = try encoder.encode(args)
            guard let text = String(data: data, encoding: .utf8) else {
                throw RustifyBridgeError.encoding(method)
            }
            encoded = text
        } catch {
            throw RustifyBridgeError.encoding("\(method): \(error.localizedDescription)")
        }
        return try await call(method, argsJson: encoded)
    }

    // MARK: - Lifecycle & Auth

    func initialize(dataDir: String, locale: String) async throws -> InitResult {
        struct Args: Encodable { let dataDir: String; let locale: String }
        return try await call("init", args: Args(dataDir: dataDir, locale: locale))
    }

    func startDeviceLogin() async throws -> DeviceLoginInfo {
        try await call("startDeviceLogin")
    }

    func pollDeviceLogin(deviceCode: String) async throws -> DevicePollResult {
        struct Args: Encodable { let deviceCode: String }
        return try await call("pollDeviceLogin", args: Args(deviceCode: deviceCode))
    }

    func logout() async throws -> Bool {
        try await call("logout")
    }

    func getProfile() async throws -> UserProfile {
        try await call("getProfile")
    }

    // MARK: - Catalog & Library

    func loadHome(facet: String = "") async throws -> HomeData {
        struct Args: Encodable { let facet: String }
        return try await call("loadHome", args: Args(facet: facet))
    }

    func search(query: String) async throws -> SearchData {
        struct Args: Encodable { let query: String }
        return try await call("search", args: Args(query: query))
    }

    func loadLibrary() async throws -> [LibraryItem] {
        try await call("loadLibrary")
    }

    func loadLikedSongs() async throws -> PlaylistPage {
        try await call("loadLikedSongs")
    }

    func loadPlaylist(uri: String) async throws -> PlaylistPage {
        struct Args: Encodable { let uri: String }
        return try await call("loadPlaylist", args: Args(uri: uri))
    }

    func loadAlbum(uri: String) async throws -> AlbumPage {
        struct Args: Encodable { let uri: String }
        return try await call("loadAlbum", args: Args(uri: uri))
    }

    func loadArtist(uri: String) async throws -> ArtistPage {
        struct Args: Encodable { let uri: String }
        return try await call("loadArtist", args: Args(uri: uri))
    }

    func loadLyrics(trackUri: String) async throws -> LyricsData {
        struct Args: Encodable { let trackUri: String }
        return try await call("loadLyrics", args: Args(trackUri: trackUri))
    }

    func toggleLike(trackUri: String, like: Bool) async throws -> Bool {
        struct Args: Encodable { let trackUri: String; let like: Bool }
        return try await call("toggleLike", args: Args(trackUri: trackUri, like: like))
    }

    func checkLiked(uris: [String]) async throws -> [LikeStatus] {
        struct Args: Encodable { let uris: [String] }
        return try await call("checkLiked", args: Args(uris: uris))
    }

    // MARK: - Player

    func getPlayerState() async throws -> PlayerState {
        try await call("getPlayerState")
    }

    func playContext(label: String, uri: String, tracks: [Track], startIndex: Int) async throws -> Bool {
        struct Args: Encodable {
            let label: String
            let uri: String
            let tracks: [Track]
            let startIndex: Int
        }
        return try await call("playContext", args: Args(label: label, uri: uri, tracks: tracks, startIndex: startIndex))
    }

    func playTrack(_ track: Track) async throws -> Bool {
        struct Args: Encodable { let track: Track }
        return try await call("playTrack", args: Args(track: track))
    }

    func togglePause() async throws -> Bool {
        try await call("togglePause")
    }

    func setPaused(_ paused: Bool) async throws -> Bool {
        struct Args: Encodable { let paused: Bool }
        return try await call("setPaused", args: Args(paused: paused))
    }

    func next() async throws -> Bool {
        try await call("next")
    }

    func previous() async throws -> Bool {
        try await call("previous")
    }

    func stop() async throws -> Bool {
        try await call("stop")
    }

    func seekMs(_ ms: UInt64) async throws -> Bool {
        struct Args: Encodable { let ms: UInt64 }
        return try await call("seekMs", args: Args(ms: ms))
    }

    func setVolume(_ volume: Float) async throws -> Float {
        struct Args: Encodable { let volume: Float }
        return try await call("setVolume", args: Args(volume: volume))
    }

    func toggleShuffle() async throws -> Bool {
        try await call("toggleShuffle")
    }

    func cycleRepeat() async throws -> String {
        try await call("cycleRepeat")
    }

    func addToQueue(_ track: Track) async throws -> Bool {
        struct Args: Encodable { let track: Track }
        return try await call("addToQueue", args: Args(track: track))
    }

    func playNext(_ track: Track) async throws -> Bool {
        struct Args: Encodable { let track: Track }
        return try await call("playNext", args: Args(track: track))
    }

    func playUpcoming(index: Int) async throws -> Bool {
        struct Args: Encodable { let index: Int }
        return try await call("playUpcoming", args: Args(index: index))
    }

    // MARK: - Equalizer & Storage

    func getEqualizer() async throws -> EqState {
        try await call("getEqualizer")
    }

    func setEqualizer(enabled: Bool, gains: [Float], preampAuto: Bool, preampDb: Float, effectIndex: Int) async throws -> EqState {
        struct Args: Encodable {
            let enabled: Bool
            let gains: [Float]
            let preampAuto: Bool
            let preampDb: Float
            let effectIndex: Int
        }
        return try await call(
            "setEqualizer",
            args: Args(
                enabled: enabled,
                gains: gains,
                preampAuto: preampAuto,
                preampDb: preampDb,
                effectIndex: effectIndex
            )
        )
    }

    func clearCache() async throws -> Bool {
        try await call("clearCache")
    }
}
