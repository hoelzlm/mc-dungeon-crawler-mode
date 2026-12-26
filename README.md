# Floorfall: A Dungeon Crawler

A Minecraft mod that ends the world and puts what is left of it on television.

For a few days you play normal survival. Then the Apocalypse comes, every player is dropped into a dungeon of nine Floors, and a cheerful Host comments on what happens to them. Find a Stairwell before the Floor collapses, go down, and leave the last Floor alive. It works alone and with friends: form Parties of up to ten, and go down as rivals or together.

This mod is made with the help of AI (Anthropic's Claude): code, textures, texts and documentation.

> **Unofficial fan work.** This mod is inspired by the book series *Dungeon Crawler Carl*. It is not affiliated with, endorsed by or connected to its author or publisher. All names, characters and texts in the mod are its own, and nothing is quoted from the books. It is also not an official Minecraft product, and is neither approved by nor associated with Mojang or Microsoft.

## Screenshots

| | |
| --- | --- |
| ![A street with market stalls](docs/images/arrival.jpg) Arriving on a Floor, with a trader's stall | ![A crab made of a shop till](docs/images/fight.jpg) A fight among the monsters of one Faction |
| ![A Boss made of fireworks and kegs](docs/images/boss.jpg) A Boss, with its warning and the Host | ![An axe rising out of an open box](docs/images/loot-box.jpg) Opening a Loot Box |
| ![A warm room with beds, shelves and lanterns](docs/images/safe-room.jpg) Your Safe Room | ![A wheel of Spell icons](docs/images/spells.jpg) Choosing a Spell |
| ![A monster in a burning theatre](docs/images/finale.jpg) Deep down, it gets warm | |

## Install

You need Minecraft **26.3**, NeoForge **26.3.0.118** or newer for 26.3, and the mod's jar, `floorfall-3.1.0.jar`. If you were not given a jar, [build it](#build-from-source). The mod has to be on the server **and** on every player's game.

Playing with friends? [docs/multiplayer.md](docs/multiplayer.md) goes through the server, the settings, how friends reach you and Parties, step by step.

### For a player

1. Download the NeoForge installer for 26.3 from [neoforged.net](https://neoforged.net/), run it and choose *Install client*. The installer needs Java. The game itself brings its own Java 25 with the Minecraft launcher.
2. Start the *NeoForge* profile once in the launcher, then quit.
3. Put the jar into the `mods` folder of your Minecraft folder: `%APPDATA%\.minecraft\mods` on Windows, `~/Library/Application Support/minecraft/mods` on macOS, `~/.minecraft/mods` on Linux. Remove an older jar of this mod.
4. Start the *NeoForge* profile again and create a **new** survival world. The Crawl is final by default, so do not take a world you love.

### For a server

1. Install **Java 25**.
2. Run the NeoForge installer in an empty folder: `java -jar neoforge-26.3.0.118-installer.jar --installServer`
3. Put the jar into the `mods` folder there. Create it if it is missing.
4. Start the server with `./run.sh` (Windows: `run.bat`). The first start stops and asks you to read the [Minecraft EULA](https://aka.ms/MinecraftEULA). If you accept it, set `eula=true` in `eula.txt` and start again.
5. Every player installs the mod as above and joins.

### Coming from an older version

A Crawl that was started with 1.0.0 or 2.0.0 **does not continue**. The world loads, the log says why, the old save is kept aside, and a new countdown begins. A settings file that 1.0.0 wrote is kept as it is, so it still gives every Floor 90 minutes. The default is now 45: change `floorTimerMinutes`, or delete the file.

## How to start a Crawl

Create a world or start a server, and play. After three Minecraft days, one hour of play, the Apocalypse comes by itself. What you carry then goes with you. If you do not want to wait, an operator (or anyone in a world with cheats) types `/crawl apocalypse`: six seconds later the ground opens. All of that is only seen and heard, your world above stays as it was.

## How to play

- **The Floor.** You arrive on Floor 1 with a *Contestant's Handbook*. It explains every key, item and rule, with your own keys and the settings of this Crawl. Read it.
- **The Floor Timer.** The red bar at the top shows how long the Floor lasts. Stairwells stay sealed until the last 10 minutes. Whoever is still on the Floor at zero is out.
- **Finding a way down.** A Stairwell is a flight of stairs down to a closed gate with a sign over it. The sign counts down, then says GO DOWN. The Floor Map draws itself where you walk, but it does not mark Stairwells. Some items hint at them, and so does a beaten Boss.
- **Bosses.** Every Faction has one, three to a Floor, 27 in all. A Boss waits in its own room, fights in phases and shows each attack before it lands: get off the marks on the ground. Every Boss has one big trick of its own, which hurts badly if you stand in it. Beating a Boss gives a fine Loot Box, finer the deeper you are, and opens a gate. Alone and with the gear of its Floor, plan one to two minutes and bring potions.
- **Levels and Stats.** Kills, descents and Achievements give experience. Each Level gives points for the five Stats (Might, Agility, Vigor, Wits, Presence) on the Character Sheet.
- **Winning.** Take a Stairwell on Floor 9, the last one. You go home with what you carry and what is in your Safe Room chests.
- **Dying.** By default you are out and watch the others. Alone, you can choose a fresh Crawl in the chat.

### Parties

Before the Apocalypse, up to ten players can form a **Party**, and there may be any number of Parties. Press `J` for the Party screen (create, invite, say you are ready, ranking); `Y` accepts an invitation. When every player on a server (at least two) is ready, the Apocalypse comes after a short countdown.

- Each Party arrives in its own part of the Floor.
- A Party shares the experience, coins, Boss boxes and Floor Map of its members nearby, and can visit each other's Safe Rooms.
- After the Apocalypse no player can hurt another, mate or rival.
- The more players, the fuller the rooms; a Boss takes less from each blow the more of you strike it.

The details are in [docs/multiplayer.md](docs/multiplayer.md#form-parties-and-start-the-crawl).

### The nine Floors

| Floor | Name | What waits there |
| --- | --- | --- |
| 1 | The Marble Halls | Goblins, brass machines and llamas with a grudge |
| 2 | The Works | Grubs, riders on dingoes and wasps made of rust |
| 3 | The Ruined Village | Ghosts, beasts and a cult among the last houses |
| 4 | The Night Line | A railway where the trains keep their timetable |
| 5 | The Drowned Arcade | A shopping arcade under water, still open for business |
| 6 | The Hothouse | A glasshouse where the plants are hungry |
| 7 | Cold Storage | A warehouse where standing still is a bad idea |
| 8 | The Backlot | A film studio where little is what it looks like |
| 9 | The Finale | The last show of the season |

### Safe Rooms

Look for a little house front with a striped awning. It leads to a room of your own, which members of your Party may visit. Nothing can hurt you there, but the Floor Timer goes on. Your chests keep things from Floor to Floor, the pot serves food, a guide gives advice and a trader takes your Crawl Coins. More traders wait in the villages.

### Loot Boxes

Achievements (there are 86), Bosses and Sponsors pay in boxes: copper, silver, gold, radiant, and far below midnight and jackpot. Open them in your Safe Room. Anywhere else they burst and the prize is gone.

### Spells

36 Spells, learnt from Spell Tomes. Casting takes Mana, which refills by itself, and then the Spell cools down. A Spell you use often rises in rank. Hold the next Spell key to pick from a wheel.

### Callings

On Floor 3 you choose one of three Callings, offered for how you have played so far. A Calling changes your Stats, gives you a Passive that works by itself, and a Spell or an item to start with. Nothing can touch you while you choose, but after a minute the Host chooses for you. There are 30 of them, and on Floor 6 yours grows: you choose one of two improvements.

### Weapons and other things

- **40 named weapons.** Swing them as usual, or use them for their trick, which then cools down.
- **15 things that burst.** Throw them. They hurt monsters and you, and spare other Crawlers.
- **8 potions, 12 Trinkets** (you wear one) and **5 armour sets** that do something when complete.
- **An Audience.** Daring and silly deeds win Viewers, and enough of them make a Sponsor drop you a crate.
- **A pet.** Better boxes may hold an egg.

## Saving

You do not have to finish in one sitting. A restart of the server, or leaving a single-player world, stops the Crawl, and the next start goes on where it was: your Floor, the time left, your Level, Spells and Safe Room chests. You stand at the arrival of your Floor again. Dead monsters and Bosses stay dead, but blocks you placed on a Floor and items lying there are gone. While nobody plays, the Floor Timer waits.

## Keys

| Key | What it does |
| --- | --- |
| `J` | Party screen and ranking |
| `Y` | Accept a Party invitation |
| `M` (hold) | Big Floor Map |
| `Z` | Zoom the Floor Map |
| `K` | Character Sheet |
| `R` | Cast the chosen Spell |
| `V` / `B` | Next / previous Spell |
| `H` | Choose your Calling on Floor 3 and its improvement on Floor 6, later read what it does |

Change them under *Options > Controls > Key Binds*. Everything else (opening, throwing, talking, reading) is the normal use button.

## Commands

| Command | What it does | Who may use it |
| --- | --- | --- |
| `/party create [name]`, `invite`, `accept`, `decline`, `leave`, `list`, `ready`, `unready` | Your Party; the leader also has `name`, `kick` and `lead` | Everybody |
| `/p <words>` | Says something to your Party only | Everybody |
| `/crawl ranks` | Lists Parties and Crawlers by points | Everybody |
| `/crawl apocalypse` | Starts the Crawl in six seconds; after one is over, begins a new one from a clean world. `/crawl apocalypse now` does not wait | Operators (level 2), or a world with cheats |
| `/crawl spawn <faction> <rank>` | Spawns one monster, for example `/crawl spawn marble_goblins grunt` (ranks: `grunt`, `elite`, `shaman`), or one of the Vermin: `/crawl spawn vermin dust_bunny` | Operators |
| `/crawl calling <id>` | Gives you a Calling, for example `/crawl calling party_popper` (ids: `data/crawlmode/calling/callings.txt`) | Operators, for themselves |
| `/crawl floor <number>` | Takes you straight to a Floor, at the Level usual there and, if nobody stays behind above, with a fresh Floor Timer. Starts no Crawl by itself | Operators, for themselves |
| `/crawl end` | Ends the running Crawl for everybody and begins a new countdown; type it twice within ten seconds | Operators |
| `/crawlgame skip [minutes]` | Sets the time left on the Floor Timer. Without a number: 10 minutes, when the Stairwells open | Operators |
| `/stairwell` | Takes you down as if you stood in a Stairwell. Sealed Stairwells stay sealed | Operators, for themselves |
| `/crawlgame fresh` | Starts a fresh Crawl | An eliminated player in single-player |
| `/crawlgame leave` | Leaves the Crawl for good | An eliminated player in single-player |

The last two are what the buttons in the chat do.

## Settings

The files appear in the `config` folder after the first start. The rules of the Crawl are in `crawlmode-settings.toml`. They count on the server (or for the world you play alone) and are read when it starts.

| Setting | Default | What it does | System property |
| --- | --- | --- | --- |
| `daysUntilApocalypse` | `3` | Minecraft days (20 minutes each) until the Crawl starts, 0 to 1000 | `crawlmode.apocalypseDelayDays` |
| `floorTimerMinutes` | `45` | How long a Floor lasts, 0.1 to 1440 | `crawlmode.floorTimerMinutes` |
| `elimination` | `PERMANENT` | `PERMANENT`: a death is final. `RESPAWN`: you return to the start of the Floor. A collapsing Floor is final either way | `crawlmode.elimination` |
| `difficulty` | `NORMAL` | How tough the monsters and Bosses are, see below | `crawlmode.difficulty` |
| `vermin` | `NORMAL` | How many weak monsters roam the Floors between the Factions: `NONE`, `FEW`, `NORMAL` or `MANY` | `crawlmode.vermin` |

| Difficulty | Monster health | Monster damage |
| --- | --- | --- |
| `EASY` | 75% | 60% |
| `NORMAL` | 100% | 100% |
| `HARD` | 130% | 120% |
| `BRUTAL` | 160% | 140% |

Minecraft's own difficulty counts on top of this one. A system property, given to Java as `-Dcrawlmode.difficulty=hard`, wins over the file.

The Floor Map has settings of its own: `crawlmode-local.toml` for how far it reveals the Floor and shows dots, `crawlmode-client.toml` for its corner of the screen and its size.

The end of the world and the last minute of a Floor shake the view. `shake` in `crawlmode-ending-client.toml` sets how strongly, from `0` (still) to `100` (default). Each player sets it for themselves. Minecraft's accessibility settings count too: Distortion Effects weakens the shaking, and Hide Lightning Flashes stops the flashes and the flickering.

## Build from source

You need git and any JDK from 17 on. Gradle fetches Java 25 itself.

```sh
git clone https://github.com/hoelzlm/floorfall.git
cd floorfall
./gradlew build
```

The jar is then in `build/libs`. `./gradlew runClient` starts the game with the mod, and `./gradlew runGameTestServer` runs the tests inside the game.

To work on the mod, read [CODING_STANDARDS.md](CODING_STANDARDS.md), the words we use in [GLOSSARY.md](GLOSSARY.md) and the decisions in [docs/adr](docs/adr).

## License

[MIT](LICENSE)
