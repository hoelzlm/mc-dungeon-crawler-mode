#!/bin/bash
# usage: repeat.sh <worktree> <times> ; runs all game tests again and again, one log per run
. "$(dirname "${BASH_SOURCE[0]}")/env.sh"
WT=$(cd "$1" && pwd -P) || exit 1
n=$(basename "$WT"); L=$CACHE/repeat; mkdir -p "$L"
for i in $(seq "$2"); do
  timeout 300 "$AGENTS_DIR/g.sh" "$WT" runGameTestServer > "$L/$n-$i.log" 2>&1
  echo "$n run $i exit $?: $(grep -hE 'failed at|IllegalState|error:|All [0-9]+ required' "$L/$n-$i.log" | sed 's/.*crawlmode:/crawlmode:/' | cut -c1-260 | sort -u | tr '\n' '|')"
done
echo "logs: $L/$n-*.log"
