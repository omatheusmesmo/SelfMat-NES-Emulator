#!/bin/sh
# Installs SelfMat NES on Linux or macOS, for the current user and without root.
#
#   curl -fsSL https://omatheusmesmo.github.io/selfmat-nes/install.sh | sh
#
# Run it again to update. To take the emulator out, and optionally its settings too:
#
#   curl -fsSL https://omatheusmesmo.github.io/selfmat-nes/install.sh | sh -s -- --uninstall
#   curl -fsSL https://omatheusmesmo.github.io/selfmat-nes/install.sh | sh -s -- --uninstall --settings
#
# Games, their saves and their states are never touched.
set -eu

SITE=${SELFMAT_NES_SITE:-https://omatheusmesmo.github.io/selfmat-nes}
RELEASES=${SELFMAT_NES_RELEASES:-https://github.com/omatheusmesmo/selfmat-nes/releases}
NAME="SelfMat NES"

DATA=${XDG_DATA_HOME:-$HOME/.local/share}
SETTINGS=${XDG_CONFIG_HOME:-$HOME/.config}/selfmat-nes
COMMAND=$HOME/.local/bin/selfmat-nes
MENU_ENTRY=$DATA/applications/selfmat-nes.desktop
ICON=$DATA/icons/hicolor/192x192/apps/selfmat-nes.png

fail() {
    echo "$*" >&2
    exit 1
}

find_system() {
    case "$(uname -s) $(uname -m)" in
        "Linux x86_64") system=linux-x64 home=$DATA/selfmat-nes ;;
        "Darwin arm64") system=macos-arm64 home="$HOME/Applications/$NAME.app" ;;
        *) fail "There is no package for $(uname -s) on $(uname -m). With Java 25 and SDL3 you can use the .jar: $RELEASES/latest" ;;
    esac
}

# Stops when nothing arrives for 20 seconds, instead of waiting for ever.
get() {
    curl -fsSL --connect-timeout 20 --speed-limit 1 --speed-time 20 "$@"
}

download() {
    get --retry 3 -o "$2" "$1" || fail "Could not download $1"
}

check() {
    (
        cd "$1"
        grep -F " $2" SHA256SUMS > wanted || fail "There is no checksum for $2"
        if command -v sha256sum > /dev/null; then sha256sum -c wanted; else shasum -a 256 -c wanted; fi > /dev/null 2>&1
    ) || fail "The download of $2 is damaged. Nothing was installed"
}

update_menus() {
    [ "$system" = linux-x64 ] || return 0
    if command -v update-desktop-database > /dev/null; then
        update-desktop-database -q "$DATA/applications" 2> /dev/null || true
    fi
    if command -v gtk-update-icon-cache > /dev/null; then
        gtk-update-icon-cache -qtf "$DATA/icons/hicolor" 2> /dev/null || true
    fi
}

add_to_linux_menu() {
    mkdir -p "$(dirname "$MENU_ENTRY")" "$(dirname "$ICON")"
    cp "$work/icon.png" "$ICON"
    cat > "$MENU_ENTRY" << DESKTOP
[Desktop Entry]
Type=Application
Name=$NAME
GenericName=NES emulator
Comment=Play NES and Famicom Disk System games
Exec="$home/selfmat-nes" %f
Icon=selfmat-nes
Categories=Game;Emulator;
Keywords=nintendo;famicom;retro;
MimeType=application/x-nes-rom;application/x-fds-disk;
StartupWMClass=selfmat-nes
DESKTOP
}

