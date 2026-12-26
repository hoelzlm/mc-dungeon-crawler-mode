#!/bin/bash
# usage: setup.sh ; rebuilds what the other scripts and the API notes need and the repo does not hold:
#   $CACHE/xvfb/root  Xvfb, xdotool and xwd, unpacked from the distribution's packages without root
#   $CACHE/mcsrc      readable Minecraft and NeoForge sources (from the Gradle artifacts of this project)
#   $CACHE/mcres      their assets/ and data/ (the reference for JSON files)
#   $CACHE/fmlsrc     sources of the FML loader, when Gradle has downloaded them
# Safe to run again: what is there for the current versions is kept.
. "$(dirname "${BASH_SOURCE[0]}")/env.sh"
fail() { echo "setup.sh: $*" >&2; exit 1; }
exec 9>"$LOCKS/setup.lock"; flock -w 540 9 || fail "another setup.sh is still running"
for tool in unzip python3 flock git; do command -v $tool >/dev/null 2>&1 || fail "$tool is missing, please install it"; done
python3 -c 'import PIL' 2>/dev/null || fail "Python's PIL is missing (package python3-pil), needed for screenshots"

X_PACKAGES="xvfb xdotool libxdo3 x11-apps"
missing_libraries() {
  local tool
  for tool in Xvfb xdotool xwd; do LD_LIBRARY_PATH=$XV/usr/lib/$(uname -m)-linux-gnu ldd "$XV/usr/bin/$tool"; done |
    grep 'not found' | sort -u | tr -d '\t' | tr '\n' ' '
}
x_complete() { [ -x "$XV/usr/bin/Xvfb" ] && [ -x "$XV/usr/bin/xdotool" ] && [ -x "$XV/usr/bin/xwd" ] && [ -z "$(missing_libraries)" ]; }
if x_complete; then
  echo "X tools: already there"
else
  command -v apt-get >/dev/null 2>&1 && command -v dpkg-deb >/dev/null 2>&1 ||
    fail "no apt-get/dpkg-deb: install Xvfb, xdotool and xwd with your package manager instead"
  rm -rf "$CACHE/xvfb"; mkdir -p "$CACHE/xvfb/debs" "$XV"
  (cd "$CACHE/xvfb/debs" && apt-get download $X_PACKAGES) || fail "apt-get download failed (are the package lists current?)"
  for deb in "$CACHE"/xvfb/debs/*.deb; do dpkg-deb -x "$deb" "$XV" || fail "cannot unpack $deb"; done
  x_complete || fail "the unpacked X tools are incomplete: $(missing_libraries)"
  echo "X tools: unpacked into $XV"
fi

property() { sed -n "s/^$1=//p" "$REPO/gradle.properties"; }
MC=$(property minecraft_version); NEO=$(property neo_version)
[ -n "$MC" ] && [ -n "$NEO" ] || fail "no minecraft_version or neo_version in $REPO/gradle.properties"
GRADLE_HOME=${GRADLE_USER_HOME:-$HOME/.gradle}
PATCHED=$REPO/build/moddev/artifacts/minecraft-patched-$NEO-sources.jar
CLIENT=$GRADLE_HOME/caches/neoformruntime/artifacts/minecraft_${MC}_client.jar
jar_of() { find "$GRADLE_HOME/caches/modules-2/files-2.1/$1" -name "$2" 2>/dev/null | sort -V | tail -1; }
neoforge_jar() { jar_of "net.neoforged/neoforge/$NEO" "neoforge-$NEO-$1.jar"; }
current() { [ "$(cat "$CACHE/$1/.version" 2>/dev/null)" = "$2" ]; }
# a folder is filled as <name>.new and replaces the old one only when it is complete
fresh() { rm -rf "${CACHE:?}/$1.new"; mkdir -p "$CACHE/$1.new"; }
extract() { local into=$1 jar=$2; shift 2; unzip -qo "$jar" "$@" -d "$CACHE/$into.new" || fail "cannot unpack $jar"; }
keep() { echo "$2" > "$CACHE/$1.new/.version"; rm -rf "${CACHE:?}/$1"; mv "$CACHE/$1.new" "$CACHE/$1"; echo "$1: unpacked into $CACHE/$1"; }

if current mcsrc "$NEO" && current mcres "$NEO"; then
  echo "mcsrc, mcres: already there for NeoForge $NEO"
else
  if [ ! -f "$PATCHED" ] || [ ! -f "$CLIENT" ] || [ -z "$(neoforge_jar sources)" ] || [ -z "$(neoforge_jar universal)" ]; then
    echo "asking Gradle for the Minecraft artifacts (takes minutes the first time)"
    "$AGENTS_DIR/g.sh" "$REPO" createMinecraftArtifacts > "$CACHE/setup-gradle.log" 2>&1 9>&- ||
      { tail -20 "$CACHE/setup-gradle.log"; fail "Gradle failed, see $CACHE/setup-gradle.log"; }
  fi
  SOURCES=$(neoforge_jar sources); UNIVERSAL=$(neoforge_jar universal)
  for jar in "$PATCHED" "$CLIENT" "$SOURCES" "$UNIVERSAL"; do
    [ -f "$jar" ] || fail "Gradle artifact missing: ${jar:-neoforge $NEO sources or universal jar under $GRADLE_HOME}"
  done
  fresh mcsrc; extract mcsrc "$PATCHED"; extract mcsrc "$SOURCES"; keep mcsrc "$NEO"
  fresh mcres; extract mcres "$CLIENT" 'assets/*' 'data/*'; extract mcres "$UNIVERSAL" 'assets/*' 'data/*'; keep mcres "$NEO"
fi

LOADER=$(jar_of net.neoforged.fancymodloader/loader 'loader-*-sources.jar')
DISPLAY_JAR=$(jar_of net.neoforged.fancymodloader/earlydisplay 'earlydisplay-*-sources.jar')
if [ -z "$LOADER" ]; then
  echo "fmlsrc: skipped, Gradle has not downloaded the loader sources"
elif current fmlsrc "$(basename "$LOADER")"; then
  echo "fmlsrc: already there"
else
  fresh fmlsrc; extract fmlsrc "$LOADER"; [ -n "$DISPLAY_JAR" ] && extract fmlsrc "$DISPLAY_JAR"; keep fmlsrc "$(basename "$LOADER")"
fi
echo "done: $CACHE"
