#!/bin/bash
# usage: g.sh <worktree> <gradle args...> ; runs Gradle and everything it starts inside the memory-limited slice.
# Each Java program gets 2 GB of heap (HEAP=3G to change).
. "$(dirname "${BASH_SOURCE[0]}")/env.sh"
limit_memory
cd "$1" || exit 1; shift
for i in $(seq 100); do
  [ "$(awk '/MemAvailable/{print int($2/1024)}' /proc/meminfo)" -gt 6000 ] && break
  [ "$i" = 100 ] && { echo "less than 6 GB of memory free, not starting"; exit 4; }
  sleep 2
done
export JAVA_TOOL_OPTIONS="-Xmx${HEAP:-2G} $JAVA_TOOL_OPTIONS"
exec systemd-run --user --scope --quiet --collect --slice=crawl.slice ./gradlew "$@"
