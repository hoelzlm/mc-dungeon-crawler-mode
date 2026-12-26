#!/bin/bash
# usage: guard.sh & ; last resort: when less than 4 GB is free, stops the largest Java process that runs in a
# worktree of this repo whose folder is named mc-wt-*, never anything else (never the main checkout or mc-play).
. "$(dirname "${BASH_SOURCE[0]}")/env.sh"
GITDIR=$(git -C "$REPO" rev-parse --path-format=absolute --git-common-dir) || exit 1
# the first entry of the list is the main checkout
worktrees() { git --git-dir="$GITDIR" worktree list --porcelain | sed -n 's/^worktree //p' | tail -n +2 | grep '/mc-wt-[^/]*$'; }
ours() {
  local cwd=$1 wt
  while IFS= read -r wt; do
    [[ $cwd == "$wt" || $cwd == "$wt"/* ]] && return 0
  done < <(worktrees)
  return 1
}
exec 9>"$LOCKS/guard.lock"; flock -n 9 || exit 0
while sleep 2; do
  free=$(awk '/MemAvailable/{print int($2/1024)}' /proc/meminfo)
  [ "$free" -gt 4000 ] && continue
  best=0; pid=
  for p in $(pgrep -u "$UID" -x java); do
    ours "$(readlink "/proc/$p/cwd")" || continue
    r=$(awk '/VmRSS/{print $2}' "/proc/$p/status" 2>/dev/null); [ "${r:-0}" -gt "$best" ] && { best=$r; pid=$p; }
  done
  [ -n "$pid" ] && { echo "$(date +%T) free=${free}MB, stopped $pid ($((best/1024))MB) in $(readlink "/proc/$pid/cwd")" >> "$CACHE/guard.log"; kill -9 "$pid"; sleep 3; }
done
