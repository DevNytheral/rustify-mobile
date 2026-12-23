//! C-ABI FFI bridge exposing velkchor/rustify's real Rust core, audio DSP, and
//! playback engine to the native SwiftUI iOS client.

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
use std::ffi::{CStr, CString};
use std::fs;
use std::os::raw::c_char;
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

struct IosEngine {
    rt: tokio::runtime::Runtime,
    state: Mutex<SessionRuntime>,
}

static ENGINE: OnceLock<IosEngine> = OnceLock::new();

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

fn into_c_string(s: String) -> *mut c_char {
    let clean = if s.contains('\0') {
        s.replace('\0', "")
    } else {
        s
    };
    match CString::new(clean) {
        Ok(cs) => cs.into_raw(),
        Err(_) => CString::new(r#"{"ok":false,"error":"cstring conversion failure"}"#)
            .expect("static fallback string has no interior NUL")
            .into_raw(),
    }
}

fn engine() -> Result<&'static IosEngine, String> {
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

fn setup_session(eng: &IosEngine, session: AuthSession) -> String {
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

fn current_api(eng: &IosEngine) -> Result<(ApiClient, Option<String>), String> {
    let guard = eng.state.lock().unwrap_or_else(|e| e.into_inner());
    let api = guard
        .api
        .clone()
        .ok_or_else(|| "not signed in".to_string())?;
    Ok((api, guard.username.clone()))
}

fn current_player(eng: &IosEngine) -> Result<Player, String> {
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

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct InitArgs {
    data_dir: String,
    #[serde(default)]
    locale: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct DeviceCodeArgs {
    device_code: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct FacetArgs {
    #[serde(default)]
    facet: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct QueryArgs {
    query: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct UriArgs {
    uri: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct TrackUriArgs {
    track_uri: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct ToggleLikeArgs {
    track_uri: String,
    like: bool,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct UrisArgs {
    uris: Vec<String>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct PlayContextArgs {
    label: String,
    uri: String,
    tracks: Vec<Track>,
    #[serde(default)]
    start_index: i64,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct TrackArgs {
    track: Track,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct PausedArgs {
    paused: bool,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct SeekArgs {
    ms: i64,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct VolumeArgs {
    volume: f32,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct IndexArgs {
    index: i64,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct SetEqualizerArgs {
    enabled: bool,
    gains: Vec<f32>,
    preamp_auto: bool,
    preamp_db: f32,
    effect_index: usize,
}

fn parse_args<T: for<'de> Deserialize<'de>>(args_json: &str) -> Result<T, String> {
    let raw = if args_json.trim().is_empty() {
        "{}"
    } else {
        args_json
    };
    serde_json::from_str(raw).map_err(|e| format!("invalid arguments json: {e}"))
}

fn dispatch(method: &str, args_json: &str) -> Result<String, String> {
    match method {
        "init" => {
            let args: InitArgs = parse_args(args_json)?;
            if args.data_dir.trim().is_empty() {
                return Err("dataDir must not be empty".into());
            }
            let dir = PathBuf::from(&args.data_dir);
            let _ = fs::create_dir_all(&dir);
            user_data::set_data_dir(dir);
            if !args.locale.is_empty() {
                rustify_core::client::set_accept_language(&args.locale);
            }
            if ENGINE.get().is_none() {
                let rt = tokio::runtime::Builder::new_multi_thread()
                    .worker_threads(2)
                    .enable_all()
                    .build()
                    .map_err(|e| format!("tokio runtime: {e}"))?;
                let eq = load_eq_config();
                let eng = IosEngine {
                    rt,
                    state: Mutex::new(SessionRuntime {
                        session: None,
                        api: None,
                        player: None,
                        username: None,
                        eq,
                    }),
                };
                let _ = ENGINE.set(eng);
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
        }
        "startDeviceLogin" => {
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
        }
        "pollDeviceLogin" => {
            let args: DeviceCodeArgs = parse_args(args_json)?;
            let eng = engine()?;
            let poll = eng
                .rt
                .block_on(login::poll_device_token(&args.device_code))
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
        }
        "logout" => {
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
        }
        "getProfile" => {
            let eng = engine()?;
            let (api, fallback_user) = current_api(eng)?;
            let (profile_res, summary_res) = eng.rt.block_on(async {
                tokio::join!(actions::load_profile(&api), actions::account_summary(&api))
            });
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
        }
        "loadHome" => {
            let args: FacetArgs = parse_args(args_json)?;
            let eng = engine()?;
            let (api, _) = current_api(eng)?;
            let pf = Pathfinder::new(api);
            let data = eng
                .rt
                .block_on(catalog::load_home(&pf, &args.facet))
                .map_err(|e| e.to_string())?;
            Ok(ok_json(HomeDataDto::from(&data)))
        }
        "search" => {
            let args: QueryArgs = parse_args(args_json)?;
            let eng = engine()?;
            let (api, _) = current_api(eng)?;
            let pf = Pathfinder::new(api);
            let data = eng
                .rt
                .block_on(catalog::load_search(&pf, &args.query))
                .map_err(|e| e.to_string())?;
            Ok(ok_json(SearchDataDto::from(&data)))
        }
        "loadLibrary" => {
            let eng = engine()?;
            let (api, user) = current_api(eng)?;
            let pf = Pathfinder::new(api);
            let lib = eng
                .rt
                .block_on(catalog::load_library_v3(&pf, user.as_deref()))
                .map_err(|e| e.to_string())?;
            let items: Vec<LibraryItemDto> = lib.items.iter().map(LibraryItemDto::from).collect();
            Ok(ok_json(items))
        }
        "loadLikedSongs" => {
            let eng = engine()?;
            let (api, user) = current_api(eng)?;
            let sp = SpClient::new(api.clone());
            let page = eng
                .rt
                .block_on(catalog::load_liked_songs_for(&sp, &api, user.as_deref()))
                .map_err(|e| e.to_string())?;
            user_data::save_liked(&page.tracks);
            Ok(ok_json(PlaylistPageDto::from(&page)))
        }
        "loadPlaylist" => {
            let args: UriArgs = parse_args(args_json)?;
            let eng = engine()?;
            let (api, user) = current_api(eng)?;
            let sp = SpClient::new(api.clone());
            let page = eng
                .rt
                .block_on(catalog::load_playlist_for(
                    &sp,
                    &api,
                    &args.uri,
                    user.as_deref(),
                ))
                .map_err(|e| e.to_string())?;
            Ok(ok_json(PlaylistPageDto::from(&page)))
        }
        "loadAlbum" => {
            let args: UriArgs = parse_args(args_json)?;
            let eng = engine()?;
            let (api, _) = current_api(eng)?;
            let pf = Pathfinder::new(api);
            let page = eng
                .rt
                .block_on(catalog::load_album(&pf, &args.uri))
                .map_err(|e| e.to_string())?;
            Ok(ok_json(AlbumPageDto::from(&page)))
        }
        "loadArtist" => {
            let args: UriArgs = parse_args(args_json)?;
            let eng = engine()?;
            let (api, _) = current_api(eng)?;
            let pf = Pathfinder::new(api);
            let page = eng
                .rt
                .block_on(catalog::load_artist(&pf, &args.uri))
                .map_err(|e| e.to_string())?;
            Ok(ok_json(ArtistPageDto::from(&page)))
        }
        "loadLyrics" => {
            let args: TrackUriArgs = parse_args(args_json)?;
            let eng = engine()?;
            let (api, _) = current_api(eng)?;
            let data = eng
                .rt
                .block_on(lyrics::load_lyrics(&api, &args.track_uri))
                .map_err(|e| e.to_string())?;
            Ok(ok_json(LyricsDto::from(&data)))
        }
        "toggleLike" => {
            let args: ToggleLikeArgs = parse_args(args_json)?;
            let eng = engine()?;
            let (api, _) = current_api(eng)?;
            let uris = vec![args.track_uri];
            if args.like {
                eng.rt
                    .block_on(actions::like_tracks(&api, &uris))
                    .map_err(|e| e.to_string())?;
            } else {
                eng.rt
                    .block_on(actions::unlike_tracks(&api, &uris))
                    .map_err(|e| e.to_string())?;
            }
            Ok(ok_json(args.like))
        }
        "checkLiked" => {
            let args: UrisArgs = parse_args(args_json)?;
            let eng = engine()?;
            let (api, _) = current_api(eng)?;
            let res = eng
                .rt
                .block_on(actions::are_in_library(&api, &args.uris))
                .map_err(|e| e.to_string())?;
            let out: Vec<LikeStatusDto> = res
                .into_iter()
                .map(|(uri, liked)| LikeStatusDto { uri, liked })
                .collect();
            Ok(ok_json(out))
        }
        "getPlayerState" => {
            let eng = engine()?;
            let guard = eng.state.lock().unwrap_or_else(|e| e.into_inner());
            let state = guard
                .player
                .as_ref()
                .map(|p| p.snapshot())
                .unwrap_or_else(|| std::sync::Arc::new(PlayerState::default()));
            Ok(ok_json(PlayerStateDto::from(state.as_ref())))
        }
        "playContext" => {
            let args: PlayContextArgs = parse_args(args_json)?;
            let eng = engine()?;
            let player = current_player(eng)?;
            if args.tracks.is_empty() {
                return Err("empty track list".into());
            }
            let start = (args.start_index.max(0) as usize).min(args.tracks.len() - 1);
            player.play_context(args.label, args.uri, args.tracks, start);
            Ok(ok_json(true))
        }
        "playTrack" => {
            let args: TrackArgs = parse_args(args_json)?;
            let eng = engine()?;
            let player = current_player(eng)?;
            player.play_track(args.track);
            Ok(ok_json(true))
        }
        "togglePause" => {
            let eng = engine()?;
            let player = current_player(eng)?;
            player.toggle_pause();
            Ok(ok_json(true))
        }
        "setPaused" => {
            let args: PausedArgs = parse_args(args_json)?;
            let eng = engine()?;
            let player = current_player(eng)?;
            player.send(PlayerCommand::SetPaused(args.paused));
            Ok(ok_json(true))
        }
        "next" => {
            let eng = engine()?;
            let player = current_player(eng)?;
            player.next();
            Ok(ok_json(true))
        }
        "previous" => {
            let eng = engine()?;
            let player = current_player(eng)?;
            player.previous();
            Ok(ok_json(true))
        }
        "stop" => {
            let eng = engine()?;
            let player = current_player(eng)?;
            player.stop();
            Ok(ok_json(true))
        }
        "seekMs" => {
            let args: SeekArgs = parse_args(args_json)?;
            let eng = engine()?;
            let player = current_player(eng)?;
            player.seek_ms(args.ms.max(0) as u64);
            Ok(ok_json(true))
        }
        "setVolume" => {
            let args: VolumeArgs = parse_args(args_json)?;
            let eng = engine()?;
            let player = current_player(eng)?;
            let vol = args.volume.clamp(0.0, 1.0);
            player.set_volume(vol);
            let mut prefs = user_data::load_preferences();
            prefs.volume = vol;
            user_data::save_preferences(&prefs);
            Ok(ok_json(vol))
        }
        "toggleShuffle" => {
            let eng = engine()?;
            let player = current_player(eng)?;
            let next = !player.snapshot().shuffle;
            player.set_shuffle(next);
            let mut prefs = user_data::load_preferences();
            prefs.shuffle = next;
            user_data::save_preferences(&prefs);
            Ok(ok_json(next))
        }
        "cycleRepeat" => {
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
        }
        "addToQueue" => {
            let args: TrackArgs = parse_args(args_json)?;
            let eng = engine()?;
            let player = current_player(eng)?;
            player.add_to_queue(args.track);
            Ok(ok_json(true))
        }
        "playNext" => {
            let args: TrackArgs = parse_args(args_json)?;
            let eng = engine()?;
            let player = current_player(eng)?;
            player.play_next(args.track);
            Ok(ok_json(true))
        }
        "playUpcoming" => {
            let args: IndexArgs = parse_args(args_json)?;
            let eng = engine()?;
            let player = current_player(eng)?;
            player.play_upcoming(args.index.max(0) as usize);
            Ok(ok_json(true))
        }
        "getEqualizer" => {
            let eng = engine()?;
            let guard = eng.state.lock().unwrap_or_else(|e| e.into_inner());
            Ok(ok_json(EqStateDto::from_config(guard.eq)))
        }
        "setEqualizer" => {
            let args: SetEqualizerArgs = parse_args(args_json)?;
            let eng = engine()?;
            let mut gains = [0.0f32; 12];
            for (i, v) in args.gains.iter().take(12).enumerate() {
                gains[i] = v.clamp(-6.0, 6.0);
            }
            let cfg = EqConfig {
                enabled: args.enabled,
                gains,
                preamp: if args.preamp_auto {
                    None
                } else {
                    Some(args.preamp_db.clamp(-18.0, 6.0))
                },
                effect: EqEffect::from_index(args.effect_index),
            };
            save_eq_config(cfg);
            let mut guard = eng.state.lock().unwrap_or_else(|e| e.into_inner());
            guard.eq = cfg;
            if let Some(player) = guard.player.as_ref() {
                player.equalizer().configure(cfg);
            }
            Ok(ok_json(EqStateDto::from_config(cfg)))
        }
        "clearCache" => {
            let dir = user_data::data_dir().join("cache").join("audio");
            if dir.exists() {
                let _ = fs::remove_dir_all(&dir);
            }
            let _ = fs::create_dir_all(&dir);
            Ok(ok_json(true))
        }
        _ => Err(format!("unknown method: {method}")),
    }
}

/// Calls a method on the Rustify engine and returns a heap-allocated JSON string.
/// The caller must free the returned pointer with `rustify_ios_free_string`.
#[no_mangle]
pub extern "C" fn rustify_ios_call(method: *const c_char, args_json: *const c_char) -> *mut c_char {
    let result = catch_unwind(AssertUnwindSafe(|| {
        if method.is_null() {
            return Err("method pointer is null".to_string());
        }
        let method_str = unsafe { CStr::from_ptr(method) }
            .to_str()
            .map_err(|e| format!("invalid utf-8 method: {e}"))?;
        let args_str = if args_json.is_null() {
            "{}"
        } else {
            unsafe { CStr::from_ptr(args_json) }
                .to_str()
                .map_err(|e| format!("invalid utf-8 args: {e}"))?
        };
        dispatch(method_str, args_str)
    }));

    let payload = match result {
        Ok(Ok(json)) => json,
        Ok(Err(e)) => {
            log::error!("FFI error: {e}");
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
    into_c_string(payload)
}

/// Frees a string previously returned by `rustify_ios_call`.
#[no_mangle]
pub extern "C" fn rustify_ios_free_string(ptr: *mut c_char) {
    if !ptr.is_null() {
        unsafe {
            drop(CString::from_raw(ptr));
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::Value;

    fn call(method: &str, args: &str) -> Value {
        let m = CString::new(method).unwrap();
        let a = CString::new(args).unwrap();
        let raw = rustify_ios_call(m.as_ptr(), a.as_ptr());
        assert!(!raw.is_null());
        let text = unsafe { CStr::from_ptr(raw) }.to_str().unwrap().to_string();
        rustify_ios_free_string(raw);
        serde_json::from_str(&text).unwrap()
    }

    #[test]
    fn null_and_unknown_errors_are_safe() {
        let raw = rustify_ios_call(std::ptr::null(), std::ptr::null());
        assert!(!raw.is_null());
        let text = unsafe { CStr::from_ptr(raw) }.to_str().unwrap().to_string();
        rustify_ios_free_string(raw);
        let v: Value = serde_json::from_str(&text).unwrap();
        assert_eq!(v["ok"], false);
        rustify_ios_free_string(std::ptr::null_mut());

        let unknown = call("doesNotExist", "{}");
        assert_eq!(unknown["ok"], false);
        assert!(unknown["error"].as_str().unwrap().contains("unknown method"));
    }

    #[test]
    fn init_eq_and_player_state_round_trip() {
        let tmp = std::env::temp_dir().join(format!("rustify_ios_test_{}", std::process::id()));
        let _ = fs::remove_dir_all(&tmp);
        fs::create_dir_all(&tmp).unwrap();

        let init_args = serde_json::json!({
            "dataDir": tmp.to_string_lossy(),
            "locale": "es-CO"
        })
        .to_string();
        let init_res = call("init", &init_args);
        assert_eq!(init_res["ok"], true, "init failed: {init_res}");
        assert_eq!(init_res["data"]["loggedIn"], false);

        let eq_get = call("getEqualizer", "{}");
        assert_eq!(eq_get["ok"], true);
        assert_eq!(eq_get["data"]["frequencies"].as_array().unwrap().len(), 12);

        let eq_set = call(
            "setEqualizer",
            r#"{"enabled":true,"gains":[10,-9,3,0,2,1,0,-1,2,4,5,6],"preampAuto":false,"preampDb":-2.5,"effectIndex":3}"#,
        );
        assert_eq!(eq_set["ok"], true, "setEqualizer failed: {eq_set}");
        assert_eq!(eq_set["data"]["enabled"], true);
        assert_eq!(eq_set["data"]["gains"][0], 6.0);
        assert_eq!(eq_set["data"]["gains"][1], -6.0);
        assert_eq!(eq_set["data"]["preampAuto"], false);
        assert_eq!(eq_set["data"]["preampDb"], -2.5);
        assert_eq!(eq_set["data"]["effectIndex"], 3);
        assert_eq!(eq_set["data"]["effectLabel"], "Lo-Fi");

        let state = call("getPlayerState", "{}");
        assert_eq!(state["ok"], true, "getPlayerState failed: {state}");
        assert_eq!(state["data"]["playing"], false);
        assert_eq!(state["data"]["repeat"], "off");

        let clear = call("clearCache", "{}");
        assert_eq!(clear["ok"], true);

        let _ = fs::remove_dir_all(&tmp);
    }
}
