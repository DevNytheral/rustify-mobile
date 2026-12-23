package com.velkchor.rustify.core

import org.json.JSONArray
import org.json.JSONObject

data class ImageSource(
    val url: String,
    val width: Int? = null,
    val height: Int? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("url", url)
        if (width != null) put("width", width) else put("width", JSONObject.NULL)
        if (height != null) put("height", height) else put("height", JSONObject.NULL)
    }

    companion object {
        fun fromJson(obj: JSONObject): ImageSource = ImageSource(
            url = obj.optString("url", ""),
            width = if (obj.isNull("width")) null else obj.optInt("width"),
            height = if (obj.isNull("height")) null else obj.optInt("height"),
        )
    }
}

data class ImageSet(
    val sources: List<ImageSource> = emptyList(),
) {
    fun pick(target: Int = 320): String? {
        if (sources.isEmpty()) return null
        val sized = sources.filter { it.url.isNotBlank() }
        if (sized.isEmpty()) return null
        val ge = sized.filter { (it.width ?: it.height ?: 0) >= target }
        return if (ge.isNotEmpty()) {
            ge.minByOrNull { it.width ?: it.height ?: 0 }?.url
        } else {
            sized.maxByOrNull { it.width ?: it.height ?: 0 }?.url
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        val arr = JSONArray()
        sources.forEach { arr.put(it.toJson()) }
        put("sources", arr)
    }

    companion object {
        fun fromJson(obj: JSONObject?): ImageSet {
            if (obj == null) return ImageSet()
            val arr = obj.optJSONArray("sources") ?: return ImageSet()
            return ImageSet(
                List(arr.length()) { i -> ImageSource.fromJson(arr.getJSONObject(i)) }
            )
        }
    }
}

data class ArtistRef(
    val uri: String,
    val name: String,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("uri", uri)
        put("name", name)
    }

    companion object {
        fun fromJson(obj: JSONObject): ArtistRef = ArtistRef(
            uri = obj.optString("uri", ""),
            name = obj.optString("name", ""),
        )
    }
}

data class AlbumRef(
    val uri: String,
    val name: String,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("uri", uri)
        put("name", name)
    }

    companion object {
        fun fromJson(obj: JSONObject?): AlbumRef? {
            if (obj == null) return null
            return AlbumRef(
                uri = obj.optString("uri", ""),
                name = obj.optString("name", ""),
            )
        }
    }
}

data class Track(
    val uri: String,
    val title: String,
    val artists: List<ArtistRef> = emptyList(),
    val artistNames: String = "",
    val album: AlbumRef? = null,
    val durationMs: Long = 0L,
    val art: ImageSet = ImageSet(),
    val color: Long? = null,
    val playable: Boolean = true,
    val explicit: Boolean = false,
    val trackNumber: Int = 0,
    val discNumber: Int = 0,
    val playcount: Long? = null,
) {
    val artUrl: String? get() = art.pick(320)
    val largeArtUrl: String? get() = art.pick(640)

    fun toJson(): JSONObject = JSONObject().apply {
        put("uri", uri)
        put("title", title)
        val artArr = JSONArray()
        artists.forEach { artArr.put(it.toJson()) }
        put("artists", artArr)
        put("artist_names", artistNames)
        if (album != null) put("album", album.toJson()) else put("album", JSONObject.NULL)
        put("duration_ms", durationMs)
        put("art", art.toJson())
        if (color != null) put("color", color) else put("color", JSONObject.NULL)
        put("playable", playable)
        put("explicit", explicit)
        put("track_number", trackNumber)
        put("disc_number", discNumber)
        if (playcount != null) put("playcount", playcount) else put("playcount", JSONObject.NULL)
    }

    companion object {
        fun fromJson(obj: JSONObject): Track {
            val artistsArr = obj.optJSONArray("artists")
            val artists = if (artistsArr != null) {
                List(artistsArr.length()) { i -> ArtistRef.fromJson(artistsArr.getJSONObject(i)) }
            } else {
                emptyList()
            }
            return Track(
                uri = obj.optString("uri", ""),
                title = obj.optString("title", ""),
                artists = artists,
                artistNames = obj.optString("artist_names", ""),
                album = if (obj.isNull("album")) null else AlbumRef.fromJson(obj.optJSONObject("album")),
                durationMs = obj.optLong("duration_ms", 0L),
                art = ImageSet.fromJson(obj.optJSONObject("art")),
                color = if (obj.isNull("color")) null else obj.optLong("color"),
                playable = obj.optBoolean("playable", true),
                explicit = obj.optBoolean("explicit", false),
                trackNumber = obj.optInt("track_number", 0),
                discNumber = obj.optInt("disc_number", 0),
                playcount = if (obj.isNull("playcount")) null else obj.optLong("playcount"),
            )
        }

        fun listToJson(tracks: List<Track>): String {
            val arr = JSONArray()
            tracks.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }
    }
}

