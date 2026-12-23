//! JNI bridge exposing velkchor/rustify's real Rust core, audio DSP, and
//! playback engine to the native Kotlin/Compose Android client.

use jni::objects::{GlobalRef, JClass, JString};
use jni::sys::{jboolean, jfloat, jint, jlong, jstring, JNI_TRUE};
use jni::JNIEnv;
use rustify_audio::eq::{EqConfig, EqEffect, PRO_FREQ};
use rustify_core::catalog::{
    self, AlbumPage, ArtistPage, Card, EntityKind, HomeData, ImageSet, LibraryItem, LibraryKind,
    PlaylistPage, SearchData, TopResult, Track,
};
use rustify_core::login::{self, DevicePoll};
use rustify_core::lyrics::{self, Lyrics};
use rustify_core::user_data;
use rustify_core::{actions, ApiClient, AudioCache, AuthSession, Pathfinder, SpClient};
use rustify_player::{Player, PlayerCommand, PlayerState, RepeatMode, UpcomingSource};
use serde::{Deserialize, Serialize};
use std::fs;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::path::PathBuf;
use std::sync::{Mutex, OnceLock};

struct SessionRuntime {
    session: Option<AuthSession>,
    api: Option<ApiClient>,
    player: Option<Player>,
    username: Option<String>,
    eq: EqConfig,
}

struct AndroidEngine {
    rt: tokio::runtime::Runtime,
    state: Mutex<SessionRuntime>,
    /// Held alive for process lifetime so `ndk_context`'s jobject pointer remains valid for cpal.
    #[allow(dead_code)]
    app_context: GlobalRef,
}

static ENGINE: OnceLock<AndroidEngine> = OnceLock::new();

#[derive(Clone, Debug, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct EqStateDto {
    enabled: bool,
    gains: [f32; 12],
    preamp_auto: bool,
    preamp_db: f32,
    effect_index: usize,
    effect_label: String,
    frequencies: [f32; 12],
}

impl EqStateDto {
    fn from_config(cfg: EqConfig) -> Self {
        let (preamp_auto, preamp_db) = match cfg.preamp {
            None => (true, cfg.preamp_db(48_000.0)),
            Some(db) => (false, db),
        };
        Self {
            enabled: cfg.enabled,
            gains: cfg.gains,
            preamp_auto,
            preamp_db,
            effect_index: cfg.effect.index(),
            effect_label: cfg.effect.label().to_string(),
            frequencies: PRO_FREQ,
        }
    }

    fn to_config(&self) -> EqConfig {
        EqConfig {
            enabled: self.enabled,
            gains: self.gains,
            preamp: if self.preamp_auto {
                None
            } else {
                Some(self.preamp_db)
            },
            effect: EqEffect::from_index(self.effect_index),
        }
    }
}

#[derive(Serialize)]
struct ApiOk<T: Serialize> {
    ok: bool,
    data: T,
}

#[derive(Serialize)]
struct ApiErr {
    ok: bool,
    error: String,
}

fn ok_json<T: Serialize>(data: T) -> String {
    serde_json::to_string(&ApiOk { ok: true, data })
        .unwrap_or_else(|e| err_json(&format!("json serialize error: {e}")))
}

