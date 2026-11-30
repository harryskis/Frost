# Frost

A Fabric client mod for Hypixel Skyblock that tracks per-player contribution during
Catacombs dungeon runs - exactly which rooms each player cleared (solo or as part of a
stack), secrets found, and a configurable weighted "contribution score" that accounts for
some rooms being harder than others.

Built for Minecraft 26.3 (Fabric), in Kotlin. Requires Java 25.

## Features

Everything is set up from the `/frost` menu: draggable columns by category, where left-clicking
a feature turns it on or off and right-clicking opens its settings beneath it. Right-click a
column's header to collapse it, or use the search bar at the bottom.

- **Room tracking** - identifies the real name of every room cleared (e.g. "Crypt", "Ice
  Fill"), and who cleared it, split into solo vs. stacked credit.
- **Secrets tracking** - per-player secrets-found diff for the run, via the Hypixel API.
- **Configurable room weights** (`/frost roomweights`) - assign a difficulty weight to
  each room individually, grouped by shape (1x1, 1x2, 1x3, 1x4, 2x2, L) plus a "Misc"
  category for puzzle/entrance/fairy/blood/trap rooms.
- **Weighted contribution score** - an end-of-run message summarizing each player's score
  (room weights + secrets), with automatic retries if Hypixel's API hasn't caught up yet
  with the run's secrets.
- **Configurable chat channel** (`/frost` -> Dungeons -> Contributions) - send the contribution
  score to party chat, all chat, or keep it local-only.
- **On-demand summary** - `/frost lastrun` re-prints the current/most recent run's
  breakdown at any time.
- **Aim Assist** (`/frost` -> Dungeons -> Aim Assist) - a light, adjustable pull toward
  [Odin](https://github.com/odtheking/Odin)'s etherwarp waypoints, only while sneaking with
  an Aspect of the Void. Requires Odin (0.4.0+ on 26.3) with its Dungeon Waypoints module enabled.
- **Dungeon Map** (`/frost` -> Dungeons -> Dungeon Map) - a movable dungeon map on your HUD showing
  the rooms that have been opened, with party members shown as skin heads that turn with them.
  Names turn green when a room is cleared and secret counts when they're all found. Left-click
  toggles it; right-click opens its menu: **Edit Map** to drag it around (hold it and scroll to
  resize), **Map Style** to draw it as Frost's own map or like NoammAddons' (**NA**), Odin's
  or LegitCatMod's (**LCM**), each with that mod's colors, borders, doors, checkmarks and
  heads, in Legit and Funny alike, **NA Text** for what the NA style writes on rooms
  (checkmarks, secrets, names, or names and secrets, as NoammAddons' own setting), **L Room
  Names** to put an L-shaped room's name between its two side-by-side tiles or on its corner, **Show
  Princes** for a crown on each room a prince can be in (Big Red Flag, Chambers, Doors, Flags,
  Grass Ruin, Leaves, Market, Pirate, Quartz Knight, Red Blue, Skull, Sloth, Supertall,
  Waterfall and Withermancer), in the room's **Top Left** corner or **Center**ed behind its
  name, **Crown Size**, and **Hide on Kill** to clear them all once a prince dies - from Hypixel's "A Prince
  falls" line or a party's "Prince Killed!" message, **Blood Rush Path** for a line showing the way to the blood door until it's opened,
  **Total Secrets** for a line under the map with the team's secrets out of the dungeon's total,
  worked out from the tab list, **Limit Room Names** to shrink long names to fit their rooms, **Special Room Names** to hide the
  names of blood, fairy, entrance, miniboss or trap rooms, **Fill Completed Rooms** to fill rooms
  with a solid color once both are done, **Filled Room Types** to include blood, miniboss, trap
  and puzzle rooms in that, **Fill Color** and **Background Color** color pickers, and **Player
  Head Size** and **Room Text Size** sliders. Fill Completed Rooms, Limit Room Names and the
  color pickers are part of the Frost style; the other styles keep their own mod's look.
- **Funny Map** (`/frost` -> Dungeons -> Funny Map) - shows every room on Dungeon Map before it's
  discovered, read from the world itself, dimmed until someone opens it. Only shows what your
  client has loaded, so far rooms stay blank until you get closer. Right-click for **Toggle
  Funny** to turn it on and off with a key, **Star Mobs** to mark the starred mobs in your current
  room, and **Blood Rush Alert** for big text when the blood rush only goes through 2 rooms, not
  counting entrance, fairy and blood, with **Alert 3 Room** to also warn of 3, and **Alert on
  Possible** to warn when the part that hasn't loaded could make it that short.
- **Glass Doors** (`/frost` -> Dungeons -> Glass Doors) - turns the door out of the entrance
  room into glass, on your client only, so you can see through it while it still blocks you
  and opens normally. Right-click it to do the same to wither doors.
- **Star Mob ESP** (`/frost` -> Dungeons -> Star Mob ESP) - highlights every starred mob through
  walls, in a color you choose, as an outline or a filled box.
- **M5 Auto Ult** (`/frost` -> Dungeons -> M5 Auto Ult) - as Healer or Tank, presses your drop key
  once about 10 seconds after entering the M5 boss, to use your ultimate.
- **Leap Fix** (`/frost` -> Dungeons -> Leap Fix) - after a spirit leap, faces you the way the
  player you leaped to was facing when you clicked them, turned the instant you arrive - a port
  of RSM's Rotate Fix. A teammate too far away to be loaded is read from their map marker,
  looking level. **Timeout** sets how long the leap may take to arrive and still turn you.
- **Fairy Door ESP** (`/frost` -> Dungeons -> Fairy Door ESP) - highlights the wither door out of
  the fairy room through walls, so you can see which way to go before you enter.
- **Mimic** (`/frost` -> Dungeons -> Mimic) - tells your party in party chat when you kill the
  Mimic ("Mimic Killed!"), a prince ("Prince Killed!") or a bat ("Bat Killed!") - the messages
  other dungeon mods listen for - each on its own toggle. The Mimic and prince messages are sent
  once a run, and not if someone in the party already said it. The Mimic is spotted dying in the
  room clear of floors 6 and 7 (it's the only baby zombie there), or by the charm message.
- **Key Pickup** (`/frost` -> Dungeons -> Key Pickup) - when anyone picks up a wither or blood
  key, **Pickup Notification** shows "Wither Key Picked Up" or "Blood Key Picked Up" on screen,
  and **Pickup Sound** plays a sound; either can be turned off, and **Only on BR Class** keeps both
  to runs where you're playing Healer, Archer or Mage. Right-click it for **Move
  Notification** (drag it, hold and scroll to resize), **Size**, **Duration**, and a color for
  each key; and for the sound, a searchable list of every Minecraft sound (click one to hear
  it), **Volume**, **Pitch** and **Play Sound** to test it.
- **Instaclear Detection** (`/frost` -> Dungeons -> Instaclear Detection) - shows "Instacleared"
  in the middle of the screen when a blood rush room is opened by a wither door before its mobs
  spawned, so it clears at once and its key never drops. Read from the in-game map, the same way
  dtMap does, with the world scan saying which rooms are on the blood rush.
  Right-click it for the **Message**, its **Color** and **Duration**, **Test Message**, an
  **Instaclear Sound** with its own sound, volume and pitch like Key Pickup's, **Chat
  Message** to tell your party "[Frost] Room name Instacleared", and **Auto Restart on IC** to queue
  the same floor again with `/joininstance` once Hypixel's 30 seconds between runs have passed
  (party leader only).
- **Blood Timer** (`/frost` -> Dungeons -> Blood Timer) - once the blood door opens, shows how long
  it's been on screen, in **Tick Time** (the server's ticks, as Odin counts them, so it slows with
  lag) or **Real Time**. **Return to Blood Warning** (1-5s) alerts you that long before 20 seconds
  of ticks have passed, and **20s Alert** ("Kill Mobs!") when they have; then the timer goes away. **Only on Mage**
  keeps it to runs where you're playing Mage. Move, resize
  and color the timer, and under **Alert Settings** set each alert's message and color, where
  they show, how long, and their sound.
- **M5 Shitters** (`/frost` -> Dungeons -> M5 Shitters) - shows the names of players on the
  M5 Shitters list in red, in chat, in Party Finder and in the tab list. Click a party in Party
  Finder, or a red name in chat (like the "joined the dungeon group" message), to see why
  they're on the list; hovering a name in chat shows it too. It uses the M5 Shitters database
  out of the box; right-click it to change **Database** to another link: a Google Sheet,
  Pastebin, GitHub file, or any JSON, CSV or text with a username or UUID and a reason per
  player. Players listed by UUID have their current names looked up from Mojang (a couple a
  second, saved in `config/frost-uuid-names.json` and rechecked every few days), so their names
  go red as they come in. It reloads every 15 minutes, or now with
  **Reload List** or `/frost shitters reload`. `/frost shitters add <name> <reason>` and
  `remove <name>` keep your own additions on top of it, and `/frost shitters reason <name>`
  and `list` show what's on it.
- **Croesus** (`/frost` -> Dungeons -> Croesus) - tracks your unopened Croesus chests, with a
  movable HUD showing `Unopened Chests: xx/60` and a big red warning at 55 or more. The real
  count is read in the Dungeon Hub, and each run you finish adds one until you're back there.
  Its **Auto Croesus** setting claims every run's chests for you: stand next to Croesus and open
  the menu, and it works from the oldest run to the newest, stopping with a sound and an alert if
  a run has a Livid Dye so you can open that one yourself. It opens the most profitable chest in
  each run by live prices (the Bazaar's
  instant-sell price, or the lowest BIN; junk nobody buys counts as nothing), right-clicking
  Croesus again each time a chest closes the menu. Under **Auto Croesus Settings**, **Use Dungeon
  Chest Key** also opens the second chest with a key when that makes more than a key sells for on
  the Bazaar plus the **Key Profit Threshold**; **Click Delay** sets the pace, **Refresh Prices**
  says what a key sells for, and **Ignored Drops** lists every drop it knows of, each to count at
  its price or ignore as worth nothing (handy on ironman), with a search box to find one or type
  in one it hasn't seen yet. Nothing is ignored unless you choose it. **Use Ignored Drops** switches
  the list off and on without clearing it, for keeping, say, an ironman list. It skips a run with loot it can't price, for you to open
  yourself, and closing the menu stops it. It clicks menus for you, which Hypixel's rules don't
  allow.
- **Lag Time** (`/frost` -> Dungeons -> Lag Time) - when a run ends, a chat line tells you how much
  time the server lost to lag and how long the run really took, like `Time lost to lag: 5.0s
  (Real Time 1m 13.3s)`. The lag comes from comparing the server's own tick clock (from its time
  packets) with real time, from Mort's "Good luck." to the boss's defeat; the real time is the run
  time Hypixel shows when the boss is defeated, less that lag. It's printed under the end-of-run
  summary. Green under a second, yellow under five, red above that.
- **Chat Regex** (`/frost` -> QoL -> Chat Regex) - reacts to chat messages you choose. Add a
  rule, type the message to watch for (like `A Wither Key was picked up` - it matches anywhere in
  a line, ignoring case and colors), and pick what happens: text on screen, with its own
  **Text**, **Color**, **Size**, **Duration** and place (**Move Text**), and/or a **Sound**
  with **Volume** and **Pitch**. Blank text shows the chat line itself. Turn on **Regex** to
  match with a regular expression, and put its groups in the text as `$1`, `$2`...; `&` color
  codes work in the text too. **Test** shows and plays a rule without waiting for the message.
- **Etherwarp Container Fix** (`/frost` -> QoL -> Etherwarp Container Fix) - lets you etherwarp
  onto blocks that do something when right-clicked up close, like crafting tables, hoppers,
  cauldrons and furnaces, instead of opening or using them. Levers, skulls, chests and buttons
  still work as normal, for secrets.
- **Spotify playback control** (`/frost spotify`) - skip, go back, and play/pause Spotify
  from in-game, bindable to any key via the Keybinds screen. Requires Spotify Premium (a
  Spotify platform requirement for playback control, not a mod limitation).

## Recommended Values

Here are the recommended values for room weights. Feel free to change these at your 
desire, just note that doing so may not reflect accuracy. If not mentioned below, assume 
1 for default value. These are also exactly what a fresh install starts with, and what
`/frost roomweights reset` restores them to.

**1x2 Rooms**
- Bridges: 2
- Crypt: 4
- Gold: 2
- Mage: 2
- Pedestal: 2
- Skull: 2

**1x3 Rooms**
- Slime: 3

**1x4 Rooms**
- Pipes: 2
- Pit: 4
- Waterfall: 2

**2x2 Rooms**
- Atlas: 2
- Mines: 2

**L Rooms**
- Altar: 3
- Chambers: 2
- Lava Ravine: 2
- Layers: 3
- Pirate: 2
- Withermancer: 2

**Misc. Rooms**
- Blood: 0
- Entrance: 0
- Fairy: 0
- Higher Blaze: 4
- Ice Fill: 9
- Ice Path: 4
- Lower Blaze: 4
- New Trap: 2
- Quiz: 5
- Teleport Maze: 2
- Tic Tac Toe: 5
- Water Board: 6

## Installation

1. Install [Fabric Loader](https://fabricmc.net/use/) for Minecraft 26.3, and make sure you are running Java 25 or newer (Minecraft 26.x requires it).
2. Install [Fabric API](https://modrinth.com/mod/fabric-api) and
   [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin).
3. Drop Frost's jar into your `mods` folder.
4. In-game, run `/frost apikey <your key>` (or use `/frost` -> Developer -> Hypixel API) with
   a personal key from [developer.hypixel.net](https://developer.hypixel.net) - required
   for secrets tracking. Hypixel API keys expire periodically; if secrets stop tracking,
   generate a new one.

## Spotify Controls

Spotify's playback API is only available to Premium accounts, and every app that talks to
it - including this one - needs its own free Spotify Developer app registered by you. Frost
never sees your Spotify password; it only ever gets a per-app access token via Spotify's
standard PKCE login flow.

1. Go to [developer.spotify.com/dashboard](https://developer.spotify.com/dashboard), log
   in, and click **Create app**.
2. Give it any name/description. For **Redirect URI**, enter exactly:
   `http://127.0.0.1:39562/callback`
3. Save, open the app, and copy its **Client ID**.
4. In-game: `/frost spotify clientid <your client id>`
5. In-game: `/frost spotify login` - this opens your browser to Spotify's consent page.
   Approve it, then return to Minecraft; the tab it opens can be closed once it says so.
6. `/frost spotify status` confirms you're connected and shows what's currently playing.

Once connected, `/frost spotify next`, `previous`, and `playpause` control playback on
whatever device Spotify is currently active on. Bind them to keys via `/frost` ->
QoL -> Keybinds (or type them directly in chat) - there's no separate keybind system just for
Spotify.

| Command | Description |
| --- | --- |
| `/frost spotify clientid <id>` | Saves your Spotify app's Client ID. |
| `/frost spotify login` | Starts the browser-based login/consent flow. |
| `/frost spotify status` | Shows connection state and the current track. |
| `/frost spotify next` / `previous` | Skips to the next/previous track. |
| `/frost spotify playpause` | Toggles play/pause. |

## Building from source

```
./gradlew build
```

The output jar is written to `build/libs/`.

Run the unit test suite (no Minecraft client required) with:

```
./gradlew test
```

## Commands

| Command | Description |
| --- | --- |
| `/frost` | Opens the main menu, where every feature is toggled and configured. |
| `/frost apikey <key>` | Sets your Hypixel API key directly from chat. |
| `/frost roomweights` | Opens the room-weight configuration screen. |
| `/frost roomweights reset` | Resets room weights to the recommended values above. |
| `/frost lastrun` | Re-prints the current/most recent run's room breakdown. |
| `/frost spotify ...` | Spotify playback control - see [Spotify Controls](#spotify-controls). |

## Credits

Frost's dungeon room-name database and world-block room-identification algorithm are
adapted from [Odin](https://github.com/odtheking/Odin) by odtheking (BSD 3-Clause) - see
[`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) for the full license text.

## License

[MIT](LICENSE) for Frost's own code. See `THIRD_PARTY_NOTICES.md` for the license terms
covering the ported Odin data/algorithm.

## Contact

Bug reports and feature requests: **harryskis** on Discord.
