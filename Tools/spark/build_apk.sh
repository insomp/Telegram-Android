#!/usr/bin/env bash
# Builds the APK on your own Ubuntu or Debian machine, as "Build APK" does on GitHub.
#
#     Tools/spark/build_apk.sh
#
# It takes these files from ~/SidelaneKey, or from the folder in SIDELANE_KEYS:
#     network.json       what `sparkd key` printed on your server
#     sidelane.keystore  your signing key; without it the APK is signed with the public test key
#     maps.txt           your Google Maps key; without it the map stays blank
#
# The first run installs Java 17 and Google's Android tools (about 5 GB, in ~/android-sdk or ANDROID_HOME) and accepts
# their licences. The APK goes to ~/SidelaneAPK. The source is left as it was.
set -euo pipefail

say() { printf '\n==> %s\n' "$*"; }
die() { printf '\nStopped: %s\n' "$*" >&2; exit 1; }

cd "$(dirname "$0")/../.."
root=$PWD
keys=${SIDELANE_KEYS:-$HOME/SidelaneKey}
out=${SIDELANE_APK:-$HOME/SidelaneAPK}
export ANDROID_HOME=${ANDROID_HOME:-$HOME/android-sdk}
export ANDROID_SDK_ROOT=$ANDROID_HOME
[ "$(id -u)" = 0 ] && sudo= || sudo=sudo

# --- can it work here?

[ "$(uname -s)-$(uname -m)" = Linux-x86_64 ] || die "Google's build tools need Linux on an Intel or AMD processor. This is $(uname -s) on $(uname -m)."
command -v apt-get > /dev/null || die "this script knows only Ubuntu and Debian."
[ -f "$keys/network.json" ] || die "$keys/network.json is missing. Run \`sparkd key\` on your server and save what it prints there."
memory=$(awk '/^(MemTotal|SwapTotal):/ { kb += $2 } END { print int(kb / 1048576) }' /proc/meminfo)
if [ "$memory" -lt 14 ] && [ -z "${FORCE:-}" ]; then
    die "the build needs 16 GB of memory, and this machine has $memory GB with its swap. Add swap first:
    ${sudo:+sudo }fallocate -l 16G /swapfile && ${sudo:+sudo }chmod 600 /swapfile && ${sudo:+sudo }mkswap /swapfile && ${sudo:+sudo }swapon /swapfile
It will be slower than real memory. To try without, put FORCE=1 before the command."
fi
free=$(df -Pk "$root" | awk 'NR == 2 { print int($4 / 1048576) }')
if [ "$free" -lt 25 ] && [ -z "${FORCE:-}" ]; then
    die "only $free GB of disk space are free. The first build needs about 60, later ones about 25."
fi
if [ -n "$(git status --porcelain --untracked-files=no --ignore-submodules)" ]; then
    git status --short --untracked-files=no --ignore-submodules | head
    die "these files were changed. If an earlier build was cut off, undo it with: git checkout -- ."
fi
if pgrep -x sparkd > /dev/null; then
    say "Warning: your chat server runs on this machine. It may be slow during the build."
fi
# Whatever else runs here goes first, and if memory runs out, the build ends and not the rest.
renice -n 15 $$ > /dev/null 2>&1 || true
{ echo 900 > /proc/self/oom_score_adj; } 2> /dev/null || true

# --- tools

need=()
for p in openjdk-17-jdk git curl unzip python3; do
    dpkg-query -W -f='${Status}' "$p" 2> /dev/null | grep -q 'ok installed' || need+=("$p")
