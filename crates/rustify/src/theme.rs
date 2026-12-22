//! Live appearance & customization engine for Rustify.
use crate::model::Extras;
use rust_glass::prelude::*;
use std::cell::Cell;

#[derive(Clone, Copy, Debug)]
pub struct BgPreset {
    pub name: &'static str,
    pub top: u32,
    pub bottom: u32,
    pub scrim: u32,
    pub light: bool,
}

pub const BG_PRESETS: &[BgPreset] = &[
    BgPreset { name: "Obsidian Violet", top: 0x211c38, bottom: 0x090911, scrim: 0x080714, light: false },
    BgPreset { name: "AMOLED Black", top: 0x0b0b0f, bottom: 0x000000, scrim: 0x000000, light: false },
    BgPreset { name: "Midnight Ocean", top: 0x10233d, bottom: 0x050b14, scrim: 0x050b14, light: false },
    BgPreset { name: "Crimson Velvet", top: 0x321120, bottom: 0x0c0408, scrim: 0x0d0409, light: false },
    BgPreset { name: "Emerald Forest", top: 0x0e281f, bottom: 0x040d0a, scrim: 0x040d0a, light: false },
    BgPreset { name: "Warm Ember", top: 0x2b1d15, bottom: 0x0d0806, scrim: 0x0c0806, light: false },
    BgPreset { name: "Arctic Slate", top: 0x1d2530, bottom: 0x0b0e14, scrim: 0x0a0d12, light: false },
    BgPreset { name: "Light Glass", top: 0xeef1fb, bottom: 0xdbe2f4, scrim: 0xe8ecf7, light: true },
];

#[derive(Clone, Copy, Debug)]
pub struct AccentPreset {
    pub name: &'static str,
    pub hex: u32,
}

pub const ACCENT_PRESETS: &[AccentPreset] = &[
    AccentPreset { name: "Lavender", hex: 0xc0adff },
    AccentPreset { name: "Coral Rose", hex: 0xff6b9d },
    AccentPreset { name: "Emerald", hex: 0x3ddc97 },
    AccentPreset { name: "Sky Blue", hex: 0x58b8ff },
    AccentPreset { name: "Sunset Amber", hex: 0xffb35c },
    AccentPreset { name: "Crimson", hex: 0xff5964 },
    AccentPreset { name: "Mint", hex: 0x64f4d4 },
    AccentPreset { name: "Pearl", hex: 0xf4f2ff },
];

#[derive(Clone, Copy, Debug)]
pub struct LiveStyle {
    pub accent: Color,
    pub bg_top: Color,
    pub bg_bottom: Color,
    pub scrim: Color,
    pub light: bool,
    pub surface_style: u8,   // 0 Glass, 1 Frosted, 2 Flat, 3 High Contrast
    pub corner_scale: f32,   // 0.45 Sharp, 1.0 Balanced, 1.35 Round
    pub glow_intensity: f32, // 0.0..=1.0
    pub wallpaper_dim: f32,  // 0.20..=0.92
    pub window_style: u8,    // 0 macOS Right, 1 macOS Left, 2 Windows Right
    pub show_titlebar_name: bool,
    pub sidebar_right: bool,
    pub player_style: u8,    // 0 Floating, 1 Docked, 2 Compact
}

impl Default for LiveStyle {
    fn default() -> Self {
        Self {
            accent: Color::hex(0xc0adff),
            bg_top: Color::hex(0x211c38),
            bg_bottom: Color::hex(0x090911),
            scrim: Color::hex(0x080714),
            light: false,
            surface_style: 0,
            corner_scale: 1.0,
            glow_intensity: 0.46,
            wallpaper_dim: 0.62,
            window_style: 0,
            show_titlebar_name: true,
            sidebar_right: false,
            player_style: 0,
        }
    }
}

thread_local! {
    static LIVE: Cell<LiveStyle> = Cell::new(LiveStyle::default());
}

pub fn live() -> LiveStyle {
    LIVE.with(Cell::get)
}

pub fn accent() -> Color {
    live().accent
}

pub fn text_primary() -> Color {
    if live().light {
        Color::hex(0x161229)
    } else {
        Color::hex(0xfaf9ff)
    }
}

pub fn text_muted() -> Color {
    if live().light {
        Color::hex(0x4b4668)
    } else {
        Color::hex(0xb9b7cb)
    }
}

pub fn text_faint() -> Color {
    if live().light {
        Color::hex(0x6b6588)
    } else {
        Color::hex(0x9896af)
    }
}

pub fn corner(base: f32) -> f32 {
    (base * live().corner_scale).clamp(4.0, 42.0)
}

