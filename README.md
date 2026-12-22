<p align="center">
  <img src="assets/rufy_logo.png" width="104" alt="Rufy logo">
</p>

<h1 align="center">Rufy</h1>

<p align="center">
  <strong>An independent native Spotify client written in Rust — its own playback engine, offline downloads, 20 languages, and Liquid Glass UI.</strong>
</p>

<p align="center">
  <a href="https://github.com/velkchor/rufy/releases/latest"><img src="https://img.shields.io/github/v/release/velkchor/rufy?style=flat-square&label=release" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/platform-Windows%20%7C%20Linux-5A67D8?style=flat-square" alt="Platforms: Windows, Linux">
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
</p>

<p align="center">
  <img src="docs/screenshots/home.png" alt="Rufy home screen" width="100%">
</p>

Rufy is not affiliated with Spotify AB. Playback, login, catalog, offline caching, and audio processing are implemented in this project; the app does not require the official Spotify client to be installed.

## Download

<!-- downloads:start -->
<table align="center">
  <tr>
    <td align="center" valign="top" width="44%">
      <br>
      <img src="docs/downloads/windows.svg" width="60" alt=""><br>
      <strong>Windows</strong><br>
      <sub>x64 · Setup</sub><br><br>
      <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-windows-x86_64-Setup.exe"><img src="docs/downloads/download.svg" width="154" alt="Download Rufy for Windows"></a>
      <br><br>
      <b>Setup Installer</b> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-windows-x86_64-Setup.exe">x64</a> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-windows-arm64-Setup.exe">ARM64</a><br>
      <b>Portable EXE</b> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-windows-x86_64.exe">x64</a> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-windows-arm64.exe">ARM64</a><br><br>
      <a href="#windows-installation">How to install</a>
    </td>
    <td align="center" valign="top" width="56%">
      <br>
      <img src="docs/downloads/linux.svg" width="60" alt=""><br>
      <strong>Linux</strong><br>
      <sub>x86_64 &amp; ARM64 (aarch64) · glibc 2.39+</sub><br><br>
      <b>Ubuntu / Debian / Mint / Pop!_OS</b> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy_0.1.5_amd64.deb">x64 DEB</a> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy_0.1.5_arm64.deb">ARM64 DEB</a><br>
      <b>Fedora / RHEL / openSUSE</b> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-1.x86_64.rpm">x64 RPM</a> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-1.aarch64.rpm">ARM64 RPM</a><br>
      <b>Arch / Manjaro / EndeavourOS</b> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-1-x86_64.pkg.tar.zst">x64 PKG</a> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-1-aarch64.pkg.tar.zst">ARM64 PKG</a><br>
      <b>Universal (All Distros)</b> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-x86_64.AppImage">x64 AppImage</a> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-aarch64.AppImage">ARM64 AppImage</a><br>
      <b>Portable + install.sh</b> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-linux-x86_64.tar.gz">x64 tar.gz</a> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-linux-aarch64.tar.gz">ARM64 tar.gz</a><br>
      <b>Standalone Binary</b> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-linux-x86_64">x64</a> · <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-linux-aarch64">ARM64</a>
    </td>
  </tr>
</table>

<p align="center">
  <a href="https://github.com/velkchor/rufy/releases/tag/v0.1.5">Rufy 0.1.5</a>
  &nbsp;·&nbsp; <a href="https://github.com/velkchor/rufy/releases/download/v0.1.5/SHA256SUMS.txt">SHA-256 checksums</a>
</p>

<details>
<summary><strong>Linux terminal commands</strong> · Download and install by distribution (x86_64 &amp; ARM64)</summary>

Choose your distribution and architecture. All packages add Rufy to your application menu; AppImage runs directly from any folder.

**Ubuntu 24.04+ / Debian 13+ / Linux Mint / Pop!_OS**

```sh
# x86_64 (64-bit PC)
curl -fLO https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy_0.1.5_amd64.deb &&
sudo apt install ./rufy_0.1.5_amd64.deb

# ARM64 (Raspberry Pi 4/5, ARM laptops)
curl -fLO https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy_0.1.5_arm64.deb &&
sudo apt install ./rufy_0.1.5_arm64.deb
```

**Fedora / RHEL / Rocky / openSUSE**

```sh
# x86_64
curl -fLO https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-1.x86_64.rpm &&
sudo dnf install ./rufy-0.1.5-1.x86_64.rpm

# ARM64
curl -fLO https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-1.aarch64.rpm &&
sudo dnf install ./rufy-0.1.5-1.aarch64.rpm
```

**Arch Linux / Manjaro / EndeavourOS / CachyOS**

