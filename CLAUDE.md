## Agent skills

### Issue tracker

Issues and specs are GitHub issues in `hoelzlm/floorfall`, used through the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Triage labels

Default five-role vocabulary (`needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`). See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: one `GLOSSARY.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.

## Standards and checks

Read `CODING_STANDARDS.md` before reviewing or finishing a change. `./gradlew build` (and `check`) enforce it; Gradle runs on any JDK 17+ and provisions Java 25 itself, so never export `JAVA_HOME` by hand. `./gradlew smokeTest` boots the server and writes `build/smoke/server.log`; the user must accept the Mojang EULA once (`run/eula.txt`, `eula=true`), agents never write it.

`./gradlew runGameTestServer` runs the game tests under `src/gametest` (see `CODING_STANDARDS.md` Checks).

`./gradlew runClient` starts the game for a playtest; `run/` is per checkout and gitignored, so a git worktree has no `run/eula.txt` of its own (see `CODING_STANDARDS.md` Checks).

`main` takes only commits whose four GitHub checks passed. After merging, wait for the run on `main` itself and act on a red one.

## Working as an agent on this machine

Start every Gradle call, commit, full check and game client through the scripts in `tools/agents/`: they cap memory, since parallel runs once filled the whole computer. Read `docs/agents/working.md` before the first one, and before splitting work among agents.

Minecraft 26.3 renamed and moved much of what you remember from 1.21: look an API up in `docs/agents/minecraft-26.3-api.md` before writing against it.

The shell is zsh: quote globs (`--include='*.java'`), or the command stops without searching.
