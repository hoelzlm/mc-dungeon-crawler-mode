# Playing with friends

This guide is for one person who has never run a Minecraft server (the **host**) and up to nine friends. The host runs a *dedicated server*: a separate program without graphics that holds the world. Everybody, the host too, joins it with their normal game.

The commands below were tried on Linux. The Windows and macOS variants follow the usual NeoForge and Minecraft layout but were not tried.

## What everybody needs

Exactly the same versions, or the server turns the player away or things go wrong:

| What | Version | Host's server | Every player |
| --- | --- | --- | --- |
| Minecraft Java Edition (bought, with a Microsoft account) | **26.3** | downloaded by the installer | yes |
| NeoForge | **26.3.0.118** | yes | yes |
| The mod | **`floorfall-3.2.0.jar`**, the very same file for all | in the server's `mods` folder | in their own `mods` folder |
| Java | **25** | yes, install it | comes with the Minecraft launcher |

Nothing else is needed: no other mods, no resource pack.

The host gets the jar from the project's *Releases* page on GitHub if it is offered there, or else by [building it](../README.md#build-from-source) (it lands in `build/libs`), and sends that one file to the friends.

### Each player (the host too)

1. Download the NeoForge installer for 26.3.0.118 from [neoforged.net](https://neoforged.net/), run it and choose *Install client*. The installer is a `.jar` file and needs Java to open: if nothing happens when you double-click it, install Java 25 (see the host's step 1) and try again.
2. Start the *NeoForge* profile once in the Minecraft launcher, then quit.
3. Put `floorfall-3.2.0.jar` into the `mods` folder of your Minecraft folder. Remove any older jar of this mod (up to 3.0.0 it was called `crawlmode-...jar`). If there is no `mods` folder, create it.
   - Windows: `%APPDATA%\.minecraft\mods` (press Windows+R, paste it, press Enter)
   - macOS: `~/Library/Application Support/minecraft/mods`
   - Linux: `~/.minecraft/mods`
4. Start the *NeoForge* profile again. In the title screen choose *Multiplayer* and add the server ([how](#how-friends-reach-your-server)).

## Set up the server (host)

1. Install **Java 25** (for example from [adoptium.net](https://adoptium.net/)). `java -version` in a terminal must say 25.
2. Make a new, empty folder, for example `crawl-server`, and put the NeoForge installer into it.
3. Open a terminal in that folder (Windows: click into the address bar of the folder window, type `cmd`, press Enter; macOS: right-click the folder, *New Terminal at Folder*; Linux: right-click, *Open in Terminal*) and run:

   ```sh
   java -jar neoforge-26.3.0.118-installer.jar --installServer
   ```

4. Create a folder `mods` there and put `floorfall-3.2.0.jar` into it.
5. Start it once: `./run.sh nogui` (Windows: `run.bat nogui`). It stops again at once and creates `eula.txt`. Read the [Minecraft EULA](https://aka.ms/MinecraftEULA). Only if you accept it, change `eula=false` to `eula=true` in that file (any text editor, for example Notepad). This is your agreement, so nobody and no script should do it for you.
6. Start it again. When it prints `Done (...)! For help, type "help"`, it runs. The window is the server's **console**: you type commands there, without a `/`.
7. Type `stop`, press Enter, and change the settings below.
8. Start it again as in step 6 and [let yourself and your friends in](#who-may-join-and-operators). Nobody can join before that.

On Linux the console may show one long `ERROR ... Appender DebugFile ... kqueue` message at the first start. It concerns a log file and the server runs normally.

### Memory

Open `user_jvm_args.txt` in the server folder and add a line:

```
-Xmx4G
```

That lets the server use up to 4 GB. It is a sensible start for ten players, but nobody has measured this mod with ten yet. If the server lags badly or stops with `OutOfMemoryError`, use `-Xmx6G`. Leave a few GB free for the computer itself, more if the host also plays on it (the game wants another 3 to 4 GB).

### `server.properties`

Edit these lines in `server.properties` while the server is stopped. Leave the others as they are.

| Line | Why |
| --- | --- |
| `online-mode=true` | Already the default. Mojang checks that everybody is who they say they are. **Keep it.** Without it anybody who reaches the server can use any name, also yours, and you are an operator. Switching it later also makes every player a new person who has lost their Crawler. |
| `white-list=true` | Already the default. Only players on your list get in. |
| `enforce-whitelist=true` | Taking somebody off the list also throws them out. |
| `difficulty=normal` | The default is `easy`. This counts on top of the Crawl's own difficulty. **Never `peaceful`**: it removes the monsters. |
| `max-players=10` | The default is 20. A Party holds ten. |
| `view-distance=8` | How far players see, in chunks (default 10). Lower means less memory and less to send over your connection. |
| `simulation-distance=6` | How far from players things move and happen (default 10). Ten people in different places are a lot of work, this lowers it. |
| `allow-flight=true` | Minecraft throws out players who seem to hover, as a guard against cheats. The mod throws Crawlers into the air (springy leaves, some weapon tricks). These jumps are short, but with lag you do not want a friend thrown out for it, and your whitelist already keeps strangers away. |
| `spawn-protection=0` | Otherwise only operators can build near the world's starting point. |
| `pause-when-empty-seconds=60` | Already the default. After a minute without players the server stands still: the countdown to the Apocalypse and the Floor Timer do not run while nobody is on. Keep it above 0. |

**PvP** is not in this file. It is a rule of the world: type `gamerule pvp false` in the console if friends should not hit each other in the days *before* the Apocalypse. After the Apocalypse the mod stops all harm between players by itself, whatever this rule says.

### The Crawl's own settings

Once the server has run (step 6 above, with the EULA accepted) the folder `config` holds `crawlmode-settings.toml`. Edit it while the server is stopped.

- `daysUntilApocalypse = 3.0` starts the Crawl by itself after three Minecraft days, one hour with players online. If your friends arrive at different times, set it to `100.0` and start the Crawl yourself (below).
- `vermin` sets how many weak monsters roam between the Factions. A group meets more of them than one alone, but not as many times more as it has people: ten together meet a little over three times as many, and share the experience. Set it to `FEW` if a full server struggles, to `MANY` if your friends are bored in the corridors.
- `floorTimerMinutes`, `elimination` and `difficulty` are explained in the [README](../README.md#settings). Decide them before the Apocalypse. With `elimination = "PERMANENT"`, the default, a dead friend can only watch.

### Who may join, and operators

In the console, once the server runs (use the exact Minecraft names, the account must exist):

```
whitelist add FriendName
whitelist list
whitelist remove FriendName
```

Add yourself too. If you want to use commands from inside the game, make yourself an operator:

```
op YourName
```

An operator can do anything on the server, so give it to nobody you would not give your computer's keyboard. `deop YourName` takes it back. Forming Parties needs no operator.

### A start script

On Linux and macOS this makes a copy of the world before every start (on Windows, copy the `world` folder by hand now and then). Save it next to `run.sh` as `start.sh`, make it runnable with `chmod +x start.sh`, then start the server with `./start.sh`:

```sh
#!/bin/sh
cd "$(dirname "$0")" || exit 1
if [ -d world ]; then
  mkdir -p backups
  cp -r world "backups/world-$(date +%Y-%m-%d-%H%M%S)"
fi
./run.sh nogui
```

Delete old copies in `backups` now and then.

## How friends reach your server

The server listens on port **25565**. In *Multiplayer* choose *Add Server* (or *Direct Connection*) and type the host's address. The host leaves `server-ip=` empty.

### Same home network

Friends type the host's local address, something like `192.168.1.20`. Find it with `hostname -I` (Linux), `ipconfig` (Windows, the *IPv4 Address* line) or `ipconfig getifaddr en0` (macOS). The host's own game uses `localhost`. If the others cannot connect, the host's firewall probably blocks Java: allow it for private networks.

### Over the internet: a private network (recommended)

Use a VPN that puts your computers into one private network, such as [Tailscale](https://tailscale.com/) or [ZeroTier](https://www.zerotier.com/). The host and every friend install it, the host invites them or shares the server's machine with them, and friends type the host's address **inside that network**. Nothing on your router is opened, and only the people you invited can reach the server at all.

### Over the internet: port forwarding

Only if a private network is not possible. In your router, forward **TCP port 25565** to the host's local address. Friends type your public address. Know what you are doing:

- Your computer can be reached by **everyone on the internet**, and scanners find open Minecraft servers within hours. Keep `online-mode=true` and `white-list=true`, always.
- Your public address tells friends, and anyone they pass it on to, roughly where you are.
- Keep Java and NeoForge up to date, and close the port again when you are done playing.
- With some providers it does not work at all, because you share a public address. Then use a private network.

## Form Parties and start the Crawl

Before the Apocalypse you are in an ordinary survival world. This is the time to form **Parties**, up to ten people each, as many as you like.

The easy way is the **Party screen**: press **J**. There you create a Party, invite the players listed, say that you are ready and see the ranking. Who is invited presses **Y** to join, or clicks *[Join]* in the chat. Both keys can be changed under *Options, Controls*.

Everything also works as commands, typed in the game's chat; they need no operator:

| Command | What it does |
| --- | --- |
| `/party create` or `/party create The Moles` | Founds a Party (names: 3 to 24 letters and digits, with spaces, hyphens or apostrophes) |
| `/party invite Name` | Invites a player who is online. They click the answer in their chat, or type `/party accept` (`/party decline`) |
| `/party list` | Shows who is in your Party, and invitations waiting for you |
| `/party leave` | Leaves your Party |
| `/party name New Name`, `/party kick Name`, `/party lead Name` | For the leader: rename, remove a member, hand over |
| `/p hello` | Says something to your Party only |
| `/party ready`, `/party unready` | See below |

Whoever joins the server for the first time during a Crawl still gets in: on the current Floor, or on the next one when the current Floor closes within ten minutes. When that is the last Floor, they stay in the overworld and wait for the next Crawl.

Once the Apocalypse has started, you can only invite somebody who stands within 16 blocks. A friend who was in a Party already stays in it, also if they are offline.

Start the Crawl in one of three ways:

1. **Everybody types `/party ready`.** When *every* player on the server has done it, also those without a Party, a countdown of 10 seconds runs and the Apocalypse comes. `/party unready` stops it. This needs no operator, but at least two players: whoever is on alone cannot start the Crawl for everybody this way.
2. An operator types `crawl apocalypse` in the console, or `/crawl apocalypse` in the game. The ground opens and it starts six seconds later; `crawl apocalypse now` does not wait.
3. Wait: after `daysUntilApocalypse` it comes by itself.

Wait until everybody who should play is on. What you carry at that moment goes with you.

## What a Party shares

Every living member on the same Floor within 48 blocks of a kill gets its full experience, and after a Boss an own Loot Box, the revealed area and the Boss achievements. The Trophy goes to whoever struck last. The hint at a Stairwell and the news of an opened gate go to the whole Party wherever it is on the Floor, and to whoever else struck the Boss in its last 15 seconds; other Parties only hear who took it, but may use the gate. Coins are multiplied by the members near (at most three times) and split between them. What one member discovers appears on the others' Floor Map, and members are marked on it in green at any distance. Kill achievements, Audience, Callings, Spells and pets stay your own.

## Visiting a Safe Room

Open a Safe Room Door while a member of your Party is in their room through that same Door, and you are asked whose room you want. As a visitor you can use the buffet and the traders and open your own Loot Boxes; chests and pantry stay the owner's, and you cannot build or break. The visit ends when you walk out, when the owner is no longer in the room or when you are no longer one Party, and you stand at the Door you came in by.

## A larger Crawl, and your rivals

How many are there at the Apocalypse decides the size of the Crawl for good: the rooms hold more monsters (three alone, six for ten). The experience of a kill is shared out so that everybody can reach the usual Level of a Floor: a full Party gets less per kill, somebody alone more. A Boss takes less from each blow the more of you are striking it. Somebody who joins later changes none of this.

`/crawl ranks` lists Parties and Crawlers by points; the Party screen (key J) shows the same under **Ranking**. The Host now and then tells of what the others have done.

## Stop, and go on another day

Type `stop` in the console and wait until the program ends. **Do not just close the window.** Next time, start the server the same way. The Crawl goes on where it was: Parties, Floor, time left, Levels, Spells and Safe Room chests. Players stand at their Party's arrival on their Floor again; blocks placed on a Floor and items lying there are gone.

Friends may come and go in between. A lost connection is only noticed after about half a minute, and until then that Crawler stands in the dungeon and can be hurt. Whoever leaves or loses the connection while the server keeps running comes back where they left, as healthy as they were; only when that place is gone, or others are fighting a Boss there, they come back at their Party's arrival. While at least one player is on, the Floor Timer runs for everybody, also for those who are away, and a Floor that collapses takes them too. So stop the evening together, or leave before the timer is low. While nobody is on, it waits.

A Crawl that is over can be followed by a new one: `crawl apocalypse`.

### Update the mod

A running Crawl goes on only with the version it began with. Finish it before you update; with another version the world and what you carry stay, but a new Crawl begins and the old save is set aside. Stop the server, copy the `world` folder, then replace the jar on the server and at every player.

### End a Crawl early and start again

An operator can call off a running Crawl, for example when it started by accident or everybody left in it is offline. Type `crawl end` in the console (`/crawl end` in the game) and, within ten seconds, the same again. The Host tells everybody, all stand in the overworld again with what they carry, and a new countdown begins. Floors, Levels, Spells and Safe Rooms **with everything in their chests** are gone; Parties stay. Start the next Crawl with `crawl apocalypse` or by getting ready.

To only shorten the wait, `crawlgame skip 0` lets the current Floor collapse at once. It takes everybody on it, also those who are away, and works as well when all who are online have fallen.

## If something goes wrong

| What you see | What to do |
| --- | --- |
| `You are not white-listed on this server!` | `whitelist add TheirName` in the console, with the exact name |
| `That player does not exist` | The name is misspelt. Ask for the Minecraft name, not the account's e-mail or nickname |
| A friend cannot connect at all | Is the server still running and showing `Done`? Right address? Same network or VPN? Firewall? |
| A message about missing or mismatched mods or versions | Compare the table at the top: same Minecraft, same NeoForge, the very same jar |
| `Failed to verify username` or `Invalid session` | That player restarts launcher and game. Do not turn `online-mode` off |
| The server stops itself, `A single server tick took 60 seconds` | The computer was overloaded or out of memory. Close other programs and start again; the Crawl goes on from the last save |
| The server does not start, `UnsupportedClassVersionError` | It runs with an old Java. Install Java 25 |
| It says the port is in use | Another server still runs. Stop it |
| Lag | Lower `view-distance` to 6, give more memory, close other programs on the host |
| The Crawl is broken or lost | Stop the server, rename `world`, copy the newest folder from `backups` to `world` |
| Anything else | `logs/latest.log` in the server folder says what happened. Send it along when you report a problem |

## For developers: a local test server with two more clients

This is for trying the mod alone on one computer, not for friends. The server runs without accounts, so it is bound to `127.0.0.1` and refuses to start if that line is changed. It uses the EULA acceptance already in `run/eula.txt` (see [CODING_STANDARDS.md](../CODING_STANDARDS.md)). Each in its own terminal:

```sh
./gradlew runLocalServer
./gradlew runClient2
./gradlew runClient3
```

The clients are called `Bea` and `Cy` and join the server by themselves. Server and clients use up to 2 GB of memory each and keep their files in `run/local-server`, `run/client2` and `run/client3`. The whitelist is off there.
