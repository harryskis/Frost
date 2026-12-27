# Frost

**A Fabric mod for Hypixel SkyBlock dungeons**: dungeon maps, run tracking, alerts, Croesus tools and quality-of-life fixes, all set up from one in-game menu.

![Minecraft 26.3](https://img.shields.io/badge/Minecraft-26.3-3c8527)
![Fabric](https://img.shields.io/badge/Loader-Fabric-dbd0b4)
![Java 25](https://img.shields.io/badge/Java-25-e76f00)
[![Latest release](https://img.shields.io/github/v/release/harryskis/Frost?include_prereleases&label=latest)](https://github.com/harryskis/Frost/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue)](LICENSE)

> Frost is in active development. If something looks wrong, report it with your `logs/latest.log` (see [Contact](#contact)).

---

## Contents

- [Installation](#installation)
- [Getting around](#getting-around)
- [Features](#features)
  - [Dungeon Map](#dungeon-map)
  - [Run tracking](#run-tracking)
  - [Alerts and timers](#alerts-and-timers)
  - [In the run](#in-the-run)
  - [Party](#party)
  - [Croesus](#croesus)
  - [Quality of life](#quality-of-life)
  - [Spotify](#spotify)
  - [Auto Update](#auto-update)
  - [Custom FOV](#custom-fov)
- [Use at your own risk](#use-at-your-own-risk)
- [Commands](#commands)
- [Building from source](#building-from-source)
- [Credits](#credits) · [License](#license) · [Contact](#contact)

---

## Installation

1. Install [Fabric Loader](https://fabricmc.net/use/) for **Minecraft 26.3**, running on **Java 25** or newer.
2. Add [Fabric API](https://modrinth.com/mod/fabric-api) and [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) to your `mods` folder.
3. Download the latest `frost-<version>.jar` from [Releases](https://github.com/harryskis/Frost/releases) and drop it in `mods`. Delete any older Frost jar first.
4. **Hypixel API key** (needed for secrets tracking and `/frost pb`): get one at [developer.hypixel.net](https://developer.hypixel.net), then run `/frost apikey <key>` or use `/frost` → Misc → Hypixel API. Keys expire every few days. If secrets stop showing up, make a new one.

Optional: [Odin](https://github.com/odtheking/Odin) 0.4.0+ for [Aim Assist](#in-the-run).

## Getting around

Everything lives in the **`/frost`** menu:

- **Left-click** a feature to turn it on or off.
- **Right-click** it to open its settings underneath.
- Drag the columns (Visual, Gameplay, QoL, Chat, Misc) anywhere. Right-click a column's header to collapse it.
- A red **⚠** after a name means it's against Hypixel's rules, and you can be banned for using it. Hover it to see the warning.
- The **Legit / Cheat** switch under "by Bdlt" picks which you see. **Legit**, the default, hides every ⚠ feature and keeps it off. **Cheat** shows them again. Each feature keeps its own on/off setting either way. In Legit, Auto Party gets its own row under Gameplay, since Map Cycle Helper is hidden.
- Click the number on any slider to type a value instead of dragging. Press Enter or click away to keep it.
- Use the **search bar** at the bottom to find a feature.

Any on-screen text Frost draws can be moved, resized and recolored from that feature's settings. To resize, hold it and scroll. Colors use a full color picker, and sounds can be chosen from every Minecraft sound with a search and preview.

---

## Features

### Dungeon Map

**Dungeon Map**: a movable map on your HUD.
- It shows opened rooms and puts party members on it as skin heads that turn with them.
- Room names turn green when a room is cleared, and secret counts appear once they're all found.
- It hides itself in boss. Bind **Show in Boss** to a key and hold it to see the map there.
- **Use NA Websocket**: with NoammAddons installed, the map also uses what its websocket shares, meaning rooms and doors other players have seen and each room's secrets found. Frost only listens on NoammAddons' own connection (with Noamm's OK) and never signs in to it itself.

<details>
<summary>Map settings</summary>

- **Map Style**: Frost's own look, or the look of NoammAddons (**NA**), **Odin** or LegitCatMod (**LCM**), with each mod's colors, borders, doors, checkmarks and heads.
- **Room Text**: **Text Size**, **NA Text** (what the NA style writes on rooms), **Limit Room Names** (shrink long names), **L Room Names** (between an L room's two side-by-side tiles or on its corner) and **Special Room Names** (hide the names of blood, fairy, entrance, miniboss or trap rooms).
- **Colors**: the **Background** (in any Map Style; it covers only as much of the map as the dungeon takes up, so smaller floors get a smaller box), and a color for each room type: Normal, Rare, Entrance, Blood, Fairy, Miniboss, Puzzle and Trap. Each starts as the Map Style's own color. **Reset Room Colors** puts them all back. **Map Outline** sets the border around the map: **Style's Own** (Odin's black and NA's white), **Always** or **Never**, in an **Outline Color** of your choice.
- **Completed Rooms**: **Fill Completed Rooms**, its **Fill Color** and **Filled Room Types**.
- **Heads & Markers**: **Player Head Size**, the **Blood Rush Path** (a line showing the way to the blood door until it opens) and **Show Princes** (a crown on every room a prince can be in).
  - Choose **Top Left** or **Center** and set the **Crown Size**.
  - **Hide on Kill** clears the crowns once a prince dies.

</details>

**Map Info**: lines under the map, like Odin's Map Info. It's its own feature, so it works with Dungeon Map off too. **Move Map Info** (or `/ft edithud`) moves it apart from the map.
- **Secrets: x - y - z**: found (red), still needed for 300 score (yellow), and the dungeon's total (blue). A **?** after the total means only some of the dungeon's rooms are on the map so far. It goes once the tab list's percent confirms the total, or every room is on the map.
- **Score**, worked out the way NoammAddons does.
- **Bonus: M | P | xB | xC**: Mimic (floors 6 and 7), Prince, Bats (one per player who kills one) and Crypts (up to 5), green once done. Then **Deaths**.
- **Puzzles Line** (toggle): each puzzle's short name, red until done and green after. In Legit, a puzzle is ??? until it's found.
- **300 Score Portal**: lights the blood room's portal to the boss up in Frost blue the moment the run reaches 300 score, by the Map Info's score.
- **Look**: its **Background** (the map's own until you pick another), an **Outline** and its **Outline Color**, and the **Text Color** of its labels.

**Funny Map**: shows every room before it's discovered, read from the world itself and dimmed until someone opens it.
- Only rooms your client has loaded can show, so far-away rooms fill in as you get closer.
- **Toggle Funny** turns it on and off with a key.
- **Star Mobs** marks the starred mobs in your room.

**Map Cycle Helper**: helps you find a dungeon with a short blood rush, read from the world before anything's opened.
- **2 Room**, **Possible 2 Room**, **3 Room** and **Possible 3 Room** each show a big alert ("2 ROOMS", "3 ROOMS?"...) when that kind of blood rush turns up. "Possible" means the part of the dungeon that hasn't loaded yet could still make it that short.
- **Map Cycle** queues the same floor again 30 seconds after the "entered The Catacombs" message, when Hypixel lets you, and clicks the re-queue button in chat and the floor in the menu it opens. It goes over and over until one of those blood rushes turns up. It keeps checking as you walk around and load more of the map, and never leaves a run that's started, unless you're solo.
- **Announce Blood Rush** tells your party the rooms, like `Blood Rush: Hallway / Cathedral (2)`, or `Blood Rush: Red Blue / Pit / ? (Possible 3 room)` while part of it hasn't loaded.
- **Auto Party** saves your last full party from a dungeon. Press the **Party Key** to invite them all with one `/p`, or set your own **Party Command** instead; once everyone has joined, it warps the party 2 seconds later.

### Run tracking

**Contributions**: scores each player's share of the run when it ends.
- It counts which rooms each player cleared (solo or stacked) and the secrets they found.
- Each room has its own weight, so harder rooms count for more. Edit the weights with `/frost roomweights`.
- **Chat Channel** sends the score to party chat (`/pc`), all chat (`/ac`), or nowhere (blank keeps it to you).
- `/frost lastrun` prints the latest run's breakdown again.

<details>
<summary>Default room weights</summary>

Any room not listed is worth **1**. `/frost roomweights reset` restores these.

| Shape | Rooms |
| --- | --- |
| 1x2 | Bridges 2 · Crypt 4 · Gold 2 · Mage 2 · Pedestal 2 · Skull 2 |
| 1x3 | Slime 3 |
| 1x4 | Pipes 2 · Pit 4 · Waterfall 2 |
| 2x2 | Atlas 2 · Mines 2 |
| L | Altar 3 · Chambers 2 · Lava Ravine 2 · Layers 3 · Pirate 2 · Withermancer 2 |
| Misc | Blood 0 · Entrance 0 · Fairy 0 · Higher Blaze 4 · Lower Blaze 4 · Ice Fill 9 · Ice Path 4 · New Trap 2 · Quiz 5 · Teleport Maze 2 · Tic Tac Toe 5 · Water Board 6 |

</details>

**Lag Time**: after each run, a chat line tells you how much time the server lost to lag and how long the run really took.
- Example: `Time lost to lag: 5.0s (Real Time 1m 13.3s)`.
- The real time is Hypixel's run time minus the lag.
- The line is green under 1s of lag, yellow under 5s, and red above that.

**Room PB**: times how long you take to get every secret in a room, from your first secret to your last, so clearing mobs or leaving and coming back first doesn't count.
- When you finish a room, chat shows your time and your PB, or `NEW PB!` when you beat it. See any room's PB with `/ft rpb <room>`.
- Rooms with one secret aren't timed, and a room a teammate was in as a secret was found isn't counted, since the secret may not have been yours.

### Alerts and timers

**Key Pickup**: shows "Wither Key Picked Up" or "Blood Key Picked Up" on screen, with a sound, when anyone picks up a key.
- **Only on BR Class** limits it to runs where you're Healer, Archer or Mage.

**Instaclear Detection**: shows "Instacleared" when a blood rush room is opened before its mobs spawned. That room clears at once and its key never drops.
- It can also tell your party `[Frost] <Room> Instacleared`.
- **Auto Restart on IC** queues the same floor again 30 seconds after the "entered The Catacombs" message, then clicks the re-queue button in chat and the floor in the menu it opens. If someone else leads the party, it says "!m5" (or whichever floor) in party chat instead, for their mod to queue it.

**Blood Timer**: once the blood door opens, shows how long it's been. **Tick Time** (the default) counts the server's ticks the way NoammAddons' splits do, so it slows down with lag; **Real Time** is a stopwatch from the moment blood opens.
- **Kill Alert** ("Kill Mobs!") fires once the **Kill Alert Time** (10 to 30 seconds, 20 by default) has passed and the Watcher's "Let's see how you can handle this." has shown over his head and gone again. Some runs he's slow and can't be killed at the usual time, so if the line is still over his head (or not said yet) when the time comes, the alert waits and fires the instant it goes, the timer counting on past the time meanwhile. Away from blood, where his head can't be seen, it goes by the line in chat; if the line never comes, it fires 15 seconds late rather than not at all. Then the timer disappears.
- **Return to Blood Warning** alerts you 1 to 5 seconds before the Kill Alert (**Warning Time**). It can be turned off.
- Both alerts go by the same clock as the timer, so they fire right as it reaches their time.
- **Only on Mage** limits it to runs where you're Mage.

Each alert's message, color, position, size, duration and sound can be changed, and each has a **Test** button.

### In the run

- **Aim Assist**: a light, adjustable pull toward Odin's etherwarp waypoints. It only works while you're sneaking with an Aspect of the Void, and needs Odin's Dungeon Waypoints turned on.
- **Leap Menu**: shows the Spirit Leap and Infinileap menus as a 2x2 grid of your teammates, like NoammAddons'. Click one, or press 1 to 4, to leap to them. `/ft leaporder Steve Alex` forces who goes where (see Commands).
  - **Leap Mode**: click it to cycle **Normal** (the menu as it is) > **Easy** > **Auto** > Normal. **Auto** (Cheat mode; in Legit mode it skips to Normal): the moment chat says someone opened a wither door, uses the Spirit Leap or Infinileap in your hotbar and leaps to them, then goes back to what you were holding.
  - **Fix Class Bug** (off by default): Frost remembers everyone's class for your party, so when Hypixel swaps classes around before a run, nobody moves. A class only changes when that player picks a new one ("Steve selected the Mage Class!"). When someone leaves, whoever joins next takes their class. Off, it goes by the tab list's classes like a normal leap menu.
  - **Leap Order**: A-Z Class (the default), A-Z Name, Odin Sorting or No Sorting. Also **Menu Scale**, **Leap Keybinds** and **Announce Leap**.
  - `/ft classes` lists the classes it remembers. `/ft class <name> <class>` fixes one, and `/ft class reset` forgets them all.
  - **Easy** mode (its **Doorman** dropdown, which only shows in Easy mode, picks the class): while you're Mage or Archer, puts the **Doorman** (a class picked from a list, Healer by default) right in the middle of the menu, under your cursor as it opens, so leaping to them takes no mouse movement. Everyone else goes two above and one below, and it goes back to the usual grid as soon as the blood key is picked up.
  - **Light Up at Door** (on by default, every Leap Mode): lights a teammate's box up (lime green by default) once they're right next to a wither door that's still shut, so you know to leap. **Light Up Color** sets the color.
  - **Leap Fix** (Cheat mode): after a spirit leap, turns you to face where the player you leaped to was looking. Port of RSM's Rotate Fix. It works from Hypixel's own leap menu too.
- **Glass Doors**: makes the entrance door (and optionally wither doors) see-through on your screen. They still block you and open normally.
- **Star Mob ESP**: highlights starred mobs through walls, as an outline or a filled box, in your chosen color.
- **Door ESP**: highlights doors through walls. Each kind has its own dropdown, with **Show** and its own **Mode** (**Outline** or **Filled Outline**), **Outline Width**, **Outline Color** and **Fill Color**: **Wither Doors** (wither doors still shut; off by default, white; **Doors Shown** picks how many, from 1, just the one out of the room you're in, on along the route, up to 10 for all of them), **Enter Fairy Door** (the way into the fairy room, which is open from the start, just air, so the box is all that shows it; it goes once you've been in the fairy room; pink) and **Exit Fairy Door** (the wither door out of the fairy room; pink). **Only Near Fairy**, on by default, shows the fairy doors only while you're in the fairy room or the room before it.
- **M5 Auto Ult**: as Healer or Tank, uses your ultimate about 10 seconds into the M5 boss.

### Party

**Mimic**: sends "Mimic Killed!", "Prince Killed!" or "Bat Killed!" to party chat when you kill one. Other dungeon mods listen for these messages.
- Each message has its own toggle.
- The Mimic and Prince messages are sent at most once per run, and not if someone already said it.

**Puzzle Done Messages**: sends "Blaze Done!", "Tic Tac Toe Done!" or "Creeper Beams Done!" to party chat when you finish that puzzle, each with its own toggle.
- It goes out the moment the puzzle finishes: the last blaze dying, the Creeper Beams creeper starting to ignite, or your last Tic Tac Toe move once the bot can only tie. Only the solver sends it.
- Each is sent at most once per run, and not if someone already said it. After a failed puzzle is reset with an Architect's First Draft, it's sent when you finish it the second time.

**Auto Refill**: as you enter each dungeon, tops up your ender pearls (to 16) and Superboom TNT (to 64) from your sacks with Odin's `/od ep` and `/od sb`, two seconds apart. Each has its own toggle. Needs Odin installed.

**M5 Shitters**: shows players on the M5 Shitters list in red in chat, Party Finder and the tab list.
- Click a party in Party Finder, or a red name in chat, to see why they're listed.
- **Database** lets you use your own list instead: a Google Sheet, Pastebin, GitHub file, or any JSON, CSV or text file.
- `/frost shitters add | remove | reason | list | reload` manages your own additions.

**Party Finder Warn**: when someone joins through Party Finder, checks their profile and warns your party in party chat.
- Each check has its own toggle: **Murkbat Shards**, **Prince Shards** and **Folf Shards** (not maxed, with how many are missing), **Thorns / Reflection** (on any armor piece they're wearing), **Legendary Spirit Pet** (they don't own one, so their first death would cost 2 score instead of 1; an Epic one with a Tier Boost counts), **Floor Completions** (fewer than 5 completions of the normal floor your group is queued for, since a run goes slower with anyone under 5: an M5 group checks F5) and **Shitter List**.
- Everything found goes in one line, like `[Frost] Warning Bdlt for: Missing 32 Prince shards, Thorns on armor`. A listed player gets `Warning: Bdlt is on the shitter list for: <reason>`.
- The shard, armor, Spirit pet and completions checks need a Hypixel API key, and the armor check needs the player's inventory API on.
- The completions check reads the floor from the Group Builder menu, so it only runs for groups you made.

### Croesus

**Croesus**: a movable HUD showing `Unopened Chests: xx/60`, with a big red warning at 55 or more.
- **HUD Look**: the **Label** (Unopened Chests, Croesus, Chests or just the count), **HUD Scale**, **Text Color**, **Text Shadow**, a **Background** and its color, **Warn At** (how many chests turn it to the **Warning Color**) and the on-screen **Warning Alert**.

**Profit Tracker**: in the Dungeon Hub, shows what your runs' Croesus chests were worth, per floor, on the same dark rounded card as Session Info, with the floor (red for Master Mode, blue for normal) and Session or All-time in its heading.
- Each run you finish is recorded (floor, party, start and end). When you open its chests at Croesus, by hand or with Auto Croesus, Frost matches the run from its tooltip (floor, players and "Completed: 5 hours ago") and adds what was in each chest.
- Drops are colored by rarity, and ultimate enchantment books (like Legion) are pink.
- It lists every drop at live prices, then the costs (chests, **Dungeon Chest Keys** and **Kismet Feathers**), the **Profit**, **Per hour (runs)** (time inside runs), **Per hour (real)** (queueing and warping included, breaks over 5 minutes left out), and the average profit and time per run.
- Open your inventory in the hub for its controls: **Session** or **All-time**, the floor with arrows that step through every floor from F1 to M7, ↻ to reset the session (click it again to confirm), and a chevron that folds it down to just the profit. Drag a drop to move it (the order is saved; it starts with Third Master Star, Legion I, Wither Essence, Undead Essence and Shadow Fury), or click one to leave it out of the profit. Legion I is always listed, even past **Drops Shown**.
- Runs played without Frost, or before it was installed, can't be matched, so their chests aren't counted. Once you've looked through every Croesus page, runs it doesn't list as still to open stop counting as unopened.
- `/ft tracker sync <floor|all>` brings All-time up to how many times you've finished the floor, by your completions on the Hypixel API (needs an API key). Runs Frost didn't record are made up from the wiki's drop chances. Add `rng:<drop>` for what your RNG meter was set to (`rng:star`, `rng:legion`, `rng:fury`...; `rng:off` by default) and `pity` for a max Pity shard, like `/ft tracker sync m5 rng:star pity`. Only M5 so far.
- `/ft tracker reset` takes the floor showing back to 0 runs. `/ft tracker session` resets the session. Runs are kept in `config/frost-profit.json`.

**Session Info**: this session's runs at a glance, every floor together, on a dark rounded card under a heading like "Session Info · M5 · 1h 45m" with how long the session has gone on since its first run (Master Mode floors in red, normal ones in blue). The session starts with the game. Move it with `/ft edithud`.
- **Show In** picks where it shows. In the Dungeon Hub: **Always**, or only with your **Inventory** open (one or the other, or neither). In runs, any of **Always**, **Inventory** and **Bossfight**.
- With your inventory open, two buttons sit by the heading: ↻ resets the session (click it again to confirm), and ⏸/▶ pauses and resumes it. While paused, runs that end, their XP, and the time don't count. The Profit Tracker's session reset also resets this one.
- Runs completed, and how many still have chests to open.
- Average run time, and runs per hour at that pace (an hour over the average run). Profit per hour also allows about 8 seconds between runs for the next dungeon to load.
- Profit: what runs with their chests opened really made, plus your usual profit per run on that floor (the tracker's all-time figure, which `/ft tracker sync` fills in) for each run still to open. A `~` means some of it is that guess.
- XP gained, read from each run's summary: Catacombs, then each class's XP on the line under it, most first, each number in its class color (Archer orange, Berserk dark red, Healer pink, Mage aqua, Tank dark green) in 3 digits like 665k.
- Total downtime: only the gaps someone in the party typed `!dt` for, or that followed someone leaving the party (left, removed, or kicked for being offline), you leaving or being kicked, or the party being disbanded, during the run or after it, each from the run's end until the next "[MVP+] Steve entered MM The Catacombs, Floor V!" line in chat. Gaps nobody asked for, like plain requeueing, don't count.
- **Lines** turns each line on or off and moves it up or down.

**Auto Croesus**: claims your run chests for you. Stand next to Croesus, open its menu, and click **Start** on the panel beside it.
- It works from your oldest run to your newest.
- In each run it opens the most profitable chest, using live Bazaar and lowest-BIN prices.
- **Click Delay** sets the wait between clicks. **Random Delay** adds a random extra wait to each click, up to **Random Delay Max** (1-500ms).
- **Use Dungeon Chest Key** also opens the second chest when it's worth more than a key plus your **Key Profit Threshold**.
- The panel's **Kismet** toggle rerolls each run's Bedrock chest once with a Kismet Feather, unless it's already worth your **Kismet Keep Above** (5M by default). It's off every time you open the menu, so feathers aren't used by accident.
- **Ignored Drops** counts the drops you choose as worthless (handy on ironman). **Use Ignored Drops** turns that list on or off without clearing it.
  - The Spirit pet is listed twice, as Epic and Legendary, since they sell for different amounts.
- It stops with a sound and an alert on a Livid Dye, so you can open that chest yourself. It also skips runs with loot it can't price.
- Clicking **Stop** or closing the menu stops it.

### Quality of life

**Keybinds**: bind any key to a command or chat message.

**Chat Regex**: react to chat messages you choose.
- A rule can show text on screen, play a sound, or both.
- Matching is plain text by default, or a regular expression with `$1`, `$2`… in the text. `&` color codes work too.

**Chat Ping**: plays a sound when someone writes @ and your name in chat, like "@Steve come to blood". Any case works, your own messages don't count, and the sound, volume and pitch can be changed.

**Math** (on by default): type a sum in chat, like `50*20`, and the answer shows after it in green: `= 1,000`. Click the answer to put it in place of the sum; Enter still sends what you typed. `+ - * x /` work, with brackets, and `k`, `m` and `b` for thousands, millions and billions (`1.5m/4`). Answers are rounded to 2 decimal places.
- **Signs**: a sum typed on a sign, like the Bazaar's and Auction House's amount and price boxes, is sent as its answer when you close it.

**Etherwarp Container Fix**: lets you etherwarp onto crafting tables, hoppers, cauldrons, furnaces and similar blocks instead of opening them. Levers, skulls, chests and buttons still work normally for secrets.

### Spotify

**Spotify** (`/frost` → Misc): skip, go back, and play or pause Spotify from in-game. Bind the commands to keys with Keybinds. It needs Spotify Premium, because Spotify only allows playback control on Premium accounts.
- **Jam Link**: in Spotify, start a Jam, then Invite > Copy link, and paste it here or run `/ft spotify jam <link>`. When anyone in your party, you included, types `!jam` in party chat, Frost posts the link there for them to join. This part doesn't need the Spotify login (starting a Jam in Spotify does need Premium). Turn it off with **Reply to !jam**.

<details>
<summary>Spotify setup</summary>

Every app that controls Spotify needs its own free Spotify developer app. Frost never sees your Spotify password; it logs in through Spotify's standard browser login (PKCE).

1. Go to [developer.spotify.com/dashboard](https://developer.spotify.com/dashboard) and click **Create app**.
2. Give it any name. For the **Redirect URI**, enter exactly `http://127.0.0.1:39562/callback`.
3. Save the app, open it, and copy its **Client ID**.
4. In game, run `/frost spotify clientid <id>`, then `/frost spotify login`, and approve the app in your browser.
5. `/frost spotify status` confirms you're connected.

</details>

### Auto Update

**Auto Update** (`/frost` → Misc): keeps Frost up to date by itself. On by default.
- It checks GitHub for new versions when the game starts and every hour after, and downloads them in the background. Each download is checked against GitHub's SHA-256 before it's used.
- The new version is installed when you close the game, and the old jar is deleted from your `mods` folder.
- **Releases** (on by default) installs full releases. **Betas** (off by default) installs betas too.
- It only installs versions built for your Minecraft version, and never goes back to an older one.
- **Check Now** checks straight away and says in chat what it found.

### Custom FOV

**Custom FOV** (`/frost` → Visual): replaces your FOV from Video Settings with a slider from 110 to 180, past vanilla's 110 cap. Sprinting, speed and water still change it as normal.

---

## Use at your own risk

Some features act for you: **Auto Croesus** clicks menus, **Map Cycle** and **Auto Party** send commands, **M5 Auto Ult** presses a key, and **Aim Assist** and **Leap Fix** move your camera. **Auto Leap** uses your leap for you. Hypixel's rules don't allow automating actions like these. All of them are off by default, and using them is your choice.

## Commands

Every command works as `/frost` or, for short, `/ft`.

| Command | What it does |
| --- | --- |
| `/frost` | Opens the menu. |
| `/frost edithud` (or `hud`, `gui`) | Move and resize every HUD element that's turned on. Drag one to move it, and hold it and scroll to resize. Hover one to see its name. |
| `/frost classes` | Lists your party's classes as the Leap Menu remembers them. |
| `/frost class <name> <class>` | Sets a player's class for the Leap Menu (`reset` forgets them all). |
| `/frost apikey <key>` | Saves your Hypixel API key. |
| `/frost lastrun` | Prints the latest run's room breakdown again. |
| `/frost roomweights` | Opens the room weight editor (`reset` restores the defaults). |
| `/frost aim edit` | Toggles Aim Assist edit mode. |
| `/frost shitters add <name> <reason>` | Adds a player to your own M5 Shitters additions. |
| `/frost shitters remove \| reason \| list \| reload` | Manages and reloads the M5 Shitters list. |
| `/frost spotify help` | Walks you through setting up Spotify, step by step. |
| `/frost spotify jam <link>` | Saves your Spotify Jam link for `!jam` in party chat. `/frost spotify jam` shows it, `/frost spotify jam clear` removes it. |
| `/frost spotify clientid \| login \| status` | Sets up Spotify. |
| `/frost spotify next \| previous \| playpause` | Controls playback. |
| `/frost pb <player> <floor> [comp]` | Shows a player's S+ personal best on a floor (`f7`, `m5`…), or their fastest completion with `comp`. |
| `/frost leaporder <name1> [name2] [name3] [name4]` | Forces those players into the leap menu's corners in that order: top left, top right, bottom left, bottom right, over the sorting and Easy mode. Anyone not named fills the corners left over. `/ft leaporder` shows it, `/ft leaporder clear` removes it. Press Tab for names. |
| `/frost rpb <room>` | Shows your Room PB for a room, like `/ft rpb Catwalk`. Press Tab for the room names. |

## Building from source

```
./gradlew build
```

The jar is written to `build/libs/`. The unit tests run without Minecraft:

```
./gradlew test
```

## Credits

Frost's dungeon room database and room identification are adapted from [Odin](https://github.com/odtheking/Odin) by odtheking (BSD 3-Clause). See [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

## License

[MIT](LICENSE) for Frost's own code. The Odin-derived parts are covered by [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

## Contact

Bug reports and feature requests: **harryskis** on Discord.
