package com.velkchor.rustify.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object NativeBridge {
    init {
        System.loadLibrary("rustify_android")
    }

    private external fun nativeInit(appContext: Context, dataDir: String, locale: String): String
    private external fun nativeStartDeviceLogin(): String
    private external fun nativePollDeviceLogin(deviceCode: String): String
    private external fun nativeLogout(): String
    private external fun nativeGetProfile(): String
    private external fun nativeLoadHome(facet: String): String
    private external fun nativeSearch(query: String): String
    private external fun nativeLoadLibrary(): String
    private external fun nativeLoadLikedSongs(): String
    private external fun nativeLoadPlaylist(uri: String): String
    private external fun nativeLoadAlbum(uri: String): String
    private external fun nativeLoadArtist(uri: String): String
    private external fun nativeLoadLyrics(trackUri: String): String
    private external fun nativeToggleLike(trackUri: String, like: Boolean): String
    private external fun nativeCheckLiked(urisJson: String): String
    private external fun nativeGetPlayerState(): String
    private external fun nativePlayContext(label: String, uri: String, tracksJson: String, startIndex: Int): String
    private external fun nativePlayTrack(trackJson: String): String
    private external fun nativeTogglePause(): String
    private external fun nativeSetPaused(paused: Boolean): String
    private external fun nativeNext(): String
    private external fun nativePrevious(): String
    private external fun nativeSeekMs(ms: Long): String
    private external fun nativeSetVolume(volume: Float): String
    private external fun nativeToggleShuffle(): String
    private external fun nativeCycleRepeat(): String
    private external fun nativeAddToQueue(trackJson: String): String
    private external fun nativePlayNext(trackJson: String): String
    private external fun nativePlayUpcoming(index: Int): String
    private external fun nativeStop(): String
    private external fun nativeGetEqualizer(): String
    private external fun nativeSetEqualizer(
        enabled: Boolean,
        gainsJson: String,
        preampAuto: Boolean,
        preampDb: Float,
        effectIndex: Int,
    ): String
    private external fun nativeClearCache(): String

    private fun unwrapObject(raw: String): JSONObject {
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) {
            throw RuntimeException(root.optString("error", "Error desconocido del motor Rust"))
        }
        return root.getJSONObject("data")
    }

    private fun unwrapArray(raw: String): JSONArray {
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) {
            throw RuntimeException(root.optString("error", "Error desconocido del motor Rust"))
        }
        return root.getJSONArray("data")
    }

    private fun unwrapUnit(raw: String) {
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) {
            throw RuntimeException(root.optString("error", "Error desconocido del motor Rust"))
        }
    }

    suspend fun init(context: Context, locale: String): Result<InitResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                val data = unwrapObject(nativeInit(appCtx, appCtx.filesDir.absolutePath, locale))
                InitResult(
                    loggedIn = data.optBoolean("loggedIn", false),
                    username = if (data.isNull("username")) null else data.optString("username"),
                    eq = EqState.fromJson(data.getJSONObject("eq")),
                )
            }
        }

    suspend fun startDeviceLogin(): Result<DeviceLoginInfo> = withContext(Dispatchers.IO) {
        runCatching { DeviceLoginInfo.fromJson(unwrapObject(nativeStartDeviceLogin())) }
    }

    suspend fun pollDeviceLogin(deviceCode: String): Result<DevicePollResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val data = unwrapObject(nativePollDeviceLogin(deviceCode))
                DevicePollResult(
                    status = data.optString("status", "pending"),
                    username = if (data.isNull("username")) null else data.optString("username"),
                )
            }
        }

    suspend fun logout(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { unwrapUnit(nativeLogout()) }
    }

    suspend fun getProfile(): Result<UserProfile> = withContext(Dispatchers.IO) {
        runCatching { UserProfile.fromJson(unwrapObject(nativeGetProfile())) }
    }

    suspend fun loadHome(facet: String = ""): Result<HomeData> = withContext(Dispatchers.IO) {
        runCatching { HomeData.fromJson(unwrapObject(nativeLoadHome(facet))) }
    }

    suspend fun search(query: String): Result<SearchData> = withContext(Dispatchers.IO) {
        runCatching { SearchData.fromJson(unwrapObject(nativeSearch(query))) }
    }

    suspend fun loadLibrary(): Result<List<LibraryItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val arr = unwrapArray(nativeLoadLibrary())
            List(arr.length()) { i -> LibraryItem.fromJson(arr.getJSONObject(i)) }
        }
    }

    suspend fun loadLikedSongs(): Result<PlaylistPage> = withContext(Dispatchers.IO) {
        runCatching { PlaylistPage.fromJson(unwrapObject(nativeLoadLikedSongs())) }
    }

    suspend fun loadPlaylist(uri: String): Result<PlaylistPage> = withContext(Dispatchers.IO) {
        runCatching { PlaylistPage.fromJson(unwrapObject(nativeLoadPlaylist(uri))) }
    }

    suspend fun loadAlbum(uri: String): Result<AlbumPage> = withContext(Dispatchers.IO) {
        runCatching { AlbumPage.fromJson(unwrapObject(nativeLoadAlbum(uri))) }
    }

    suspend fun loadArtist(uri: String): Result<ArtistPage> = withContext(Dispatchers.IO) {
        runCatching { ArtistPage.fromJson(unwrapObject(nativeLoadArtist(uri))) }
    }

    suspend fun loadLyrics(trackUri: String): Result<Lyrics> = withContext(Dispatchers.IO) {
        runCatching { Lyrics.fromJson(unwrapObject(nativeLoadLyrics(trackUri))) }
    }

    suspend fun toggleLike(trackUri: String, like: Boolean): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val root = JSONObject(nativeToggleLike(trackUri, like))
                if (!root.optBoolean("ok", false)) throw RuntimeException(root.optString("error"))
                root.optBoolean("data", like)
            }
        }

    suspend fun checkLiked(uris: List<String>): Result<Map<String, Boolean>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (uris.isEmpty()) return@runCatching emptyMap()
                val arrReq = JSONArray()
                uris.forEach { arrReq.put(it) }
                val arr = unwrapArray(nativeCheckLiked(arrReq.toString()))
                buildMap {
                    for (i in 0 until arr.length()) {
                        val item = arr.getJSONObject(i)
                        put(item.optString("uri"), item.optBoolean("liked", false))
                    }
                }
            }
        }

    fun getPlayerStateBlocking(): PlayerState? = runCatching {
        PlayerState.fromJson(unwrapObject(nativeGetPlayerState()))
    }.getOrNull()

    suspend fun getPlayerState(): Result<PlayerState> = withContext(Dispatchers.IO) {
        runCatching { PlayerState.fromJson(unwrapObject(nativeGetPlayerState())) }
    }

    suspend fun playContext(
        label: String,
        uri: String,
        tracks: List<Track>,
        startIndex: Int,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            unwrapUnit(nativePlayContext(label, uri, Track.listToJson(tracks), startIndex))
        }
    }

    suspend fun playTrack(track: Track): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { unwrapUnit(nativePlayTrack(track.toJson().toString())) }
    }

    suspend fun togglePause(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { unwrapUnit(nativeTogglePause()) }
    }

    suspend fun setPaused(paused: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { unwrapUnit(nativeSetPaused(paused)) }
    }

    suspend fun next(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { unwrapUnit(nativeNext()) }
    }

    suspend fun previous(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { unwrapUnit(nativePrevious()) }
    }

    suspend fun seekMs(ms: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { unwrapUnit(nativeSeekMs(ms)) }
    }

    suspend fun setVolume(volume: Float): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { unwrapUnit(nativeSetVolume(volume)) }
    }

    suspend fun toggleShuffle(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { unwrapUnit(nativeToggleShuffle()) }
    }

    suspend fun cycleRepeat(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { unwrapUnit(nativeCycleRepeat()) }
    }

    suspend fun addToQueue(track: Track): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { unwrapUnit(nativeAddToQueue(track.toJson().toString())) }
    }

    suspend fun playNext(track: Track): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { unwrapUnit(nativePlayNext(track.toJson().toString())) }
    }

    suspend fun playUpcoming(index: Int): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { unwrapUnit(nativePlayUpcoming(index)) }
    }

    suspend fun stop(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { unwrapUnit(nativeStop()) }
    }

    suspend fun getEqualizer(): Result<EqState> = withContext(Dispatchers.IO) {
        runCatching { EqState.fromJson(unwrapObject(nativeGetEqualizer())) }
    }

    suspend fun setEqualizer(
        enabled: Boolean,
        gains: List<Float>,
        preampAuto: Boolean,
        preampDb: Float,
        effectIndex: Int,
    ): Result<EqState> = withContext(Dispatchers.IO) {
        runCatching {
            val arr = JSONArray()
            gains.take(12).forEach { arr.put(it.toDouble()) }
            EqState.fromJson(
                unwrapObject(
                    nativeSetEqualizer(enabled, arr.toString(), preampAuto, preampDb, effectIndex)
                )
            )
        }
    }

    suspend fun clearCache(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { unwrapUnit(nativeClearCache()) }
    }
}
