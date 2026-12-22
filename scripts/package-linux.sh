#!/bin/bash
# Builds Linux release assets (deb, rpm, Arch package, AppImage, tar.gz and a
# raw binary for the in-app updater) for x86_64 or aarch64, with SHA-256
# generation and verification. Works on Ubuntu/Debian runners.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VERSION="${VERSION:-$(grep '^version = "' "$ROOT/Cargo.toml" | head -1 | cut -d'"' -f2)}"
GLIBC_MIN="${GLIBC_MIN:-2.39}"
ARCH="${ARCH:-$(uname -m)}"
case "$ARCH" in
    x86_64|amd64)
        ARCH="x86_64"
        DEB_ARCH="amd64"
        RPM_ARCH="x86_64"
        PACMAN_ARCH="x86_64"
        APPIMAGE_ARCH="x86_64"
        ;;
    aarch64|arm64)
        ARCH="aarch64"
        DEB_ARCH="arm64"
        RPM_ARCH="aarch64"
        PACMAN_ARCH="aarch64"
        APPIMAGE_ARCH="aarch64"
        ;;
    *)
        echo "Unsupported Linux architecture: $ARCH" >&2
        exit 1
        ;;
esac

TARGET="${CARGO_TARGET_DIR:-$ROOT/target}"
BIN="${1:-$TARGET/release/Rufy}"
CLI="${2:-$TARGET/release/rufy-cli}"
OUT="${OUT:-$ROOT/dist/linux}"

test -f "$BIN" || { echo "missing binary: $BIN"; exit 1; }
test -f "$CLI" || { echo "missing CLI: $CLI"; exit 1; }
mkdir -p "$OUT"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
COMMON="$WORK/common"
mkdir -p "$COMMON/usr/bin" "$COMMON/usr/share/applications" \
         "$COMMON/usr/share/icons/hicolor/512x512/apps" \
         "$COMMON/usr/share/doc/rufy"

install -m 755 "$BIN" "$COMMON/usr/bin/Rufy"
install -m 755 "$CLI" "$COMMON/usr/bin/rufy-cli"
strip --strip-unneeded "$COMMON/usr/bin/Rufy" "$COMMON/usr/bin/rufy-cli" 2>/dev/null || true
install -m 755 "$COMMON/usr/bin/Rufy" "$OUT/Rufy-${VERSION}-linux-${ARCH}"
install -m 644 "$ROOT/assets/rufy_logo.png" "$COMMON/usr/share/icons/hicolor/512x512/apps/rufy.png"
install -m 644 "$ROOT/README.md" "$COMMON/usr/share/doc/rufy/README.md"
install -m 644 "$ROOT/LINUX.md" "$COMMON/usr/share/doc/rufy/LINUX.md"
install -m 644 "$ROOT/LICENSE" "$COMMON/usr/share/doc/rufy/LICENSE"
if [ -f "$ROOT/crates/rufy-core/src/playplay/data/NOTICE.md" ]; then
    install -m 644 "$ROOT/crates/rufy-core/src/playplay/data/NOTICE.md" "$COMMON/usr/share/doc/rufy/PLAYPLAY_NOTICE.md"
fi

cat > "$COMMON/usr/share/applications/rufy.desktop" <<'EOF'
[Desktop Entry]
Type=Application
Name=Rufy
GenericName=Music Player
Comment=Independent Spotify client
Exec=Rufy
Icon=rufy
Terminal=false
Categories=AudioVideo;Audio;Player;
Keywords=music;spotify;player;streaming;
StartupNotify=true
EOF

cat > "$COMMON/usr/share/doc/rufy/copyright" <<EOF
Rufy ${VERSION}
Copyright (c) 2026 Rufy contributors

MIT License (full text in /usr/share/doc/rufy/LICENSE)