data class Card(
    val uri: String,
    val kind: String,
    val title: String,
    val subtitle: String,
    val artUrl: String?,
    val color: Long?,
    val round: Boolean,
    val track: Track?,
) {
    companion object {
        fun fromJson(obj: JSONObject): Card = Card(
            uri = obj.optString("uri", ""),
            kind = obj.optString("kind", "other"),
            title = obj.optString("title", ""),
            subtitle = obj.optString("subtitle", ""),
            artUrl = obj.optNullableString("artUrl"),
            color = if (obj.isNull("color")) null else obj.optLong("color"),
            round = obj.optBoolean("round", false),
            track = if (obj.isNull("track")) null else obj.optJSONObject("track")?.let(Track::fromJson),
        )
    }
}

data class HomeChip(val id: String, val label: String)

data class HomeSection(
    val title: String,
    val subtitle: String,
    val cards: List<Card>,
)

data class HomeData(
    val greeting: String = "",
    val chips: List<HomeChip> = emptyList(),
    val sections: List<HomeSection> = emptyList(),
) {
    companion object {
        fun fromJson(obj: JSONObject): HomeData {
            val chipsArr = obj.optJSONArray("chips")
            val chips = if (chipsArr != null) {
                List(chipsArr.length()) { i ->
                    val c = chipsArr.getJSONObject(i)
                    HomeChip(c.optString("id", ""), c.optString("label", ""))
                }
            } else emptyList()

            val secArr = obj.optJSONArray("sections")
            val sections = if (secArr != null) {
                List(secArr.length()) { i ->
                    val s = secArr.getJSONObject(i)
                    val cardsArr = s.optJSONArray("cards")
                    val cards = if (cardsArr != null) {
                        List(cardsArr.length()) { j -> Card.fromJson(cardsArr.getJSONObject(j)) }
                    } else emptyList()
                    HomeSection(
                        title = s.optString("title", ""),
                        subtitle = s.optString("subtitle", ""),
                        cards = cards,
                    )
                }
            } else emptyList()

            return HomeData(
                greeting = obj.optString("greeting", ""),
                chips = chips,
                sections = sections,
            )
        }
    }
}

data class SearchData(
    val query: String = "",
    val topCard: Card? = null,
    val topTrack: Track? = null,
    val tracks: List<Track> = emptyList(),
    val albums: List<Card> = emptyList(),
    val artists: List<Card> = emptyList(),
    val playlists: List<Card> = emptyList(),
) {
    companion object {
        fun fromJson(obj: JSONObject): SearchData = SearchData(
            query = obj.optString("query", ""),
            topCard = if (obj.isNull("topCard")) null else obj.optJSONObject("topCard")?.let(Card::fromJson),
            topTrack = if (obj.isNull("topTrack")) null else obj.optJSONObject("topTrack")?.let(Track::fromJson),
            tracks = obj.optTrackList("tracks"),
            albums = obj.optCardList("albums"),
            artists = obj.optCardList("artists"),
            playlists = obj.optCardList("playlists"),
        )
    }
}

data class LibraryItem(
    val uri: String,
    val kind: String,
    val name: String,
    val subtitle: String,
    val artUrl: String?,
    val color: Long?,
    val pinned: Boolean,
    val count: Long?,
) {
    companion object {
        fun fromJson(obj: JSONObject): LibraryItem = LibraryItem(
            uri = obj.optString("uri", ""),
            kind = obj.optString("kind", "other"),
            name = obj.optString("name", ""),
            subtitle = obj.optString("subtitle", ""),
            artUrl = obj.optNullableString("artUrl"),
            color = if (obj.isNull("color")) null else obj.optLong("color"),
            pinned = obj.optBoolean("pinned", false),
            count = if (obj.isNull("count")) null else obj.optLong("count"),
        )
    }
}

data class PlaylistPage(
    val uri: String,
    val title: String,
    val description: String,
    val owner: String,
    val artUrl: String?,
    val color: Long?,
    val tracks: List<Track>,
    val totalTracks: Long,
    val totalMs: Long,
) {
    companion object {
        fun fromJson(obj: JSONObject): PlaylistPage = PlaylistPage(
            uri = obj.optString("uri", ""),
            title = obj.optString("title", ""),
            description = obj.optString("description", ""),
            owner = obj.optString("owner", ""),
            artUrl = obj.optNullableString("artUrl"),
            color = if (obj.isNull("color")) null else obj.optLong("color"),
            tracks = obj.optTrackList("tracks"),
            totalTracks = obj.optLong("totalTracks", 0L),
            totalMs = obj.optLong("totalMs", 0L),
        )
    }
}