pub fn color_from_u32(hex: u32) -> Color {
    Color::hex(hex & 0x00ff_ffff)
}

pub fn color_to_u32(c: Color) -> u32 {
    c.to_hex() & 0x00ff_ffff
}

fn is_light_rgb(hex: u32) -> bool {
    let r = ((hex >> 16) & 0xff) as f32;
    let g = ((hex >> 8) & 0xff) as f32;
    let b = (hex & 0xff) as f32;
    (0.299 * r + 0.587 * g + 0.114 * b) > 165.0
}

pub fn compute(extra: &Extras) -> LiveStyle {
    let accent_hex = if extra.accent_preset as usize >= ACCENT_PRESETS.len() {
        extra.custom_accent
    } else {
        ACCENT_PRESETS[extra.accent_preset as usize].hex
    };
    let (top, bottom, scrim, light) = if extra.theme_preset as usize >= BG_PRESETS.len() {
        let l = is_light_rgb(extra.custom_bg_top) && is_light_rgb(extra.custom_bg_bottom);
        (extra.custom_bg_top, extra.custom_bg_bottom, extra.custom_bg_bottom, l)
    } else {
        let p = BG_PRESETS[extra.theme_preset as usize];
        (p.top, p.bottom, p.scrim, p.light)
    };
    let corner_scale = match extra.corner_style {
        0 => 0.45,
        2 => 1.35,
        _ => 1.0,
    };
    LiveStyle {
        accent: color_from_u32(accent_hex),
        bg_top: color_from_u32(top),
        bg_bottom: color_from_u32(bottom),
        scrim: color_from_u32(scrim),
        light,
        surface_style: extra.surface_style.min(3),
        corner_scale,
        glow_intensity: extra.glow_intensity.clamp(0.0, 1.0),
        wallpaper_dim: extra.wallpaper_dim.clamp(0.20, 0.92),
        window_style: extra.window_style.min(2),
        show_titlebar_name: extra.show_titlebar_name,
        sidebar_right: extra.sidebar_side == 1,
        player_style: extra.player_style.min(2),
    }
}

pub fn sync(extra: &Extras, market: &str, ctx: &mut Context) {
    crate::i18n::resolve_and_apply(&extra.lang, market);
    let style = compute(extra);
    LIVE.with(|cell| cell.set(style));
    crate::chrome::set_window_style(style.window_style);

    ctx.theme.dark = !style.light;
    ctx.theme.accent = style.accent;
    ctx.theme.reduce_motion = extra.reduce;
    ctx.theme.body_size = match extra.font_scale {
        0 => 13.5,
        2 => 16.5,
        _ => 15.0,
    };
    let blur = extra.blur_strength.clamp(0.0, 1.5);
    let opacity = extra.glass_opacity.clamp(0.04, 0.70);
    match style.surface_style {
        // Liquid Glass
        0 => {
            ctx.theme.glass_tint = opacity;
            ctx.theme.thick.blur = 32.0 * blur;
            ctx.theme.regular.blur = 24.0 * blur;
            ctx.theme.reduce_transparency = false;
            ctx.theme.increase_contrast = false;
        }
        // Frosted
        1 => {
            ctx.theme.glass_tint = (opacity + 0.18).min(0.82);
            ctx.theme.thick.blur = 42.0 * blur.max(0.4);
            ctx.theme.regular.blur = 32.0 * blur.max(0.4);
            ctx.theme.reduce_transparency = false;
            ctx.theme.increase_contrast = false;
        }
        // Minimal Flat
        2 => {
            ctx.theme.glass_tint = (opacity + 0.35).min(0.92);
            ctx.theme.thick.blur = 0.0;
            ctx.theme.regular.blur = 0.0;
            ctx.theme.reduce_transparency = true;
            ctx.theme.increase_contrast = false;
        }
        // High Contrast
        _ => {
            ctx.theme.glass_tint = (opacity + 0.45).min(0.96);
            ctx.theme.thick.blur = 10.0 * blur;
            ctx.theme.regular.blur = 8.0 * blur;
            ctx.theme.reduce_transparency = true;
            ctx.theme.increase_contrast = true;
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn defaults_and_presets_compute_cleanly() {
        let mut e = Extras::default();
        let d = compute(&e);
        assert!(!d.light);
        assert_eq!(d.window_style, 0);
        assert_eq!(d.corner_scale, 1.0);

        e.theme_preset = (BG_PRESETS.len() - 1) as u8; // Light Glass
        assert!(compute(&e).light);

        e.accent_preset = ACCENT_PRESETS.len() as u8; // Custom
        e.custom_accent = 0xff3366;
        assert_eq!(color_to_u32(compute(&e).accent), 0xff3366);
    }
}
