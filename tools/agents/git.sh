#!/bin/bash
# usage: git.sh <worktree> <git args...> ; git whose hooks (they run Gradle) stay inside the memory-limited slice
. "$(dirname "${BASH_SOURCE[0]}")/env.sh"
limit_memory
cd "$1" || exit 1; shift
export JAVA_TOOL_OPTIONS="-Xmx2G $JAVA_TOOL_OPTIONS"
exec systemd-run --user --scope --quiet --collect --slice=crawl.slice git "$@"