fn err_json(msg: &str) -> String {
    serde_json::to_string(&ApiErr {
        ok: false,
        error: msg.to_string(),
    })
    .unwrap_or_else(|_| r#"{"ok":false,"error":"serialization failure"}"#.to_string())
}

fn to_jstring(env: &mut JNIEnv, value: &str) -> jstring {
    match env.new_string(value) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

fn get_string(env: &mut JNIEnv, s: &JString) -> Result<String, String> {
    env.get_string(s)
        .map(|js| js.into())
        .map_err(|e| format!("invalid jstring: {e}"))
}

fn jni_json_result<F>(env: &mut JNIEnv, f: F) -> jstring
where
    F: FnOnce(&mut JNIEnv) -> Result<String, String>,
{
    let result = catch_unwind(AssertUnwindSafe(|| f(env)));
    let payload = match result {
        Ok(Ok(json)) => json,
        Ok(Err(e)) => {
            log::error!("JNI error: {e}");
            err_json(&e)
        }
        Err(panic) => {
            let msg = if let Some(s) = panic.downcast_ref::<&str>() {
                format!("rust panic: {s}")
            } else if let Some(s) = panic.downcast_ref::<String>() {
                format!("rust panic: {s}")
            } else {
                "rust panic".to_string()
            };
            log::error!("{msg}");
            err_json(&msg)
        }
    };
    to_jstring(env, &payload)
}

fn engine() -> Result<&'static AndroidEngine, String> {
    ENGINE
        .get()
        .ok_or_else(|| "engine not initialized".to_string())
}

fn eq_path() -> PathBuf {
    user_data::data_dir().join("eq.json")
}

fn load_eq_config() -> EqConfig {
    let Ok(bytes) = fs::read(eq_path()) else {
        return EqConfig::default();
    };
    let Ok(dto) = serde_json::from_slice::<EqStateDto>(&bytes) else {
        return EqConfig::default();
    };
    dto.to_config()
}

fn save_eq_config(cfg: EqConfig) {
    let path = eq_path();
    if let Some(parent) = path.parent() {
        let _ = fs::create_dir_all(parent);
    }
    let dto = EqStateDto::from_config(cfg);
    if let Ok(bytes) = serde_json::to_vec_pretty(&dto) {
        let tmp = path.with_extension("json.tmp");
        if fs::write(&tmp, bytes).is_ok() {
            let _ = fs::rename(&tmp, &path);
        }
    }
}

fn parse_repeat(s: &str) -> RepeatMode {
    match s {
        "context" => RepeatMode::Context,
        "track" => RepeatMode::Track,
        _ => RepeatMode::Off,
    }
}

fn repeat_str(mode: RepeatMode) -> &'static str {
    match mode {
        RepeatMode::Off => "off",
        RepeatMode::Context => "context",
        RepeatMode::Track => "track",
    }
}

fn entity_kind_str(kind: EntityKind) -> &'static str {
    match kind {
        EntityKind::Album => "album",
        EntityKind::Playlist => "playlist",
        EntityKind::Artist => "artist",
        EntityKind::Track => "track",
        EntityKind::Other => "other",
    }
}

fn library_kind_str(kind: LibraryKind) -> &'static str {
    match kind {
        LibraryKind::LikedSongs => "liked_songs",
        LibraryKind::YourEpisodes => "your_episodes",
        LibraryKind::Playlist => "playlist",
        LibraryKind::Artist => "artist",
        LibraryKind::Album => "album",
        LibraryKind::Show => "show",
        LibraryKind::Audiobook => "audiobook",
        LibraryKind::Episode => "episode",
        LibraryKind::Folder => "folder",
        LibraryKind::Other => "other",
    }
}

fn setup_session(eng: &AndroidEngine, session: AuthSession) -> String {
    let api = ApiClient::from_session(&session);
    let prefs = user_data::load_preferences();
    let max_bytes = prefs.audio_cache_limit_mb.max(64).saturating_mul(1024 * 1024);
    let cache = AudioCache::new(user_data::data_dir().join("cache").join("audio"), max_bytes);
    let player = Player::spawn_with(session.clone(), cache);

    let eq = {
        let guard = eng.state.lock().unwrap_or_else(|e| e.into_inner());
        guard.eq
    };
    player.equalizer().configure(eq);
    player.set_volume(prefs.volume.clamp(0.0, 1.0));
    player.set_shuffle(prefs.shuffle);
    player.set_repeat(parse_repeat(&prefs.repeat));
    player.set_auto_advance(prefs.auto_advance);

    let username = session.username();
    let mut guard = eng.state.lock().unwrap_or_else(|e| e.into_inner());
    if let Some(old_player) = guard.player.take() {
        old_player.stop();
    }
    guard.session = Some(session);
    guard.api = Some(api);
    guard.player = Some(player);
    guard.username = username.clone();
    username.unwrap_or_default()
}

fn current_api(eng: &AndroidEngine) -> Result<(ApiClient, Option<String>), String> {
    let guard = eng.state.lock().unwrap_or_else(|e| e.into_inner());
    let api = guard
        .api
        .clone()
        .ok_or_else(|| "not signed in".to_string())?;
    Ok((api, guard.username.clone()))
}

fn current_player(eng: &AndroidEngine) -> Result<Player, String> {
    let guard = eng.state.lock().unwrap_or_else(|e| e.into_inner());
    guard
        .player
        .clone()
        .ok_or_else(|| "player not active".to_string())
}

