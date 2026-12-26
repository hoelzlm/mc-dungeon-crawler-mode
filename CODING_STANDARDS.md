# Coding standards

Read this during review. It holds the judgement calls; machines hold the mechanical rules (see Checks).

## Standards

- **The engine decides, adapters translate.** A rule, number, threshold or branch on game state lives in `src/engine` and is tested there (ADR 0002). An adapter converts a game callback into an engine `Event` and an engine `Effect` into world changes, and nothing more. When an adapter grows an `if` about the Crawl, move it into the engine.
- **Adapters meet through the hub.** `CrawlAdapter` wires the others; a sibling adapter calls another only through the allowlist in `ArchitectureTest`. Reach for a new engine `Event` or `Effect` before adding an edge. A stateless lookup that two adapters need goes into a shared helper listed in `SHARED_HELPERS` in `ArchitectureTest`, never a copy.
- **One source of truth.** A constant, a resource path, a tag prefix, the mod id and the Host prefix (`[The Host] `) are each declared once and referenced everywhere else (`CrawlMode.MOD_ID`, `HostChat`). A second copy is a bug even when the values match today.
- **Per-floor data over hard-coded floors.** Floor-specific behaviour stands in the folder of that Floor (ADR 0004, "A Floor is a folder"). A `switch` or `if` on a floor number in code means the data model is missing a field.
- **Content is data.** New mobs, loot, Achievements, Host lines and templates are text-file changes validated on load with a line number; code changes only when the format itself changes.
- **Names come from `GLOSSARY.md`.** Use **Crawler**, **Floor**, **Stairwell** and the rest exactly, in types, methods and tests; never an `_Avoid_` term. A concept without a glossary entry gets one in the same change.
- **Model with the type system.** Use records for values, sealed interfaces with pattern-matching `switch` for closed sets such as `Event` and `Effect` (no `default` branch that hides a new case), immutable state by default, and constructor validation so a bad value cannot exist. Prefer flexible constructor bodies (Java 25) to static factory workarounds when arguments need checking before `super(...)` or `this(...)`.
- **Absence is explicit.** Return `Optional` from a query that may find nothing; never take it as a parameter or store it in a field. Elsewhere state non-null as the contract and fail early on a violation; return empty collections, not `null`.
- **State has an owner.** Mutable state lives in an object the engine or an adapter instance owns, reset on server start and stop. A new `static` mutable field in an adapter is a smell to justify in an ADR, since two servers in one JVM (integrated server plus a test) share it.
- **What remembers a player or a level has a lifecycle.** Anything that holds a `ServerPlayer`, `LocalPlayer`, `Level`, entity or a sound past the current tick says what happens on each of the four breaks: death and respawn (the player object is replaced), a change of dimension, logout and rejoin, server restart. Hold the UUID and look the player up, or drop the reference on the break. A game test plays each break the feature can meet; on the client, where none runs, the pull request names what was tried by hand.
- **Server logic stays on the server.** Gameplay decisions run only where `isClientSide()` is false and in server-only classes; client code (HUD, screens) is registered in a `dist`-guarded class, and anything the client needs travels as a packet or an existing vanilla mechanism.
- **Register in the right place.** Registry content goes through `DeferredRegister` attached to the mod bus in the mod constructor; runtime game events go on `NeoForge.EVENT_BUS`; lifecycle events on the mod bus. Do not query a registry during registration.
- **Prefer data-driven Minecraft content.** Dimensions, loot, tags and similar belong in datapack JSON under `data/crawlmode/` over code that builds them.
- **Textures and creature shapes are generated.** They come from `tools/textures` (`python3 tools/textures/build.py`); change the script, never its output (ADR 0010). The sounds of the endings come from `tools/sounds/build.py` in the same way; it needs the path of an ffmpeg.
- **Tests state behaviour.** One engine seam, injected `Clock` and randomness, no sleeping, no Minecraft in unit tests. Name a test for the behaviour (`lateArrivalGetsLessTime`), assert one outcome, and build fixtures inline so the test reads on its own. A bug fix starts with a failing test.
- **A game test is decided by its rule, never by luck.** Fix what is random (the attack a Boss picks, the spot, the wandering of a monster) or wait for the state instead of a tick count; keep other tests' monsters away from the mock Crawler. A new or repaired game test passes 20 runs in a row before it is merged. A red run is a finding: name the test and repair its cause, never just start it again.
- **Logging goes through the logger.** `LogUtils.getLogger()`; no `System.out` or `printStackTrace`.

