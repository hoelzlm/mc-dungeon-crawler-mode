#!/bin/bash
# usage: play.sh <worktree> <display-number> ; starts the client on a virtual display in a throwaway creative
# world with commands. Extra JVM properties go in JPROPS.
. "$(dirname "${BASH_SOURCE[0]}")/env.sh"
limit_memory
WT=$(cd "$1" && pwd -P) || exit 1
D=$2; [ -n "$D" ] && [ "$D" -ge 70 ] || { echo "give a virtual display number (70 or more)"; exit 1; }
use_x
if ! DISPLAY=:$D timeout 3 xdotool getdisplaygeometry >/dev/null 2>&1; then
  setsid nohup Xvfb ":$D" -screen 0 1280x720x24 +extension GLX > "$PLAY/xvfb-$D.log" 2>&1 &
  echo $! > "$PLAY/xvfb-$D.pid"; sleep 2
fi
cd "$WT" || exit 1
others=$(pgrep -fc "mc-wt-.*clientRunVmArgs"); [ "$others" -ge 3 ] && { echo "three clients are already running, wait until one stops"; exit 3; }
if [ ! -d run/world ]; then "$AGENTS_DIR/g.sh" "$WT" smokeTest > "$PLAY/seed-$D.log" 2>&1 || { tail -20 "$PLAY/seed-$D.log"; exit 1; }; fi
mkdir -p run/saves; rm -rf run/saves/playtest; cp -r run/world run/saves/playtest; rm -f run/saves/playtest/session.lock
python3 "$AGENTS_DIR/cheats.py" run/saves/playtest/level.dat
[ -f run/options.txt ] || printf 'onboardAccessibility:false\ntutorialStep:none\nskipMultiplayerWarning:true\npauseOnLostFocus:false\nsoundCategory_master:0.0\nrenderDistance:6\nguiScale:2\n' > run/options.txt
unset LD_LIBRARY_PATH
LOG=$PLAY/client-$D.log
: > "$LOG"
DISPLAY=:$D WAYLAND_DISPLAY= LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe LP_NUM_THREADS=4 JAVA_TOOL_OPTIONS="$JPROPS" \
  HEAP=3G setsid nohup "$AGENTS_DIR/g.sh" "$WT" runClient --args="@$WT/build/moddev/clientRunProgramArgs.txt --quickPlaySingleplayer playtest --username Tester --width 1280 --height 720" > "$LOG" 2>&1 &
echo $! > "$PLAY/client-$D.pid"
for i in $(seq 45); do
  sleep 1
  if grep -q 'recipe priority overrides' "$LOG"; then
    if grep -q '^guiScale:3' run/options.txt; then "$AGENTS_DIR/x.sh" "$D" mousemove 880 465 click 1; else "$AGENTS_DIR/x.sh" "$D" mousemove 800 310 click 1; fi
  fi
  grep -q 'joined the game' "$LOG" && { echo "joined after ${i}s"; exit 0; }
  grep -q 'BUILD FAILED\|Crash report' "$LOG" && { grep -m5 'Exception\|went wrong' "$LOG"; exit 1; }
done
echo "not joined after 45s, see $LOG"; tail -5 "$LOG"; exit 2