done
if [ ${#need[@]} -gt 0 ]; then
    say "Installing ${need[*]}"
    $sudo apt-get update -qq
    $sudo apt-get install -y -qq "${need[@]}"
fi
JAVA_HOME=${SIDELANE_JAVA:-/usr/lib/jvm/java-17-openjdk-amd64}
export JAVA_HOME PATH=$JAVA_HOME/bin:$PATH
[ -x "$JAVA_HOME/bin/java" ] || die "Java 17 is not in $JAVA_HOME."

# --- your signing key: ask now, not after an hour

if [ -f "$keys/sidelane.keystore" ]; then
    if [ -z "${KEYSTORE_PASSWORD:-}" ]; then
        read -rsp "Password of sidelane.keystore (nothing shows while you type): " KEYSTORE_PASSWORD
        echo
    fi
    export KEYSTORE_PASSWORD
    alias=${KEY_ALIAS:-sidelane}
    print=$(LC_ALL=C keytool -list -v -keystore "$keys/sidelane.keystore" -storepass:env KEYSTORE_PASSWORD -alias "$alias" 2> /dev/null | sed -n 's/^[[:space:]]*SHA1: //p' | head -1) || true
    [ -n "$print" ] || die "the password is wrong, or the key in sidelane.keystore is not called \"$alias\"."
    say "Signing with your key, SHA-1 $print"
else
    say "Warning: no $keys/sidelane.keystore. The APK gets the public test key: fine to try, not to give to others."
fi

# --- Google's Android tools

if [ ! -x "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" ]; then
    version=$(sed -n 's/^ENV ANDROID_CMDLINE_TOOLS_VERSION=//p' Dockerfile)
    say "Downloading Google's Android tools"
    tmp=$(mktemp -d)
    curl -fL --retry 5 -o "$tmp/tools.zip" "https://dl.google.com/android/repository/commandlinetools-linux-${version}_latest.zip"
    unzip -q "$tmp/tools.zip" -d "$tmp"
    mkdir -p "$ANDROID_HOME/cmdline-tools"
    rm -rf "$ANDROID_HOME/cmdline-tools/latest"
    mv "$tmp/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
    rm -rf "$tmp"
fi
sdk=$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager
(yes || true) | "$sdk" --licenses > /dev/null || true
"$sdk" "platforms;android-36" "build-tools;36.0.0" "ndk;27.2.12479018" "cmake;3.22.1" > /dev/null

say "Fetching the libraries the app is made of"
git submodule update --init --recursive --depth=1 --jobs 4

# --- your settings, only while it builds

restore() {
    changed=$(git diff --name-only --ignore-submodules)
    [ -z "$changed" ] || printf '%s\n' "$changed" | git checkout -q --pathspec-from-file=-
}
trap restore EXIT
trap 'exit 130' INT TERM HUP

python3 Tools/spark/configure_network.py "$keys/network.json"
if [ -f "$keys/maps.txt" ]; then
    MAPS_API_KEY=$(tr -d '[:space:]' < "$keys/maps.txt") python3 Tools/spark/set_maps_key.py
else
    say "Warning: no $keys/maps.txt. The map of a location stays blank."
fi
if [ -f "$keys/sidelane.keystore" ]; then
    cp "$keys/sidelane.keystore" TMessagesProj/config/release.keystore
    export ORG_GRADLE_PROJECT_RELEASE_STORE_PASSWORD=$KEYSTORE_PASSWORD ORG_GRADLE_PROJECT_RELEASE_KEY_PASSWORD=${KEY_PASSWORD:-$KEYSTORE_PASSWORD} ORG_GRADLE_PROJECT_RELEASE_KEY_ALIAS=$alias
fi

say "Building. The first time takes an hour or more; the log is in $out/build.log"
mkdir -p "$out"
apks=TMessagesProj_App/build/outputs/apk/afat/release
rm -rf "$apks"
./gradlew --no-daemon --console=plain :TMessagesProj_App:assembleAfatRelease --stacktrace 2>&1 | tee "$out/build.log" || die "the build failed. The reason is near the end of $out/build.log"

apk=$(find "$apks" -name '*.apk' | head -1)
[ -n "$apk" ] || die "there is no APK in $apks."
signed=$("$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --print-certs "$apk" | sed -n 's/.*SHA-1 digest: //p' | head -1)
if [ -n "${print:-}" ] && [ "$signed" != "$(printf '%s' "$print" | tr -d : | tr A-F a-f)" ]; then
    die "the APK is not signed with your key but with $signed."
fi
file=$out/Sidelane-$(date +%Y%m%d-%H%M).apk
cp "$apk" "$file"
say "Done: $file"