## Checks

Run `./gradlew check` (also part of `./gradlew build` and the pre-commit hook). The mechanical rules are enforced there.

- No comments in Java or `*.gradle` files: Checkstyle `TodoComment` plus `checkGradleComments` (ADR 0003). Reasons that must last go into an ADR.
- Unused imports: Checkstyle `UnusedImports`. Config in `config/checkstyle/checkstyle.xml`.
- Whatever the engine changes during a **Crawl** is saved: `CompleteSaveTest` names each field that no snapshot holds and says what to do (ADR 0021).
- Engine stays Minecraft-free, adapters keep to the allowlist, no console output: `ArchitectureTest` (ArchUnit).
- Map geometry stays in the engine: adapters do not construct `MapRect`, with a shrinking baseline in `ArchitectureTest`.
- No string constant declared twice, mod id and Host prefix defined once: `ConstantsTest`.
- Game tests: `./gradlew runGameTestServer` runs every static `@CrawlGameTest` method under `src/gametest` on a headless server, needs no EULA, and fails when one fails. Its world and log live in `build/gametest`, apart from the smoke run, so both may run at once. Add a test class and nothing else: methods are found by annotation. Use `ownCrawl = true` whenever the test changes the Crawl (`crawl apocalypse`, a death), and a class in package `dev.crawlmode.adapter` when it must reach a package-private adapter. See ADR 0009.
- Faster: `runGameTestPart1`, `runGameTestPart2` and `runGameTestPart3` each run a third of the game tests in a folder of their own, so three Gradle calls can run side by side, as CI does. Together they run every test once. Each server may use 2 GB of heap: without a limit Java takes up to a quarter of the memory per server, and several at once filled a 32 GB machine.
- Balance table: `JAVA_TOOL_OPTIONS=-Dcrawlmode.balance.rounds=3 ./gradlew runGameTestServer`, then `grep '\[Balance\]' build/gametest/logs/latest.log`: a sparring Crawler against every monster, room and Boss, with time to kill, damage taken and its sources. Run it before and after changing health or damage; add `-Dcrawlmode.balance.floor=4` for one Floor alone, or `-Dcrawlmode.difficulty=brutal` for another Difficulty (the limits of the test are those of `NORMAL`).
- Smoke run: `./gradlew smokeTest` boots the dedicated server, runs `crawl apocalypse now`, and checks `build/smoke/server.log`, including a `Safe Room Doors reached the engine` line with a door count above 0. Server start resolves every item, entity type and enchantment id in the loot, Faction, Boss and Safe Room data and every block in the Safe Room template, so a bad id fails the smoke run. It puts a damaged saved Crawl into the world first, expects the server to set it aside and to leave a whole one, and deletes both at the end. It needs the EULA accepted once in `run/eula.txt`; in a git worktree it copies that file from the main checkout only if the main checkout already accepted. It seeds an empty `run/server.properties`, because a fresh `run/` logs a first-boot error that the log check would reject.
- Agents run all of the above through `tools/agents/` (memory limit; `checks.sh` is the full set): see `docs/agents/working.md`.
- Enable the hook once per clone: `git config core.hooksPath .githooks`.
- Gradle itself needs any JDK 17 or newer on `PATH` or `JAVA_HOME`; it provisions Java 25 through the foojay toolchain resolver. Never export `JAVA_HOME` to a JDK 25 by hand.

## Sources

- JEP 513, Flexible Constructor Bodies (final in Java 25): https://openjdk.org/jeps/513
- Java language updates, pattern matching for switch and record patterns: https://docs.oracle.com/en/java/javase/21/language/pattern-matching.html
- `Optional` API note, intended for return types: https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Optional.html
- NeoForge docs, sides (logical sides, static state, server separation): https://docs.neoforged.net/docs/concepts/sides
- NeoForge docs, events (mod bus versus game bus): https://docs.neoforged.net/docs/concepts/events
- NeoForge docs, registries (`DeferredRegister`, datapack registries): https://docs.neoforged.net/docs/concepts/registries
- JUnit 5 user guide, writing tests: https://docs.junit.org/current/user-guide/