fn pick_art(art: &ImageSet, target: u32) -> Option<String> {
    art.pick(target)
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct InitDto {
    logged_in: bool,
    username: Option<String>,
    eq: EqStateDto,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct DeviceCodeDto {
    device_code: String,
    user_code: String,
    verification_uri: String,
    verification_uri_complete: String,
    expires_in: u64,
    interval: u64,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct DevicePollDto {
    status: String,
    username: Option<String>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct ProfileDto {
    uri: String,
    username: String,
    display_name: String,
    avatar_url: Option<String>,
    product: String,
    country: String,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct CardDto {
    uri: String,
    kind: String,
    title: String,
    subtitle: String,
    art_url: Option<String>,
    color: Option<u32>,
    round: bool,
    track: Option<Track>,
}

impl From<&Card> for CardDto {
    fn from(c: &Card) -> Self {
        Self {
            uri: c.uri.clone(),
            kind: entity_kind_str(c.kind).to_string(),
            title: c.title.clone(),
            subtitle: c.subtitle.clone(),
            art_url: pick_art(&c.art, 320),
            color: c.color,
            round: c.round,
            track: c.track.clone(),
        }
    }
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct HomeChipDto {
    id: String,
    label: String,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct HomeSectionDto {
    title: String,
    subtitle: String,
    cards: Vec<CardDto>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct HomeDataDto {
    greeting: String,
    chips: Vec<HomeChipDto>,
    sections: Vec<HomeSectionDto>,
}

impl From<&HomeData> for HomeDataDto {
    fn from(h: &HomeData) -> Self {
        Self {
            greeting: h.greeting.clone(),
            chips: h
                .chips
                .iter()
                .map(|c| HomeChipDto {
                    id: c.id.clone(),
                    label: c.label.clone(),
                })
                .collect(),
            sections: h
                .sections
                .iter()
                .map(|s| HomeSectionDto {
                    title: s.title.clone(),
                    subtitle: s.subtitle.clone(),
                    cards: s.cards.iter().map(CardDto::from).collect(),
                })
                .collect(),
        }
    }
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct SearchDataDto {
    query: String,
    top_card: Option<CardDto>,
    top_track: Option<Track>,
    tracks: Vec<Track>,
    albums: Vec<CardDto>,
    artists: Vec<CardDto>,
    playlists: Vec<CardDto>,
}

impl From<&SearchData> for SearchDataDto {
    fn from(s: &SearchData) -> Self {
        let (top_card, top_track) = match &s.top {
            Some(TopResult::Card(c)) => (Some(CardDto::from(c)), None),
            Some(TopResult::Track(t)) => (None, Some(t.clone())),
            None => (None, None),
        };
        Self {
            query: s.query.clone(),
            top_card,
            top_track,
            tracks: s.tracks.clone(),
            albums: s.albums.iter().map(CardDto::from).collect(),
            artists: s.artists.iter().map(CardDto::from).collect(),
            playlists: s.playlists.iter().map(CardDto::from).collect(),
        }
    }
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct LibraryItemDto {
    uri: String,
    kind: String,
    name: String,
    subtitle: String,
    art_url: Option<String>,
    color: Option<u32>,
    pinned: bool,
    count: Option<u64>,
}

impl From<&LibraryItem> for LibraryItemDto {
    fn from(i: &LibraryItem) -> Self {
        Self {
            uri: i.uri.clone(),
            kind: library_kind_str(i.kind).to_string(),
            name: i.name.clone(),
            subtitle: i.subtitle.clone(),
            art_url: pick_art(&i.art, 256),
            color: i.color,
            pinned: i.pinned,
            count: i.count,
        }
    }
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct PlaylistPageDto {
    uri: String,
    title: String,
    description: String,
    owner: String,
    art_url: Option<String>,
    color: Option<u32>,
    tracks: Vec<Track>,
    total_tracks: u64,
    total_ms: u64,
}

impl From<&PlaylistPage> for PlaylistPageDto {
    fn from(p: &PlaylistPage) -> Self {
        Self {
            uri: p.uri.clone(),
            title: p.title.clone(),
            description: p.description.clone(),
            owner: p.owner.clone(),
            art_url: pick_art(&p.art, 640),
            color: p.color,
            tracks: p.tracks.clone(),
            total_tracks: p.total_tracks,
            total_ms: p.total_ms,
        }
    }
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct AlbumPageDto {
    uri: String,
    title: String,
    artist_names: String,
    art_url: Option<String>,
    color: Option<u32>,
    tracks: Vec<Track>,
    total_ms: u64,
    year: String,
    album_type: String,
    label: String,
}

impl From<&AlbumPage> for AlbumPageDto {
    fn from(a: &AlbumPage) -> Self {
        Self {
            uri: a.uri.clone(),
            title: a.title.clone(),
            artist_names: a.artist_names.clone(),
            art_url: pick_art(&a.art, 640),
            color: a.color,
            tracks: a.tracks.clone(),
            total_ms: a.total_ms,
            year: a.year.clone(),
            album_type: a.album_type.clone(),
            label: a.label.clone(),
        }
    }
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct ArtistPageDto {
    uri: String,
    name: String,
    bio: String,
    monthly_listeners: u64,
    followers: u64,
    art_url: Option<String>,
    header_art_url: Option<String>,
    color: Option<u32>,
    top_tracks: Vec<Track>,
    albums: Vec<CardDto>,
    singles: Vec<CardDto>,
    verified: bool,
}

impl From<&ArtistPage> for ArtistPageDto {
    fn from(a: &ArtistPage) -> Self {
        Self {
            uri: a.uri.clone(),
            name: a.name.clone(),
            bio: a.bio.clone(),
            monthly_listeners: a.monthly_listeners,
            followers: a.followers,
            art_url: pick_art(&a.art, 640),
            header_art_url: pick_art(&a.header_art, 1080),
            color: a.color,
            top_tracks: a.top_tracks.clone(),
            albums: a.albums.iter().map(CardDto::from).collect(),
            singles: a.singles.iter().map(CardDto::from).collect(),
            verified: a.verified,
        }
    }
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct LyricLineDto {
    start_ms: u64,
    end_ms: Option<u64>,
    words: String,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct LyricsDto {
    sync_type: String,
    lines: Vec<LyricLineDto>,
    provider: Option<String>,
    is_rtl: bool,
}

impl From<&Lyrics> for LyricsDto {
    fn from(l: &Lyrics) -> Self {
        Self {
            sync_type: l.sync_type.clone(),
            lines: l
                .lines
                .iter()
                .map(|ln| LyricLineDto {
                    start_ms: ln.start_ms,
                    end_ms: ln.end_ms,
                    words: ln.words.clone(),
                })
                .collect(),
            provider: l.provider_display_name.clone().or_else(|| l.provider.clone()),
            is_rtl: l.is_rtl,
        }
    }
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct UpcomingItemDto {
    source: String,
    track: Track,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct PlayerStateDto {
    now_playing: Option<Track>,
    context_uri: String,
    context_label: String,
    context_len: usize,
    context_index: usize,
    shuffle: bool,
    repeat: String,
    audio_loading: bool,
    playing: bool,
    paused: bool,
    position_ms: u64,
    duration_ms: u64,
    volume: f32,
    error: Option<String>,
    error_serial: u64,
    format_label: String,
    upcoming: Vec<UpcomingItemDto>,
}

impl From<&PlayerState> for PlayerStateDto {
    fn from(st: &PlayerState) -> Self {
        let upcoming = st
            .upcoming
            .iter()
            .take(50)
            .map(|u| {
                let source = match u.source {
                    UpcomingSource::UserQueue(_) => "queue",
                    UpcomingSource::Context(_) => "context",
                    UpcomingSource::Autoplay(_) => "autoplay",
                };
                UpcomingItemDto {
                    source: source.to_string(),
                    track: u.track.clone(),
                }
            })
            .collect();
        Self {
            now_playing: st.now_playing.clone(),
            context_uri: st.context_uri.clone(),
            context_label: st.context_label.clone(),
            context_len: st.context_len,
            context_index: st.context_index,
            shuffle: st.shuffle,
            repeat: repeat_str(st.repeat).to_string(),
            audio_loading: st.audio_loading,
            playing: st.playing,
            paused: st.paused,
            position_ms: st.position_ms,
            duration_ms: st.duration_ms,
            volume: st.volume,
            error: st.error.clone(),
            error_serial: st.error_serial,
            format_label: st.format_label.clone(),
            upcoming,
        }
    }
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct LikeStatusDto {
    uri: String,
    liked: bool,
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeInit(
    mut env: JNIEnv,
    _class: JClass,
    app_context: jni::objects::JObject,
    data_dir: JString,
    locale: JString,
) -> jstring {
    jni_json_result(&mut env, |env| {
        #[cfg(target_os = "android")]
        android_logger::init_once(
            android_logger::Config::default()
                .with_max_level(log::LevelFilter::Info)
                .with_tag("RustifyCore"),
        );

        let dir = get_string(env, &data_dir)?;
        let lang = get_string(env, &locale)?;
        user_data::set_data_dir(PathBuf::from(&dir));
        if !lang.is_empty() {
            rustify_core::client::set_accept_language(&lang);
        }

        if ENGINE.get().is_none() {
            let vm = env
                .get_java_vm()
                .map_err(|e| format!("get_java_vm: {e}"))?;
            let global_ctx = env
                .new_global_ref(&app_context)
                .map_err(|e| format!("new_global_ref: {e}"))?;

            #[cfg(target_os = "android")]
            unsafe {
                ndk_context::initialize_android_context(
                    vm.get_java_vm_pointer().cast(),
                    global_ctx.as_obj().as_raw().cast(),
                );
            }

            let rt = tokio::runtime::Builder::new_multi_thread()
                .worker_threads(2)
                .enable_all()
                .build()
                .map_err(|e| format!("tokio runtime: {e}"))?;

            let eq = load_eq_config();
            let eng = AndroidEngine {
                rt,
                state: Mutex::new(SessionRuntime {
                    session: None,
                    api: None,
                    player: None,
                    username: None,
                    eq,
                }),
                app_context: global_ctx,
            };
            let _ = ENGINE.set(eng);
            log::info!("RustifyCore initialized with data_dir={dir}, locale={lang}");
        }

        let eng = engine()?;
        let has_stored = login::load_stored_session().is_some();
        let already_logged = {
            let guard = eng.state.lock().unwrap_or_else(|e| e.into_inner());
            guard.session.is_some()
        };
        if has_stored && !already_logged {
            match eng.rt.block_on(AuthSession::from_default()) {
                Ok(session) => {
                    setup_session(eng, session);
                }
                Err(err) => {
                    log::warn!("stored session restore failed: {err}");
                }
            }
        }

        let guard = eng.state.lock().unwrap_or_else(|e| e.into_inner());
        Ok(ok_json(InitDto {
            logged_in: guard.session.is_some(),
            username: guard.username.clone(),
            eq: EqStateDto::from_config(guard.eq),
        }))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeStartDeviceLogin(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let code = eng
            .rt
            .block_on(login::start_device_login(login::DEFAULT_SCOPES))
            .map_err(|e| e.to_string())?;
        Ok(ok_json(DeviceCodeDto {
            device_code: code.device_code,
            user_code: code.user_code,
            verification_uri: code.verification_uri,
            verification_uri_complete: code.verification_uri_complete,
            expires_in: code.expires_in,
            interval: code.interval,
        }))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativePollDeviceLogin(
    mut env: JNIEnv,
    _class: JClass,
    device_code: JString,
) -> jstring {
    jni_json_result(&mut env, |env| {
        let eng = engine()?;
        let code = get_string(env, &device_code)?;
        let poll = eng
            .rt
            .block_on(login::poll_device_token(&code))
            .map_err(|e| e.to_string())?;
        match poll {
            DevicePoll::Pending => Ok(ok_json(DevicePollDto {
                status: "pending".into(),
                username: None,
            })),
            DevicePoll::Expired => Ok(ok_json(DevicePollDto {
                status: "expired".into(),
                username: None,
            })),
            DevicePoll::Denied => Ok(ok_json(DevicePollDto {
                status: "denied".into(),
                username: None,
            })),
            DevicePoll::Approved(mut stored) => {
                if let Some(username) = eng
                    .rt
                    .block_on(login::fetch_current_username(&stored.access_token))
                {
                    stored.username = Some(username);
                }
                login::save_stored_session(&stored).map_err(|e| e.to_string())?;
                let session = eng
                    .rt
                    .block_on(AuthSession::from_default())
                    .map_err(|e| e.to_string())?;
                let username = setup_session(eng, session);
                Ok(ok_json(DevicePollDto {
                    status: "approved".into(),
                    username: (!username.is_empty()).then_some(username),
                }))
            }
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeLogout(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        {
            let mut guard = eng.state.lock().unwrap_or_else(|e| e.into_inner());
            if let Some(player) = guard.player.take() {
                player.stop();
            }
            guard.api = None;
            guard.session = None;
            guard.username = None;
        }
        login::logout().map_err(|e| e.to_string())?;
        Ok(ok_json(true))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeGetProfile(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let (api, fallback_user) = current_api(eng)?;
        let (profile_res, summary_res) = eng
            .rt
            .block_on(async { tokio::join!(actions::load_profile(&api), actions::account_summary(&api)) });
        let (product, country) = summary_res.unwrap_or_default();
        let dto = match profile_res {
            Ok(p) => ProfileDto {
                uri: p.uri,
                username: if p.username.is_empty() {
                    fallback_user.unwrap_or_default()
                } else {
                    p.username
                },
                display_name: p.display_name,
                avatar_url: pick_art(&p.avatar, 256),
                product,
                country,
            },
            Err(err) => {
                if let Some(u) = fallback_user {
                    ProfileDto {
                        uri: format!("spotify:user:{u}"),
                        username: u.clone(),
                        display_name: u,
                        avatar_url: None,
                        product,
                        country,
                    }
                } else {
                    return Err(err.to_string());
                }
            }
        };
        Ok(ok_json(dto))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeLoadHome(
    mut env: JNIEnv,
    _class: JClass,
    facet: JString,
) -> jstring {
    jni_json_result(&mut env, |env| {
        let eng = engine()?;
        let (api, _) = current_api(eng)?;
        let facet = get_string(env, &facet)?;
        let pf = Pathfinder::new(api);
        let data = eng
            .rt
            .block_on(catalog::load_home(&pf, &facet))
            .map_err(|e| e.to_string())?;
        Ok(ok_json(HomeDataDto::from(&data)))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeSearch(
    mut env: JNIEnv,
    _class: JClass,
    query: JString,
) -> jstring {
    jni_json_result(&mut env, |env| {
        let eng = engine()?;
        let (api, _) = current_api(eng)?;
        let q = get_string(env, &query)?;
        let pf = Pathfinder::new(api);
        let data = eng
            .rt
            .block_on(catalog::load_search(&pf, &q))
            .map_err(|e| e.to_string())?;
        Ok(ok_json(SearchDataDto::from(&data)))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeLoadLibrary(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let (api, user) = current_api(eng)?;
        let pf = Pathfinder::new(api);
        let lib = eng
            .rt
            .block_on(catalog::load_library_v3(&pf, user.as_deref()))
            .map_err(|e| e.to_string())?;
        let items: Vec<LibraryItemDto> = lib.items.iter().map(LibraryItemDto::from).collect();
        Ok(ok_json(items))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeLoadLikedSongs(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let (api, user) = current_api(eng)?;
        let sp = SpClient::new(api.clone());
        let page = eng
            .rt
            .block_on(catalog::load_liked_songs_for(&sp, &api, user.as_deref()))
            .map_err(|e| e.to_string())?;
        user_data::save_liked(&page.tracks);
        Ok(ok_json(PlaylistPageDto::from(&page)))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeLoadPlaylist(
    mut env: JNIEnv,
    _class: JClass,
    uri: JString,
) -> jstring {
    jni_json_result(&mut env, |env| {
        let eng = engine()?;
        let (api, user) = current_api(eng)?;
        let uri = get_string(env, &uri)?;
        let sp = SpClient::new(api.clone());
        let page = eng
            .rt
            .block_on(catalog::load_playlist_for(&sp, &api, &uri, user.as_deref()))
            .map_err(|e| e.to_string())?;
        Ok(ok_json(PlaylistPageDto::from(&page)))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeLoadAlbum(
    mut env: JNIEnv,
    _class: JClass,
    uri: JString,
) -> jstring {
    jni_json_result(&mut env, |env| {
        let eng = engine()?;
        let (api, _) = current_api(eng)?;
        let uri = get_string(env, &uri)?;
        let pf = Pathfinder::new(api);
        let page = eng
            .rt
            .block_on(catalog::load_album(&pf, &uri))
            .map_err(|e| e.to_string())?;
        Ok(ok_json(AlbumPageDto::from(&page)))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeLoadArtist(
    mut env: JNIEnv,
    _class: JClass,
    uri: JString,
) -> jstring {
    jni_json_result(&mut env, |env| {
        let eng = engine()?;
        let (api, _) = current_api(eng)?;
        let uri = get_string(env, &uri)?;
        let pf = Pathfinder::new(api);
        let page = eng
            .rt
            .block_on(catalog::load_artist(&pf, &uri))
            .map_err(|e| e.to_string())?;
        Ok(ok_json(ArtistPageDto::from(&page)))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeLoadLyrics(
    mut env: JNIEnv,
    _class: JClass,
    track_uri: JString,
) -> jstring {
    jni_json_result(&mut env, |env| {
        let eng = engine()?;
        let (api, _) = current_api(eng)?;
        let uri = get_string(env, &track_uri)?;
        let data = eng
            .rt
            .block_on(lyrics::load_lyrics(&api, &uri))
            .map_err(|e| e.to_string())?;
        Ok(ok_json(LyricsDto::from(&data)))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeToggleLike(
    mut env: JNIEnv,
    _class: JClass,
    track_uri: JString,
    like: jboolean,
) -> jstring {
    jni_json_result(&mut env, |env| {
        let eng = engine()?;
        let (api, _) = current_api(eng)?;
        let uri = get_string(env, &track_uri)?;
        let uris = vec![uri];
        if like == JNI_TRUE {
            eng.rt
                .block_on(actions::like_tracks(&api, &uris))
                .map_err(|e| e.to_string())?;
        } else {
            eng.rt
                .block_on(actions::unlike_tracks(&api, &uris))
                .map_err(|e| e.to_string())?;
        }
        Ok(ok_json(like == JNI_TRUE))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeCheckLiked(
    mut env: JNIEnv,
    _class: JClass,
    uris_json: JString,
) -> jstring {
    jni_json_result(&mut env, |env| {
        let eng = engine()?;
        let (api, _) = current_api(eng)?;
        let raw = get_string(env, &uris_json)?;
        let uris: Vec<String> = serde_json::from_str(&raw).map_err(|e| format!("uris json: {e}"))?;
        let res = eng
            .rt
            .block_on(actions::are_in_library(&api, &uris))
            .map_err(|e| e.to_string())?;
        let out: Vec<LikeStatusDto> = res
            .into_iter()
            .map(|(uri, liked)| LikeStatusDto { uri, liked })
            .collect();
        Ok(ok_json(out))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeGetPlayerState(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let guard = eng.state.lock().unwrap_or_else(|e| e.into_inner());
        let state = guard
            .player
            .as_ref()
            .map(|p| p.snapshot())
            .unwrap_or_else(|| std::sync::Arc::new(PlayerState::default()));
        Ok(ok_json(PlayerStateDto::from(state.as_ref())))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativePlayContext(
    mut env: JNIEnv,
    _class: JClass,
    label: JString,
    uri: JString,
    tracks_json: JString,
    start_index: jint,
) -> jstring {
    jni_json_result(&mut env, |env| {
        let eng = engine()?;
        let player = current_player(eng)?;
        let label = get_string(env, &label)?;
        let uri = get_string(env, &uri)?;
        let tracks_raw = get_string(env, &tracks_json)?;
        let tracks: Vec<Track> =
            serde_json::from_str(&tracks_raw).map_err(|e| format!("tracks json: {e}"))?;
        if tracks.is_empty() {
            return Err("empty track list".into());
        }
        let start = (start_index.max(0) as usize).min(tracks.len() - 1);
        player.play_context(label, uri, tracks, start);
        Ok(ok_json(true))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativePlayTrack(
    mut env: JNIEnv,
    _class: JClass,
    track_json: JString,
) -> jstring {
    jni_json_result(&mut env, |env| {
        let eng = engine()?;
        let player = current_player(eng)?;
        let raw = get_string(env, &track_json)?;
        let track: Track = serde_json::from_str(&raw).map_err(|e| format!("track json: {e}"))?;
        player.play_track(track);
        Ok(ok_json(true))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeTogglePause(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let player = current_player(eng)?;
        player.toggle_pause();
        Ok(ok_json(true))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeSetPaused(
    mut env: JNIEnv,
    _class: JClass,
    paused: jboolean,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let player = current_player(eng)?;
        player.send(PlayerCommand::SetPaused(paused == JNI_TRUE));
        Ok(ok_json(true))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeNext(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let player = current_player(eng)?;
        player.next();
        Ok(ok_json(true))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativePrevious(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let player = current_player(eng)?;
        player.previous();
        Ok(ok_json(true))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeSeekMs(
    mut env: JNIEnv,
    _class: JClass,
    ms: jlong,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let player = current_player(eng)?;
        player.seek_ms(ms.max(0) as u64);
        Ok(ok_json(true))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeSetVolume(
    mut env: JNIEnv,
    _class: JClass,
    volume: jfloat,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let player = current_player(eng)?;
        let vol = volume.clamp(0.0, 1.0);
        player.set_volume(vol);
        let mut prefs = user_data::load_preferences();
        prefs.volume = vol;
        user_data::save_preferences(&prefs);
        Ok(ok_json(vol))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeToggleShuffle(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let player = current_player(eng)?;
        let next = !player.snapshot().shuffle;
        player.set_shuffle(next);
        let mut prefs = user_data::load_preferences();
        prefs.shuffle = next;
        user_data::save_preferences(&prefs);
        Ok(ok_json(next))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeCycleRepeat(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let player = current_player(eng)?;
        let next = match player.snapshot().repeat {
            RepeatMode::Off => RepeatMode::Context,
            RepeatMode::Context => RepeatMode::Track,
            RepeatMode::Track => RepeatMode::Off,
        };
        player.set_repeat(next);
        let mut prefs = user_data::load_preferences();
        prefs.repeat = repeat_str(next).to_string();
        user_data::save_preferences(&prefs);
        Ok(ok_json(repeat_str(next)))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeAddToQueue(
    mut env: JNIEnv,
    _class: JClass,
    track_json: JString,
) -> jstring {
    jni_json_result(&mut env, |env| {
        let eng = engine()?;
        let player = current_player(eng)?;
        let raw = get_string(env, &track_json)?;
        let track: Track = serde_json::from_str(&raw).map_err(|e| format!("track json: {e}"))?;
        player.add_to_queue(track);
        Ok(ok_json(true))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativePlayNext(
    mut env: JNIEnv,
    _class: JClass,
    track_json: JString,
) -> jstring {
    jni_json_result(&mut env, |env| {
        let eng = engine()?;
        let player = current_player(eng)?;
        let raw = get_string(env, &track_json)?;
        let track: Track = serde_json::from_str(&raw).map_err(|e| format!("track json: {e}"))?;
        player.play_next(track);
        Ok(ok_json(true))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativePlayUpcoming(
    mut env: JNIEnv,
    _class: JClass,
    index: jint,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let player = current_player(eng)?;
        player.play_upcoming(index.max(0) as usize);
        Ok(ok_json(true))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeStop(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let player = current_player(eng)?;
        player.stop();
        Ok(ok_json(true))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeGetEqualizer(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let eng = engine()?;
        let guard = eng.state.lock().unwrap_or_else(|e| e.into_inner());
        Ok(ok_json(EqStateDto::from_config(guard.eq)))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeSetEqualizer(
    mut env: JNIEnv,
    _class: JClass,
    enabled: jboolean,
    gains_json: JString,
    preamp_auto: jboolean,
    preamp_db: jfloat,
    effect_index: jint,
) -> jstring {
    jni_json_result(&mut env, |env| {
        let eng = engine()?;
        let raw = get_string(env, &gains_json)?;
        let parsed: Vec<f32> =
            serde_json::from_str(&raw).map_err(|e| format!("gains json: {e}"))?;
        let mut gains = [0.0f32; 12];
        for (i, v) in parsed.iter().take(12).enumerate() {
            gains[i] = v.clamp(-6.0, 6.0);
        }
        let cfg = EqConfig {
            enabled: enabled == JNI_TRUE,
            gains,
            preamp: if preamp_auto == JNI_TRUE {
                None
            } else {
                Some(preamp_db.clamp(-18.0, 6.0))
            },
            effect: EqEffect::from_index(effect_index.max(0) as usize),
        };
        save_eq_config(cfg);
        let mut guard = eng.state.lock().unwrap_or_else(|e| e.into_inner());
        guard.eq = cfg;
        if let Some(player) = guard.player.as_ref() {
            player.equalizer().configure(cfg);
        }
        Ok(ok_json(EqStateDto::from_config(cfg)))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_velkchor_rustify_core_NativeBridge_nativeClearCache(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    jni_json_result(&mut env, |_| {
        let dir = user_data::data_dir().join("cache").join("audio");
        if dir.exists() {
            let _ = fs::remove_dir_all(&dir);
        }
        let _ = fs::create_dir_all(&dir);
        Ok(ok_json(true))
    })
}
