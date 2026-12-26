#!/bin/bash
# Sourced by the other scripts: where the repo and the working data are, the shared memory limit, the X tools.
AGENTS_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)
REPO=$(cd "$AGENTS_DIR/../.." && pwd -P)
CACHE=${FLOORFALL_AGENTS_CACHE:-${XDG_CACHE_HOME:-$HOME/.cache}/floorfall-agents}
LOCKS=$CACHE/locks
PLAY=$CACHE/play
XV=$CACHE/xvfb/root
mkdir -p "$LOCKS" "$PLAY" || exit 1

# Puts crawl.slice, the memory limit that all worktrees and agents share, in place: 20 GB, on smaller machines
# two thirds of the RAM. Ends the script when that is not possible: nothing may run without a limit.
limit_memory() {
  command -v systemd-run >/dev/null 2>&1 || { echo "systemd-run is missing: Gradle and games only run inside a memory limit, so nothing was started" >&2; exit 5; }
  local cap
  cap=$(awk '/MemTotal/{c=int($2*2/3/1024); print (c>20480 ? 20480 : c)}' /proc/meminfo)
  systemctl --user set-property --runtime crawl.slice "MemoryMax=${cap}M" MemorySwapMax=1G >/dev/null 2>&1 ||
    { echo "systemctl --user cannot set the memory limit of crawl.slice (no user session?): nothing was started" >&2; exit 5; }
}

# Makes the unpacked Xvfb, xdotool and xwd of setup.sh usable; system-wide ones serve where setup.sh unpacked none.
use_x() {
  export PATH=$XV/usr/bin:$PATH
  export LD_LIBRARY_PATH=$XV/usr/lib/$(uname -m)-linux-gnu
  local tool
  for tool in Xvfb xdotool xwd; do
    command -v "$tool" >/dev/null 2>&1 || { echo "$tool is missing: run $AGENTS_DIR/setup.sh" >&2; exit 1; }
  done
}