data class AlbumPage(
    val uri: String,
    val title: String,
    val artistNames: String,
    val artUrl: String?,
    val color: Long?,
    val tracks: List<Track>,
    val totalMs: Long,
    val year: String,
    val albumType: String,
    val label: String,
) {
    companion object {
        fun fromJson(obj: JSONObject): AlbumPage = AlbumPage(
            uri = obj.optString("uri", ""),
            title = obj.optString("title", ""),
            artistNames = obj.optString("artistNames", ""),
            artUrl = obj.optNullableString("artUrl"),
            color = if (obj.isNull("color")) null else obj.optLong("color"),
            tracks = obj.optTrackList("tracks"),
            totalMs = obj.optLong("totalMs", 0L),
            year = obj.optString("year", ""),
            albumType = obj.optString("albumType", ""),
            label = obj.optString("label", ""),
        )
    }
}

data class ArtistPage(
    val uri: String,
    val name: String,
    val bio: String,
    val monthlyListeners: Long,
    val followers: Long,
    val artUrl: String?,
    val headerArtUrl: String?,
    val color: Long?,
    val topTracks: List<Track>,
    val albums: List<Card>,
    val singles: List<Card>,
    val verified: Boolean,
) {
    companion object {
        fun fromJson(obj: JSONObject): ArtistPage = ArtistPage(
            uri = obj.optString("uri", ""),
            name = obj.optString("name", ""),
            bio = obj.optString("bio", ""),
            monthlyListeners = obj.optLong("monthlyListeners", 0L),
            followers = obj.optLong("followers", 0L),
            artUrl = obj.optNullableString("artUrl"),
            headerArtUrl = obj.optNullableString("headerArtUrl"),
            color = if (obj.isNull("color")) null else obj.optLong("color"),
            topTracks = obj.optTrackList("topTracks"),
            albums = obj.optCardList("albums"),
            singles = obj.optCardList("singles"),
            verified = obj.optBoolean("verified", false),
        )
    }
}

data class LyricLine(
    val startMs: Long,
    val endMs: Long?,
    val words: String,
)

data class Lyrics(
    val syncType: String,
    val lines: List<LyricLine>,
    val provider: String?,
    val isRtl: Boolean,
) {
    val isSynced: Boolean get() = syncType == "LINE_SYNCED" || syncType == "SYLLABLE_SYNCED"

    companion object {
        fun fromJson(obj: JSONObject): Lyrics {
            val arr = obj.optJSONArray("lines")
            val lines = if (arr != null) {
                List(arr.length()) { i ->
                    val ln = arr.getJSONObject(i)
                    LyricLine(
                        startMs = ln.optLong("startMs", 0L),
                        endMs = if (ln.isNull("endMs")) null else ln.optLong("endMs"),
                        words = ln.optString("words", ""),
                    )
                }
            } else emptyList()
            return Lyrics(
                syncType = obj.optString("syncType", "UNSYNCED"),
                lines = lines,
                provider = obj.optNullableString("provider"),
                isRtl = obj.optBoolean("isRtl", false),
            )
        }
    }
}

data class UpcomingItem(
    val source: String,
    val track: Track,
)

data class PlayerState(
    val nowPlaying: Track? = null,
    val contextUri: String = "",
    val contextLabel: String = "",
    val contextLen: Int = 0,
    val contextIndex: Int = 0,
    val shuffle: Boolean = false,
    val repeat: String = "off",
    val audioLoading: Boolean = false,
    val playing: Boolean = false,
    val paused: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.8f,
    val error: String? = null,
    val errorSerial: Long = 0L,
    val formatLabel: String = "",
    val upcoming: List<UpcomingItem> = emptyList(),
) {
    val isActivelyPlaying: Boolean get() = playing && !paused && nowPlaying != null

    companion object {
        fun fromJson(obj: JSONObject): PlayerState {
            val upArr = obj.optJSONArray("upcoming")
            val upcoming = if (upArr != null) {
                List(upArr.length()) { i ->
                    val u = upArr.getJSONObject(i)
                    UpcomingItem(
                        source = u.optString("source", "context"),
                        track = Track.fromJson(u.getJSONObject("track")),
                    )
                }
            } else emptyList()
            return PlayerState(
                nowPlaying = if (obj.isNull("nowPlaying")) null else obj.optJSONObject("nowPlaying")?.let(Track::fromJson),
                contextUri = obj.optString("contextUri", ""),
                contextLabel = obj.optString("contextLabel", ""),
                contextLen = obj.optInt("contextLen", 0),
                contextIndex = obj.optInt("contextIndex", 0),
                shuffle = obj.optBoolean("shuffle", false),
                repeat = obj.optString("repeat", "off"),
                audioLoading = obj.optBoolean("audioLoading", false),
                playing = obj.optBoolean("playing", false),
                paused = obj.optBoolean("paused", false),
                positionMs = obj.optLong("positionMs", 0L),
                durationMs = obj.optLong("durationMs", 0L),
                volume = obj.optDouble("volume", 0.8).toFloat(),
                error = obj.optNullableString("error"),
                errorSerial = obj.optLong("errorSerial", 0L),
                formatLabel = obj.optString("formatLabel", ""),
                upcoming = upcoming,
            )
        }
    }
}