make_macos_application() {
    mkdir -p "$new/Contents/MacOS" "$new/Contents/Resources"
    mv "$package"/* "$new/Contents/Resources"
    find "$new/Contents/Resources" \( -name selfmat-nes -o -name 'libSDL3*' \) -exec mv {} "$new/Contents/MacOS" \;
    cp "$work/icon.icns" "$new/Contents/Resources/selfmat-nes.icns"
    cat > "$new/Contents/Info.plist" << PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>CFBundleName</key><string>$NAME</string>
    <key>CFBundleIdentifier</key><string>dev.omatheusmesmo.selfmat-nes</string>
    <key>CFBundleExecutable</key><string>selfmat-nes</string>
    <key>CFBundleIconFile</key><string>selfmat-nes</string>
    <key>CFBundlePackageType</key><string>APPL</string>
    <key>CFBundleShortVersionString</key><string>$version</string>
    <key>CFBundleVersion</key><string>$version</string>
    <key>LSApplicationCategoryType</key><string>public.app-category.games</string>
    <key>NSHighResolutionCapable</key><true/>
    <key>CFBundleDocumentTypes</key>
    <array>
        <dict>
            <key>CFBundleTypeName</key><string>NES game</string>
            <key>CFBundleTypeRole</key><string>Viewer</string>
            <key>CFBundleTypeExtensions</key>
            <array><string>nes</string><string>fds</string></array>
        </dict>
    </array>
</dict>
</plist>
PLIST
    sign_macos_application
}

# SDL3 goes first, because its signature is for the framework where it came from, and the application needs a valid one.
sign_macos_application() {
    for code in "$new"/Contents/MacOS/libSDL3* "$new"; do
        [ -e "$code" ] || continue
        answer=$(codesign --force --sign - "$code" 2>&1) || echo "Could not sign $NAME, so macOS may refuse to open it: $answer" >&2
    done
}

# A link would hide from the emulator the folder where it is, and SDL3 with it.
add_macos_command() {
    cat > "$COMMAND" << 'SCRIPT'
#!/bin/sh
exec "$HOME/Applications/SelfMat NES.app/Contents/MacOS/selfmat-nes" "$@"
SCRIPT
    chmod +x "$COMMAND"
}

is_our_command() {
    [ -L "$COMMAND" ] || grep -qs "$NAME.app/Contents/MacOS/selfmat-nes" "$COMMAND"
}

install_emulator() {
    command -v tar > /dev/null || fail "tar is needed to install $NAME"
    latest=$(get -I -o /dev/null -w '%{url_effective}' "$RELEASES/latest") || fail "Could not reach $RELEASES"
    version=${latest##*/v}
    file=selfmat-nes-$version-$system.tar.gz
    work=$(mktemp -d)
    new_folder=$(dirname "$home")/.selfmat-nes-new
    new=$new_folder/$(basename "$home")
    trap 'rm -rf "$work" "$new_folder"' EXIT
    trap 'exit 1' INT TERM

    echo "Downloading $NAME $version"
    download "$RELEASES/download/v$version/$file" "$work/$file"
    download "$RELEASES/download/v$version/SHA256SUMS" "$work/SHA256SUMS"
    check "$work" "$file"
    tar -xzf "$work/$file" -C "$work"
    package=$work/${file%.tar.gz}
    [ -x "$package/selfmat-nes" ] || fail "The package does not have the emulator. Nothing was installed"

    rm -rf "$new_folder"
    mkdir -p "$new_folder" "$(dirname "$COMMAND")"
    if [ "$system" = linux-x64 ]; then
        download "$SITE/icon.png" "$work/icon.png"
        mv "$package" "$new"
    else
        download "$SITE/icon.icns" "$work/icon.icns"
        make_macos_application
    fi
    if [ -e "$COMMAND" ] && ! is_our_command; then
        fail "$COMMAND already exists and is not from this script. Nothing was installed"
    fi
    remove_program
    mv "$new" "$home"
    rm -f "$COMMAND"
    if [ "$system" = linux-x64 ]; then
        ln -s "$home/selfmat-nes" "$COMMAND"
        add_to_linux_menu
    else
        add_macos_command
    fi
    update_menus

    echo "$NAME $version is installed. Open it from your applications$(command_hint)"
    echo "To take it out: curl -fsSL $SITE/install.sh | sh -s -- --uninstall"
}

command_hint() {
    case ":$PATH:" in
        *":$(dirname "$COMMAND"):"*) echo ", or with the command selfmat-nes" ;;
        *) echo ", or with $COMMAND" ;;
    esac
}

# Removes only a folder that has the emulator.
remove_program() {
    if [ -x "$home/selfmat-nes" ] || [ -x "$home/Contents/MacOS/selfmat-nes" ]; then
        rm -rf "$home"
    elif [ -e "$home" ]; then
        fail "$home is not from this script, so it stays"
    fi
}

uninstall_emulator() {
    [ -e "$home" ] || is_our_command || [ -e "$MENU_ENTRY" ] || echo "$NAME was not installed"
    remove_program
    if is_our_command; then rm "$COMMAND"; fi
    rm -f "$MENU_ENTRY" "$ICON"
    update_menus
    if [ "$1" = --settings ]; then
        rm -f "$SETTINGS/settings.properties"
        rmdir "$SETTINGS" 2> /dev/null || true
        echo "$NAME and its settings are gone. Your games and saves are where they were"
    else
        echo "$NAME is gone. Your games, saves and settings are where they were"
    fi
}

main() {
    find_system
    case "${1:-}" in
        "") install_emulator ;;
        --uninstall) uninstall_emulator "${2:-}" ;;
        *) fail "Unknown option $1. The only ones are --uninstall and --uninstall --settings" ;;
    esac
}

main "$@"