Third-party notices:
The compiled binary embeds PlayPlay clean-room resources derived from
SpotiRip-Lossless (https://github.com/mcbabel/SpotiRip-Lossless), licensed
CC BY-NC-SA 4.0 (https://creativecommons.org/licenses/by-nc-sa/4.0/).
See PLAYPLAY_NOTICE.md.
EOF

# Debian / Ubuntu
cp -a "$COMMON" "$WORK/deb"
mkdir -p "$WORK/deb/DEBIAN"
SIZE=$(du -sk "$COMMON" | cut -f1)
cat > "$WORK/deb/DEBIAN/control" <<EOF
Package: rufy
Version: ${VERSION}
Section: sound
Priority: optional
Architecture: ${DEB_ARCH}
Maintainer: Rufy <rufy@localhost>
Installed-Size: ${SIZE}
Depends: libc6 (>= ${GLIBC_MIN}), libasound2t64, libssl3t64, libgcc-s1, libzstd1, zlib1g, libxkbcommon0, libx11-6, libwayland-client0, libvulkan1
Recommends: xdg-utils, zenity | kdialog, mesa-vulkan-drivers
Description: Independent Spotify client with Liquid Glass UI
 Rufy is a native Spotify client built in Rust with its own playback engine.
 It supports browsing, search, library, playlists, offline downloads, queue/autoplay,
 lyrics, 20 languages, equalizer with effects, local files and Discord Rich Presence.
EOF
dpkg-deb --build --root-owner-group "$WORK/deb" "$OUT/rufy_${VERSION}_${DEB_ARCH}.deb" >/dev/null

# RPM
mkdir -p "$WORK/rpm-src/rufy-${VERSION}" "$WORK/rpmbuild/SPECS" "$WORK/rpmbuild/SOURCES"
cp -a "$COMMON/." "$WORK/rpm-src/rufy-${VERSION}/"
tar -C "$WORK/rpm-src" -czf "$WORK/rpmbuild/SOURCES/rufy-${VERSION}.tar.gz" "rufy-${VERSION}"
cat > "$WORK/rpmbuild/SPECS/rufy.spec" <<EOF
%global debug_package %{nil}
Name: rufy
Version: ${VERSION}
Release: 1
Summary: Independent Spotify client with Liquid Glass UI
License: MIT AND CC-BY-NC-SA-4.0
BuildArch: ${RPM_ARCH}
Source0: %{name}-%{version}.tar.gz
Requires: glibc >= ${GLIBC_MIN}, alsa-lib, openssl-libs, libgcc, zstd, zlib, libxkbcommon, libX11, wayland-client, vulkan-loader
%description
Rufy is a native Spotify client built in Rust with its own playback engine.
It supports browsing, search, library, playlists, offline downloads, queue/autoplay,
lyrics, 20 languages, equalizer with effects, local files and Discord Rich Presence.
%prep
%setup -q
%build
%install
mkdir -p %{buildroot}/usr/bin %{buildroot}/usr/share/applications %{buildroot}/usr/share/icons/hicolor/512x512/apps %{buildroot}/usr/share/doc/rufy
install -m 0755 usr/bin/Rufy %{buildroot}/usr/bin/Rufy
install -m 0755 usr/bin/rufy-cli %{buildroot}/usr/bin/rufy-cli
install -m 0644 usr/share/applications/rufy.desktop %{buildroot}/usr/share/applications/rufy.desktop
install -m 0644 usr/share/icons/hicolor/512x512/apps/rufy.png %{buildroot}/usr/share/icons/hicolor/512x512/apps/rufy.png
cp -a usr/share/doc/rufy/. %{buildroot}/usr/share/doc/rufy/
%files
/usr/bin/Rufy
/usr/bin/rufy-cli
/usr/share/applications/rufy.desktop
/usr/share/icons/hicolor/512x512/apps/rufy.png
/usr/share/doc/rufy
%changelog
* Tue Dec 22 2026 Rufy <rufy@localhost> - ${VERSION}-1
- Rufy ${VERSION} (${RPM_ARCH})
EOF
rpmbuild --define "_topdir $WORK/rpmbuild" -bb "$WORK/rpmbuild/SPECS/rufy.spec" > "$WORK/rpmbuild.log" 2>&1 || { tail -60 "$WORK/rpmbuild.log"; exit 1; }
cp "$(find "$WORK/rpmbuild/RPMS" -name '*.rpm' | head -1)" "$OUT/rufy-${VERSION}-1.${RPM_ARCH}.rpm"

# Portable tar.gz with per-user install.sh setup script
mkdir -p "$WORK/tar/rufy-${VERSION}-linux-${ARCH}"
cp "$COMMON/usr/bin/Rufy" "$COMMON/usr/bin/rufy-cli" "$ROOT/assets/rufy_logo.png" \
   "$ROOT/README.md" "$ROOT/LINUX.md" "$ROOT/LICENSE" "$COMMON/usr/share/doc/rufy/copyright" \
   "$WORK/tar/rufy-${VERSION}-linux-${ARCH}/"
if [ -f "$COMMON/usr/share/doc/rufy/PLAYPLAY_NOTICE.md" ]; then
    cp "$COMMON/usr/share/doc/rufy/PLAYPLAY_NOTICE.md" "$WORK/tar/rufy-${VERSION}-linux-${ARCH}/"
fi
cat > "$WORK/tar/rufy-${VERSION}-linux-${ARCH}/install.sh" <<'EOF'
#!/bin/sh
set -eu
DIR="$(cd "$(dirname "$0")" && pwd)"
PREFIX="${PREFIX:-$HOME/.local}"
BIN="$PREFIX/bin"
DATA="${XDG_DATA_HOME:-$PREFIX/share}"
mkdir -p "$BIN" "$DATA/applications" "$DATA/icons/hicolor/512x512/apps"
install -m 755 "$DIR/Rufy" "$BIN/Rufy"
install -m 755 "$DIR/rufy-cli" "$BIN/rufy-cli"
install -m 644 "$DIR/rufy_logo.png" "$DATA/icons/hicolor/512x512/apps/rufy.png"
cat > "$DATA/applications/rufy.desktop" <<DESKTOP
[Desktop Entry]
Type=Application
Name=Rufy
Comment=Independent Spotify client
Exec="$BIN/Rufy"
Icon=rufy
Terminal=false
Categories=AudioVideo;Audio;Player;
StartupNotify=true
DESKTOP
chmod 644 "$DATA/applications/rufy.desktop"
echo "Installed: $BIN/Rufy"
EOF
chmod 755 "$WORK/tar/rufy-${VERSION}-linux-${ARCH}/Rufy" "$WORK/tar/rufy-${VERSION}-linux-${ARCH}/rufy-cli" "$WORK/tar/rufy-${VERSION}-linux-${ARCH}/install.sh"
tar -C "$WORK/tar" -czf "$OUT/rufy-${VERSION}-linux-${ARCH}.tar.gz" "rufy-${VERSION}-linux-${ARCH}"

# AppImage
APPDIR="$WORK/AppDir"
mkdir -p "$APPDIR/usr/bin" "$APPDIR/usr/share/applications" "$APPDIR/usr/share/icons/hicolor/512x512/apps" "$APPDIR/usr/share/doc/rufy"
cp -a "$COMMON/." "$APPDIR/"
cp "$COMMON/usr/share/applications/rufy.desktop" "$APPDIR/rufy.desktop"
cp "$ROOT/assets/rufy_logo.png" "$APPDIR/rufy.png"
cp "$ROOT/assets/rufy_logo.png" "$APPDIR/.DirIcon"
printf '#!/bin/sh\nset -e\nHERE="$(dirname "$(readlink -f "$0")")"\nexec "$HERE/usr/bin/Rufy" "$@"\n' > "$APPDIR/AppRun"
chmod 755 "$APPDIR/AppRun"
TOOLS="${TOOLS:-$ROOT/dist/.cache-tools}"
mkdir -p "$TOOLS"
APPIMAGETOOL="${APPIMAGETOOL:-$TOOLS/appimagetool-${APPIMAGE_ARCH}.AppImage}"
if [ ! -x "$APPIMAGETOOL" ]; then
    curl -L --fail --retry 3 -m 180 -o "$APPIMAGETOOL" \
        "https://github.com/AppImage/appimagetool/releases/download/continuous/appimagetool-${APPIMAGE_ARCH}.AppImage"
    chmod +x "$APPIMAGETOOL"
fi
ARCH="${APPIMAGE_ARCH}" APPIMAGE_EXTRACT_AND_RUN=1 "$APPIMAGETOOL" --no-appstream "$APPDIR" "$OUT/Rufy-${VERSION}-${APPIMAGE_ARCH}.AppImage" > "$WORK/appimagetool.log" 2>&1 || { cat "$WORK/appimagetool.log"; exit 1; }

# Arch Linux
AROOT="$WORK/arch"
mkdir -p "$AROOT/usr/bin" "$AROOT/usr/share/applications" "$AROOT/usr/share/icons/hicolor/512x512/apps" "$AROOT/usr/share/doc/rufy"
cp "$COMMON/usr/bin/Rufy" "$COMMON/usr/bin/rufy-cli" "$AROOT/usr/bin/"
cp "$COMMON/usr/share/applications/rufy.desktop" "$AROOT/usr/share/applications/"
cp "$COMMON/usr/share/icons/hicolor/512x512/apps/rufy.png" "$AROOT/usr/share/icons/hicolor/512x512/apps/"
cp -a "$COMMON/usr/share/doc/rufy/." "$AROOT/usr/share/doc/rufy/"
BUILDDATE=$(date +%s)
SIZE=$(du -sb "$AROOT" | cut -f1)
cat > "$AROOT/.PKGINFO" <<EOF
# Generated by package script
pkgname = rufy
pkgbase = rufy
pkgver = ${VERSION}-1
pkgdesc = Independent Spotify client with Liquid Glass UI
builddate = ${BUILDDATE}
packager = Rufy <rufy@localhost>
size = ${SIZE}
arch = ${PACMAN_ARCH}
license = MIT
license = CC-BY-NC-SA-4.0
depend = glibc>=${GLIBC_MIN}
depend = alsa-lib
depend = openssl
depend = gcc-libs
depend = zstd
depend = zlib
depend = libxkbcommon
depend = libx11
depend = wayland
depend = vulkan-icd-loader
optdepend = xdg-utils: open links in browser
optdepend = zenity: folder picker
optdepend = kdialog: folder picker
optdepend = mesa: software Vulkan fallback
EOF
cat > "$AROOT/.BUILDINFO" <<EOF
format = 2
pkgname = rufy
pkgbase = rufy
pkgver = ${VERSION}-1
pkgarch = ${PACMAN_ARCH}
packager = Rufy <rufy@localhost>
builddate = ${BUILDDATE}
builddir = /build
EOF
(cd "$AROOT" && LC_ALL=C.UTF-8 bsdtar --format=mtree --options='!all,use-set,type,uid,gid,mode,time,size,md5,sha256,link' --uid 0 --gid 0 -czf "$WORK/mtree" .)
mv "$WORK/mtree" "$AROOT/.MTREE"
tar --zstd --numeric-owner --owner=0 --group=0 -cf "$OUT/rufy-${VERSION}-1-${PACMAN_ARCH}.pkg.tar.zst" -C "$AROOT" .PKGINFO .BUILDINFO .MTREE usr

(
  cd "$OUT"
  sha256sum "rufy_${VERSION}_${DEB_ARCH}.deb" \
            "rufy-${VERSION}-1.${RPM_ARCH}.rpm" \
            "rufy-${VERSION}-1-${PACMAN_ARCH}.pkg.tar.zst" \
            "rufy-${VERSION}-linux-${ARCH}.tar.gz" \
            "Rufy-${VERSION}-${APPIMAGE_ARCH}.AppImage" \
            "Rufy-${VERSION}-linux-${ARCH}" > "SHA256SUMS-linux-${ARCH}.txt"
  sha256sum -c "SHA256SUMS-linux-${ARCH}.txt"
)
ls -lh "$OUT" | tail -14
