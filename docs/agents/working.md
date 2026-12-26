# Working as an agent on this machine

## Scripts

All in `tools/agents/`, each with its usage in its first lines. Run `setup.sh` first: it rebuilds the X tools and the readable Minecraft sources. Logs, locks and unpacked files live in `${XDG_CACHE_HOME:-$HOME/.cache}/floorfall-agents`, shared by all worktrees and agents.

| Script | Does |
|---|---|
| `g.sh <worktree> <gradle args>` | every Gradle call |
| `git.sh <worktree> <git args>` | every commit and merge (the hook runs Gradle) |
| `checks.sh <worktree>` | the full checks |
| `repeat.sh <worktree> <times>` | the game tests again and again, to catch a flaky one |
| `play.sh`, `x.sh`, `sheet.sh`, `stop.sh` | the real client on a virtual display |
| `guard.sh` | last resort when memory runs out |

## Memory

Agents working side by side once used all 32 GB and the computer had to be stopped. So:

- Gradle runs only through the scripts, which put it in `crawl.slice` (at most 20 GB for all agents together) with 2 GB of heap per program. Stop a build of your own through its task or process id; `gradlew --stop` would stop everybody's.
- Before a client or a full check, `free -g` shows at least 8 GB available, and `systemctl --user show crawl.slice -p MemoryCurrent` is under 15 GB; wait otherwise.
- One client per agent, three on the machine. Stop it as soon as you have your pictures.
- A test run holds at most 20 copies of one test.
- Whoever splits work among agents starts `guard.sh &` once, and runs about three building agents at a time.
- A killed program: read `guard.log` in the cache folder and report it. Starting it again with more memory or a higher limit is not the fix.
- `/tmp` lies in memory: keep large logs, frames and dumps out of it and delete your own when done.

## Worktrees

Every task has its own, beside the main checkout, started from the current `origin/main` (or the branch your task names):

```
git fetch origin
git worktree add -b <type>/<slug> ../mc-wt-<slug> origin/main
```

The name `mc-wt-*` matters: `guard.sh` and the client limit look for it. Work only in your own. Once its branch is merged, remove it (`git worktree remove ../mc-wt-<slug>`) and delete the branch.

## Never touch

- The main checkout (first line of `git worktree list`): it is the user's, with uncommitted work. From it, only read and add worktrees.
- The user's play copy `mc-play` beside it, a game running from it, and the `mc-release-*` folders, whose jars were handed out.
- Display `:0`, the user's screen.
- Any `eula.txt`: accepting is the user's decision. `smokeTest` copies an acceptance the user already gave.
- Processes, worktrees and `run/` folders of others.

## Checks

While iterating, run the narrow ones: `g.sh <worktree> test --tests X`, `compileJava`. On the final commit run `checks.sh`: build, the game test parts and the smoke test side by side, one run at a time on the machine. Give it a 600000 ms timeout or run it in the background. All of it passes; no test is skipped or weakened to save time.

What the tasks check, and the 20-runs rule for a new game test, are in `CODING_STANDARDS.md`. Temporary copies of the test in one run are quicker than 20 runs.

Keep each command to about a minute: run independent ones side by side, and stop waiting as soon as success or failure shows.

## See it in the real client

A change a player can see is looked at in the client, from a player's eyes.

```
tools/agents/play.sh <worktree> <display>        # throwaway world with commands, about 15 s
tools/agents/x.sh <display> cmd "/crawl apocalypse"
tools/agents/x.sh <display> shot <file.png>
tools/agents/x.sh <display> keydown w            # any xdotool arguments
tools/agents/sheet.sh <sheet.png> <file.png>...
tools/agents/stop.sh <display>
```

Take your own display number, 100 plus your issue number. Screenshots cost many tokens: take few, and read several as one sheet.

## Committing and merging

- Commit after each finished step: what is not committed is what gets lost. Push or open a pull request only when your task says so.
- Before handing over, merge the current tip of the target branch into yours and run `checks.sh` on the result.
- In a conflict keep both sides. Work in parallel meets in shared files (`Event`, `Effect`, `CrawlEngine`, `CrawlAdapter`, `en_us.json`, loot tables, `ArchitectureTest`, `GLOSSARY.md`): keep your edits there small and local.
- Take the next free ADR number after merging.

## Report

At most 25 lines: branch and commit; each acceptance criterion as met, with evidence (test name, screenshot path), or not met; decisions a maintainer should know; what is unverified; anything broken that you saw outside your task. Claim only what you ran.