```sh
# x86_64
curl -fLO https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-1-x86_64.pkg.tar.zst &&
sudo pacman -U ./rufy-0.1.5-1-x86_64.pkg.tar.zst

# ARM64
curl -fLO https://github.com/velkchor/rufy/releases/download/v0.1.5/rufy-0.1.5-1-aarch64.pkg.tar.zst &&
sudo pacman -U ./rufy-0.1.5-1-aarch64.pkg.tar.zst
```

**AppImage (Any distro — no root required)**

```sh
# x86_64
curl -fLo Rufy.AppImage https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-x86_64.AppImage &&
chmod +x Rufy.AppImage && ./Rufy.AppImage

# ARM64
curl -fLo Rufy.AppImage https://github.com/velkchor/rufy/releases/download/v0.1.5/Rufy-0.1.5-aarch64.AppImage &&
chmod +x Rufy.AppImage && ./Rufy.AppImage
```

**Portable archive (`install.sh` per-user setup)**

```sh
# Extract rufy-0.1.5-linux-x86_64.tar.gz (or aarch64) and run:
./install.sh
```

See the [Linux guide](LINUX.md) for runtime dependencies and build instructions.

</details>
<!-- downloads:end -->

## SHA-256 Verification

Every release publishes a verified `SHA256SUMS.txt` manifest covering all Windows and Linux packages across every supported architecture. Rufy's built-in updater also checks SHA-256 automatically before applying any update.

**Linux:**
```sh
curl -fLO https://github.com/velkchor/rufy/releases/latest/download/SHA256SUMS.txt
sha256sum -c --ignore-missing SHA256SUMS.txt
```

**Windows (PowerShell):**
```powershell
Get-FileHash .\Rufy-0.1.5-windows-x86_64-Setup.exe -Algorithm SHA256
# Compare with the matching entry in SHA256SUMS.txt
```

## Features

- OAuth device-flow login with offline session fallback;
- 20 UI languages with automatic OS & Spotify account language detection (`Accept-Language` forwarded to Spotify);
- Full UI customization: color themes, custom HSV accent picker, Liquid Glass / Frosted / Solid surfaces, corner roundness, font scale, sidebar position, player bar style, and window control styles;
- Home with filters, Search, Podcasts hub, Library, Playlists, Albums, Artists, User Profiles, and permanent Offline Downloads;
- Queue, shuffle, repeat, autoplay, playlist context badges, and widescreen Cinema Now Playing stage (Artwork & Canvas);
- Incremental playback of Ogg Vorbis, FLAC, and local files with disk cache;
- Basic/Pro equalizer (6/12 bands), presets, auto preamp, limiter, live spectrum, and DSP effects;
- Lyrics, Canvas (Windows), Discord Rich Presence, system media keys (SMTC / MPRIS2), and Spotify Connect (beta);
- **Automatic in-app updates**: checks `https://github.com/velkchor/rufy/releases/latest`, downloads the exact build for your OS & CPU architecture, verifies SHA-256 against `SHA256SUMS.txt`, and updates automatically.

## Discord Rich Presence

Open the Discord desktop app and enable **Settings → Discord Rich Presence → Share listening activity** in Rufy. The **GitHub** button opens the [Rufy repository](https://github.com/velkchor/rufy).

## Windows installation

Run the portable `.exe` directly or use **Setup** (`x64` or `ARM64`) to install Rufy for your Windows account (`%LOCALAPPDATA%\Programs\Rufy`).

## Platforms

| OS | Architectures | Packages |
| --- | --- | --- |
| Windows | `x86_64` (x64), `arm64` | Per-user `Setup.exe` & Portable `.exe` |
| Linux (glibc 2.39+) | `x86_64` (`amd64`), `aarch64` (`arm64`) | `.deb` (Ubuntu/Debian/Mint/Pop!_OS), `.rpm` (Fedora/RHEL/openSUSE), `.pkg.tar.zst` (Arch/Manjaro), `.AppImage` (universal), `.tar.gz` (`install.sh`), standalone binary |

## Building from source

You need Rust (edition 2021) and the system audio/graphics libraries:

- Linux: `libasound2-dev`, `libssl-dev`, `libxkbcommon-dev`, `libwayland-dev`, `libx11-dev`, `libvulkan-dev`, `libzstd-dev`, `zlib1g-dev`, `pkg-config`;
- Windows: MSVC toolchain and Windows SDK.

```sh
cargo build --release --workspace
cargo test --offline --workspace
```

## Data and privacy

Tokens and settings are stored locally and never committed:

- Windows: `%LOCALAPPDATA%\rufy`
- Linux: `~/.local/share/rufy` (`$XDG_DATA_HOME/rufy`)

## License and third-party resources

The project code is licensed under [MIT](LICENSE). The binary embeds clean-room PlayPlay resources from [SpotiRip-Lossless](https://github.com/mcbabel/SpotiRip-Lossless), licensed under CC BY-NC-SA 4.0; see `crates/rufy-core/src/playplay/data/NOTICE.md` for details.
