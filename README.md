<p align="center">
  <img src="assets/rufy_logo.png" width="104" alt="Rufy logo">
</p>

<h1 align="center">Rufy</h1>

<p align="center">
  <strong>An independent native Spotify client written in Rust — its own playback engine, offline downloads, 20 languages, and Liquid Glass UI.</strong>
</p>

<p align="center">
  <a href="https://github.com/velkchor/rufy/releases/latest"><img src="https://img.shields.io/github/v/release/velkchor/rufy?style=flat-square&label=release" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/platform-Windows%20%7C%20Linux%20%7C%20macOS-5A67D8?style=flat-square" alt="Platforms: Windows, Linux, macOS">
  <img src="https://img.shields.io/badge/arch-x86__64%20%7C%20ARM64-2EA043?style=flat-square" alt="Architectures: x86_64, ARM64">
  <img src="https://img.shields.io/badge/Rust-2021-000000?style=flat-square&logo=rust&logoColor=white" alt="Rust 2021">
  <a href="LICENSE"><img src="https://img.shields.io/github/license/velkchor/rufy?style=flat-square" alt="MIT license"></a>
</p>

<p align="center">
  <a href="#download"><strong>Download</strong></a>
  &nbsp;·&nbsp;
  <a href="#sha-256-verification">SHA-256 Verification</a>
  &nbsp;·&nbsp;
  <a href="LINUX.md">Linux notes</a>
  &nbsp;·&nbsp;
  <a href="MACOS.md">macOS notes</a>
</p>

<p align="center">
  <img src="docs/screenshots/home.png" alt="Rufy home screen" width="100%">
</p>

Rufy is not affiliated with Spotify AB. Playback, login, catalog, offline caching, and audio processing are implemented in this project; the app does not require the official Spotify client to be installed.

## Download

<!-- downloads:start -->
<table align="center">
  <tr>
    <td align="center" valign="top" width="32%">
      <br>
      <img src="docs/downloads/windows.svg" width="60" alt=""><br>
      <strong>Windows</strong><br>
      <sub>x64 · Setup</sub><br><br>
      <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-windows-x86_64-Setup.exe"><img src="docs/downloads/download.svg" width="154" alt="Download Rufy for Windows"></a>
      <br><br>
      <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-windows-arm64-Setup.exe"><b>ARM64</b> · Setup</a><br>
      <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-windows-x86_64.exe">x64 Portable</a> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-windows-arm64.exe">ARM64 Portable</a><br><br>
      <a href="#windows-installation">How to install</a>
    </td>
    <td align="center" valign="top" width="30%">
      <br>
      <img src="docs/downloads/macos.svg" width="60" alt=""><br>
      <strong>macOS</strong><br>
      <sub>Apple Silicon &amp; Intel · 12+</sub><br><br>
      <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-macos-universal.dmg"><img src="docs/downloads/download.svg" width="154" alt="Download Rufy for macOS (DMG)"></a>
      <br><br>
      <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-macos-universal.zip">Universal ZIP</a><br><br>
      <a href="MACOS.md#running-on-a-mac">First launch</a>
    </td>
    <td align="center" valign="top" width="38%">
      <br>
      <img src="docs/downloads/linux.svg" width="60" alt=""><br>
      <strong>Linux</strong><br>
      <sub>x86_64 &amp; ARM64 · glibc 2.39+</sub><br><br>
      <b>Ubuntu / Debian</b> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy_0.1.5_amd64.deb">x64 DEB</a> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy_0.1.5_arm64.deb">ARM64 DEB</a><br>
      <b>Fedora / RHEL</b> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-1.x86_64.rpm">x64 RPM</a> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-1.aarch64.rpm">ARM64 RPM</a><br>
      <b>Arch / Manjaro</b> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-1-x86_64.pkg.tar.zst">x64 PKG</a> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-1-aarch64.pkg.tar.zst">ARM64 PKG</a><br>
      <b>Universal</b> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-x86_64.AppImage">x64 AppImage</a> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-aarch64.AppImage">ARM64 AppImage</a>
    </td>
  </tr>
</table>

<p align="center">
  <a href="https://github.com/velkchor/rufy/releases/tag/v0.1.5">Rufy 0.1.5</a>
  &nbsp;·&nbsp; <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-linux-x86_64.tar.gz">Linux x64 tar.gz</a>
  &nbsp;·&nbsp; <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-linux-aarch64.tar.gz">Linux ARM64 tar.gz</a>
  &nbsp;·&nbsp; <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/SHA256SUMS.txt">SHA-256 checksums</a>
</p>

<details>
<summary><strong>Linux terminal commands</strong> · Download and install by distribution</summary>

Choose one block (for ARM64 devices, replace `amd64` with `arm64` and `x86_64` with `aarch64`).

**Ubuntu 24.04+ / Debian 13+ (x86_64)**