data class EqState(
    val enabled: Boolean = false,
    val gains: List<Float> = List(12) { 0f },
    val preampAuto: Boolean = true,
    val preampDb: Float = 0f,
    val effectIndex: Int = 0,
    val effectLabel: String = "None",
    val frequencies: List<Float> = listOf(
        30f, 60f, 95f, 150f, 250f, 400f, 630f, 1000f, 2400f, 4800f, 8000f, 15000f
    ),
) {
    companion object {
        fun fromJson(obj: JSONObject): EqState {
            val gArr = obj.optJSONArray("gains")
            val gains = if (gArr != null && gArr.length() > 0) {
                List(12) { i -> if (i < gArr.length()) gArr.optDouble(i, 0.0).toFloat() else 0f }
            } else List(12) { 0f }
            val fArr = obj.optJSONArray("frequencies")
            val freqs = if (fArr != null && fArr.length() == 12) {
                List(12) { i -> fArr.optDouble(i, 0.0).toFloat() }
            } else {
                listOf(30f, 60f, 95f, 150f, 250f, 400f, 630f, 1000f, 2400f, 4800f, 8000f, 15000f)
            }
            return EqState(
                enabled = obj.optBoolean("enabled", false),
                gains = gains,
                preampAuto = obj.optBoolean("preampAuto", true),
                preampDb = obj.optDouble("preampDb", 0.0).toFloat(),
                effectIndex = obj.optInt("effectIndex", 0),
                effectLabel = obj.optString("effectLabel", "None"),
                frequencies = freqs,
            )
        }
    }
}

data class UserProfile(
    val uri: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String?,
    val product: String,
    val country: String,
) {
    companion object {
        fun fromJson(obj: JSONObject): UserProfile = UserProfile(
            uri = obj.optString("uri", ""),
            username = obj.optString("username", ""),
            displayName = obj.optString("displayName", ""),
            avatarUrl = obj.optNullableString("avatarUrl"),
            product = obj.optString("product", ""),
            country = obj.optString("country", ""),
        )
    }
}

data class DeviceLoginInfo(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val verificationUriComplete: String,
    val expiresIn: Long,
    val interval: Long,
) {
    companion object {
        fun fromJson(obj: JSONObject): DeviceLoginInfo = DeviceLoginInfo(
            deviceCode = obj.optString("deviceCode", ""),
            userCode = obj.optString("userCode", ""),
            verificationUri = obj.optString("verificationUri", "https://spotify.com/pair"),
            verificationUriComplete = obj.optString("verificationUriComplete", ""),
            expiresIn = obj.optLong("expiresIn", 300L),
            interval = obj.optLong("interval", 5L),
        )
    }
}

data class DevicePollResult(
    val status: String,
    val username: String?,
)

data class InitResult(
    val loggedIn: Boolean,
    val username: String?,
    val eq: EqState,
)

private fun JSONObject.optNullableString(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }

private fun JSONObject.optTrackList(key: String): List<Track> {
    val arr = optJSONArray(key) ?: return emptyList()
    return List(arr.length()) { i -> Track.fromJson(arr.getJSONObject(i)) }
}

private fun JSONObject.optCardList(key: String): List<Card> {
    val arr = optJSONArray(key) ?: return emptyList()
    return List(arr.length()) { i -> Card.fromJson(arr.getJSONObject(i)) }
}

fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}

fun formatCount(n: Long): String = when {
    n >= 1_000_000_000L -> "%.1fB".format(n / 1_000_000_000.0)
    n >= 1_000_000L -> "%.1fM".format(n / 1_000_000.0)
    n >= 1_000L -> "%.1fK".format(n / 1_000.0)
    else -> n.toString()
}
