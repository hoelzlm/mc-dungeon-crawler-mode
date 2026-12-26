#!/bin/bash
# usage: checks.sh <worktree> ; compiles once, then runs build (unit tests, lint, jar), the three parts of the
# game tests and the smoke test side by side. One run at a time on the machine; waits up to 9 minutes for its turn.
. "$(dirname "${BASH_SOURCE[0]}")/env.sh"
limit_memory
WT=$(cd "$1" && pwd -P) || exit 1
exec 9>"$LOCKS/checks.lock"
flock -w 540 9 || { echo "another check run holds the slot for 9 minutes, try again"; exit 3; }
cd "$WT" || exit 1
G=$AGENTS_DIR/g.sh; L=$CACHE/checks/$(basename "$WT"); mkdir -p "$L"; rm -f "$L"/gt*.log
"$G" "$WT" testClasses gametestClasses downloadAssets --max-workers=6 > "$L/compile.log" 2>&1 9>&- ||
  { echo "compile failed, see $L/compile.log"; grep -E 'error:|went wrong' -A3 "$L/compile.log" | head -40; exit 1; }
if grep -q gameTestPart build.gradle; then tasks="runGameTestPart1 runGameTestPart2 runGameTestPart3"; else tasks=runGameTestServer; fi
"$G" "$WT" build --max-workers=4 > "$L/build.log" 2>&1 9>&- & b=$!
i=0; g=()
for t in $tasks; do
  i=$((i+1)); timeout 420 "$G" "$WT" "$t" > "$L/gt$i.log" 2>&1 9>&- & g+=($!)
done
"$G" "$WT" smokeTest > "$L/smoke.log" 2>&1 9>&- & s=$!
wait $b; br=$?
gr=0; for p in "${g[@]}"; do wait "$p" || gr=1; done
wait $s; sr=$?
echo "build=$br gametest=$gr smoke=$sr (logs in $L)"; grep -hE 'required tests' "$L"/gt*.log
[ $br = 0 ] || grep -vE '^$|^\s+at ' "$L/build.log" | tail -30
[ $gr = 0 ] || grep -hE 'failed|FAILED|Exception' "$L"/gt*.log | head -15
[ $sr = 0 ] || tail -20 "$L/smoke.log"
exit $((br+gr+sr))