```sh
curl -fLO https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy_0.1.5_amd64.deb &&
sudo apt install ./rufy_0.1.5_amd64.deb
```

**Fedora (x86_64)**

```sh
curl -fLO https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-1.x86_64.rpm &&
sudo dnf install ./rufy-0.1.5-1.x86_64.rpm
```

**Arch Linux / Manjaro (x86_64)**

```sh
curl -fLO https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-1-x86_64.pkg.tar.zst &&
sudo pacman -U ./rufy-0.1.5-1-x86_64.pkg.tar.zst
```

**AppImage (x86_64)** · No root access required

```sh
curl -fLo Rufy.AppImage https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-x86_64.AppImage &&
chmod +x Rufy.AppImage &&
./Rufy.AppImage
```

For a per-user installation on any Linux distro (x86_64 or ARM64), extract the `.tar.gz` archive and run `./install.sh`. See the [Linux guide](LINUX.md) for runtime dependencies and build instructions.

</details>
<!-- downloads:end -->

## SHA-256 Verification

Every release publishes a signed checksum manifest `SHA256SUMS.txt` covering all Windows, macOS, and Linux binaries and installers. The in-app updater also checks SHA-256 automatically before replacing the app.

**Linux:**
```sh
curl -fLO https://github.com/velkchor/rufy/releases/latest/download/SHA256SUMS.txt
sha256sum -c --ignore-missing SHA256SUMS.txt
```

**macOS:**
```sh
curl -fLO https://github.com/velkchor/rufy/releases/latest/download/SHA256SUMS.txt
shasum -a 256 -c --ignore-missing SHA256SUMS.txt
```

**Windows (PowerShell):**
```powershell
Get-FileHash .\Rufy-0.1.5-windows-x86_64-Setup.exe -Algorithm SHA256
# Compare with the matching entry in SHA256SUMS.txt
```

## Features

- OAuth device-flow login with offline session fallback;
- 20 UI languages with automatic OS & Spotify account language detection (`Accept-Language` forwarded to Spotify);
- Full UI customization: color themes, custom HSV accent picker, Liquid Glass / Frosted / Solid surfaces, corner roundness, font scale, sidebar position, player bar style, and macOS / Windows 11 window controls;
- Home with filters, Search, Podcasts hub, Library, Playlists, Albums, Artists, User Profiles, and permanent Offline Downloads;
- Queue, shuffle, repeat, autoplay, playlist context badges, and widescreen Cinema Now Playing stage (Artwork & Canvas);
- Incremental playback of Ogg Vorbis, FLAC, and local files with disk cache;
- Basic/Pro equalizer (6/12 bands), presets, auto preamp, limiter, live spectrum, and DSP effects;
- Lyrics, Canvas (Windows), Discord Rich Presence, system media keys (SMTC / MPRIS2 / Now Playing), and Spotify Connect (beta);
- GitHub Releases auto-updater with SHA-256 checksum verification across all supported architectures.

## Discord Rich Presence

Open the Discord desktop app and enable **Settings → Discord Rich Presence → Share listening activity** in Rufy. The **GitHub** button opens the [Rufy repository](https://github.com/velkchor/rufy).

## Windows installation

Run the portable `.exe` directly or use **Setup** (`x86_64` or `arm64`) to install Rufy for your Windows account (`%LOCALAPPDATA%\Programs\Rufy`).

## Platforms

| OS | Architectures | Packages |
| --- | --- | --- |
| Windows | `x86_64`, `arm64` | Per-user `Setup.exe` & Portable `.exe` |
| macOS 12+ | Universal (`arm64` + `x86_64`) | `.dmg` installer & `.zip` |
| Linux (glibc 2.39+) | `x86_64`, `aarch64` (`arm64`) | `.deb`, `.rpm`, `.pkg.tar.zst`, `.AppImage`, `.tar.gz` (`install.sh`), standalone binary |

## Building from source

You need Rust (edition 2021) and the system audio/graphics libraries:

- Linux: `libasound2-dev`, `libssl-dev`, `libxkbcommon-dev`, `libwayland-dev`, `libx11-dev`, `libvulkan-dev`, `libzstd-dev`, `zlib1g-dev`, `pkg-config`;
- macOS: Xcode Command Line Tools;
- Windows: MSVC toolchain and Windows SDK.

```sh
cargo build --release --workspace
cargo test --offline --workspace
```

## Data and privacy

Tokens and settings are stored locally and never committed:

- Windows: `%LOCALAPPDATA%\rufy`
- Linux: `~/.local/share/rufy` (`$XDG_DATA_HOME/rufy`)
- macOS: `~/Library/Application Support/rufy`

## License and third-party resources

The project code is licensed under [MIT](LICENSE). The binary embeds clean-room PlayPlay resources from [SpotiRip-Lossless](https://github.com/mcbabel/SpotiRip-Lossless), licensed under CC BY-NC-SA 4.0; see `crates/rufy-core/src/playplay/data/NOTICE.md` for details.
