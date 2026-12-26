#!/bin/bash
# usage: stop.sh <display> ; stops the client (Java processes of this user that draw on that virtual display) and its Xvfb
. "$(dirname "${BASH_SOURCE[0]}")/env.sh"
D=$1; [ -n "$D" ] && [ "$D" -ge 70 ] || { echo "give a virtual display number (70 or more)"; exit 1; }
pids() { for p in $(pgrep -u "$UID" -x java); do tr '\0' '\n' 2>/dev/null < "/proc/$p/environ" | grep -qx "DISPLAY=:$D" && echo "$p"; done; }
found=$(pids); [ -n "$found" ] && kill -TERM $found 2>/dev/null
for i in 1 2 3 4 5 6 7 8; do [ -z "$(pids)" ] && break; sleep 1; done
found=$(pids); [ -n "$found" ] && kill -KILL $found 2>/dev/null
if [ -f "$PLAY/xvfb-$D.pid" ]; then
  # the file survives a reboot, so the number may belong to another program by now
  x=$(cat "$PLAY/xvfb-$D.pid"); [ "$(cat "/proc/$x/comm" 2>/dev/null)" = Xvfb ] && kill "$x"
  rm -f "$PLAY/xvfb-$D.pid"
fi
exit 0
