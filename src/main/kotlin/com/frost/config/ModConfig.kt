package com.frost.config

import com.frost.dungeon.FunnyMapLayout
import com.frost.dungeon.MapStyle
import com.frost.dungeon.SessionInfoRules
import com.frost.gui.map.NaRoomText
import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader
import java.nio.file.Files
import java.nio.file.Path

// The room-weight values a fresh install starts with, and what /frost roomweights reset
// restores - the developer's own tuned values (rooms not listed here are neutral at 1.0,
// same as any other unconfigured room - see ModConfig.getRoomWeight - so only entries that
// actually differ from that neutral default need to be listed).
val DEFAULT_ROOM_WEIGHTS: Map<String, Double> = mapOf(
    "Slime" to 3.0,
    "Altar" to 3.0,
    "Chambers" to 2.0,
    "Lava Ravine" to 2.0,
    "Layers" to 3.0,
    "Pirate" to 2.0,
    "Withermancer" to 2.0,
    "Bridges" to 2.0,
    "Crypt" to 4.0,
    "Gold" to 2.0,
    "Mage" to 2.0,
    "Pedestal" to 2.0,
    "Skull" to 2.0,
    "Pipes" to 2.0,
    "Pit" to 4.0,
    "Waterfall" to 2.0,
    "Atlas" to 2.0,
    "Mines" to 2.0,
    "Blood" to 0.0,
    "Entrance" to 0.0,
    "Fairy" to 0.0,
    "Higher Blaze" to 4.0,
    "Ice Fill" to 9.0,
    "Ice Path" to 4.0,
    "Lower Blaze" to 4.0,
    "New Trap" to 2.0,
    "Quiz" to 5.0,
    "Teleport Maze" to 2.0,
    "Tic Tac Toe" to 5.0,
    "Water Board" to 6.0,
)

data class ModConfigData(
    var hypixelApiKey: String? = null,
    // The menu's Legit / Cheat switch. Legit (the default) hides every feature that's against
    // Hypixel's rules and keeps it off, without touching its own saved on/off.
    var cheatMode: Boolean = false,
    // Per-room difficulty weight, keyed by the room's real name (e.g. "Crypt", "Ice
    // Fill") - a room absent from this map hasn't been customized yet and defaults to 1.0
    // (see ModConfig.getRoomWeight), not 0, so an unconfigured room still counts normally.
    // Starts pre-filled with DEFAULT_ROOM_WEIGHTS rather than empty, so a fresh install
    // already reflects real tuning instead of every room counting equally.
    var roomWeights: MutableMap<String, Double> = DEFAULT_ROOM_WEIGHTS.toMutableMap(),
    // The chat channel the weighted-score line gets actually SENT to (e.g. "/pc", "/ac"),
    // typed exactly as the player would type it themselves. Null/blank means "don't send
    // it to real chat" - the safe default until the player explicitly opts in, since
    // guessing a channel could broadcast into whatever chat is currently active.
    var chatAnnounceChannel: String? = null,
    // Whether the first-launch welcome/API-key-reminder onboarding flow has already been
    // shown - it should only ever appear once, the very first time the player joins a
    // server with Frost installed, not on every join.
    var hasSeenWelcome: Boolean = false,
    // User-defined "press this key, run this command" bindings - see KeybindsScreen.
    var customKeybinds: MutableList<CustomKeybind> = mutableListOf(),
    // Spotify app Client ID, from the player's own free Spotify Developer app - not
    // secret on its own (it's a public identifier by design in PKCE flows), but stored
    // here anyway since it's needed alongside the refresh token below.
    var spotifyClientId: String? = null,
    // Long-lived Spotify refresh token obtained via the PKCE authorization flow (see
    // com.frost.spotify.SpotifyAuth). Unlike the short-lived access token (kept in memory
    // only), this is the actual secret worth protecting - same treatment as the Hypixel
    // API key above: local file only, already covered by .gitignore, never transmitted
    // anywhere except to accounts.spotify.com/api/token.
    var spotifyRefreshToken: String? = null,
    // Per-feature on/off state for the rows of the click GUI (see com.frost.gui.ClickGuiScreen)
    // - left-click there toggles these, right-click opens the matching settings regardless of
    // on/off state. All default false - a fresh
    // install should do nothing until the player opts into each feature themselves, rather
    // than a new user immediately having every feature active with no idea what's running.
    var dungeonContributionsEnabled: Boolean = false,
    var keybindsEnabled: Boolean = false,
    var spotifyLinkEnabled: Boolean = false,
    // Your Spotify Jam invite link, posted in party chat when someone says "!jam" - see
    // com.frost.spotify.SpotifyJam.
    var spotifyJamLink: String? = null,
    var spotifyJamReplyEnabled: Boolean = true,
    // Pulls the crosshair toward Odin's etherwarp waypoints while sneaking with an Aspect of
    // the Void - see com.frost.dungeon.AimAssist. Strength is a 1-100 percent.
    var aimAssistEnabled: Boolean = false,
    var aimAssistStrength: Int = DEFAULT_AIM_ASSIST_STRENGTH,
    // Per-waypoint aim anchor overrides set in Aim Assist's edit mode, keyed by
    // "<Odin room name>|<x>,<y>,<z>" in that room's RELATIVE coordinates (so it applies no
    // matter where or which way the room spawns), valued by a com.frost.dungeon.AimAnchor
    // name - also room-relative for North/South/East/West. A waypoint absent from this map
    // is aimed at its center (the default).
    var aimAssistAnchors: MutableMap<String, String> = mutableMapOf(),
    // Tracks unopened Croesus chests - see com.frost.dungeon.Croesus. The count is saved because
    // it can only be read in the Dungeon Hub, and is -1 until it's been read once. The HUD's
    // position is in GUI pixels from the top-left of the screen, starting just below the map.
    var croesusEnabled: Boolean = false,
    var croesusHudEnabled: Boolean = true,
    var croesusChests: Int = -1,
    var croesusHudX: Int = 4,
    var croesusHudY: Int = 176,
    var croesusHudScale: Float = 1f,
    // The chest count's look. croesusHudLabel indexes CROESUS_LABELS in com.frost.dungeon.Croesus.
    var croesusHudLabel: Int = 0,
    var croesusHudColor: Int = DEFAULT_CROESUS_TEXT_COLOR,
    var croesusWarningColor: Int = DEFAULT_CROESUS_WARNING_COLOR,
    var croesusWarningAt: Int = DEFAULT_CROESUS_WARNING_AT,
    var croesusWarningAlert: Boolean = true,
    var croesusHudShadow: Boolean = true,
    var croesusHudBackground: Boolean = false,
    var croesusHudBackgroundColor: Int = DEFAULT_HUD_BACKGROUND_COLOR,
    // Profit Tracker - see com.frost.dungeon.ProfitTracker. Its runs are kept in frost-profit.json, not here.
    // profitFloor is the floor it shows, blank for the last one played; profitTotal shows every run
    // instead of this session's; profitHidden are drops left out of the profit.
    var profitTrackerEnabled: Boolean = true,
    // Session Info - see com.frost.dungeon.SessionInfo. Placed like the Profit Tracker, by its top left corner.
    var sessionInfoEnabled: Boolean = false,
    var sessionInfoX: Int = 4,
    var sessionInfoY: Int = 60,
    var sessionInfoScale: Float = 1f,
    var sessionInfoBackground: Boolean = true,
    // Its lines by id (see SessionInfoRules.LINES), in the order shown, and the ones turned off.
    var sessionInfoOrder: List<String> = emptyList(),
    var sessionInfoHidden: List<String> = emptyList(),
    var sessionInfoShowHub: List<String>? = null,
    var sessionInfoShowRuns: List<String>? = null,
    var profitHudX: Int = 4,
    var profitHudY: Int = 40,
    var profitHudScale: Float = 1f,
    var profitHudBackground: Boolean = true,
    var profitHudBackgroundColor: Int = DEFAULT_HUD_BACKGROUND_COLOR,
    var profitItemsShown: Int = DEFAULT_PROFIT_ITEMS_SHOWN,
    var profitFloor: String = "",
    var profitTotal: Boolean = false,
    // Whether the Profit Tracker is folded up to its title and profit.
    var profitCollapsed: Boolean = false,
    var profitHidden: MutableSet<String> = mutableSetOf(),
    // The order drops are listed in, as dragged; drops not in it come after, most valuable first.
    var profitOrder: MutableList<String> = DEFAULT_PROFIT_ORDER.toMutableList(),
    // Auto Croesus - see com.frost.dungeon.AutoCroesus. The delay between clicks in milliseconds,
    // and how far a second chest has to beat a Dungeon Chest Key's price, in thousands of coins.
    var autoCroesusEnabled: Boolean = false,
    var autoCroesusDelay: Int = DEFAULT_AUTO_CROESUS_DELAY,
    // Random Delay: up to this many more milliseconds, picked afresh for every click.
    var autoCroesusRandomDelay: Boolean = false,
    var autoCroesusRandomDelayMax: Int = DEFAULT_AUTO_CROESUS_RANDOM_DELAY,
    var autoCroesusUseKey: Boolean = true,
    var autoCroesusKeyExtra: Int = DEFAULT_AUTO_CROESUS_KEY_EXTRA,
    // In millions: a Bedrock chest worth this much is kept rather than rerolled with a Kismet Feather.
    var autoCroesusKismetKeepAbove: Int = DEFAULT_KISMET_KEEP_ABOVE,
    // Drops Auto Croesus counts as worth nothing, and every drop it has seen in a chest, both by
    // the name a chest shows for them - see com.frost.dungeon.CroesusDrops. None are ignored at first.
    var croesusIgnoredDrops: MutableSet<String> = mutableSetOf(),
    // Whether the ignored drops are used, so a list for one profile can be kept and switched off.
    var croesusIgnoreDropsEnabled: Boolean = true,
    var croesusSeenDrops: MutableSet<String> = mutableSetOf(),
    // A dungeon map scanned from the world, drawn on the HUD at this position (GUI pixels from
    // the top-left of the screen) - see com.frost.dungeon.FunnyMap.
    var funnyMapEnabled: Boolean = false,
    var funnyMapX: Int = 4,
    var funnyMapY: Int = 4,
    var funnyMapScale: Float = FunnyMapLayout.DEFAULT_SCALE,
    // Which look the map is drawn in, by com.frost.dungeon.MapStyle name: Frost's own, or one
    // replicating another mod's map.
    var mapStyle: String = MapStyle.FROST.name,
    // Show Princes: a crown on rooms a prince can be in, hidden once one dies if hidePrincesOnKill,
    // in the room's top-left corner or behind its name if princeIconCenter.
    var showPrinces: Boolean = false,
    var hidePrincesOnKill: Boolean = true,
    var princeIconCenter: Boolean = false,
    var princeIconSize: Int = DEFAULT_MAP_ELEMENT_SIZE,
    // Where an L-shaped room's name goes: between its two side-by-side tiles, or on its corner.
    var lRoomLabelCentered: Boolean = true,
    // What the NA style writes on rooms, by com.frost.gui.map.NaRoomText name.
    var naRoomText: String = NaRoomText.NAME_AND_SECRETS.name,
    // Draws the route from the entrance to the blood door on Funny Map.
    var bloodRushPathEnabled: Boolean = false,
    // On: a long room name shrinks to fit its room. Off: every name is the same size, even if
    // that means it spills out of its room.
    var limitRoomNamesEnabled: Boolean = true,
    // Room types (see FunnyMapLayout.SPECIAL_ROOM_TYPES) whose names are hidden on Funny Map.
    // Stored as what's hidden, so a fresh install or a new type shows its name by default.
    var hiddenRoomNameTypes: MutableSet<String> = mutableSetOf(),
    // Player head and room name sizes on Funny Map, as a percent of their normal size.
    var funnyMapHeadSize: Int = DEFAULT_MAP_ELEMENT_SIZE,
    var funnyMapTextSize: Int = DEFAULT_MAP_ELEMENT_SIZE,
    // Fills completed rooms on the map with a solid color, ARGB like the map's background. The
    // room types here are the optional ones from FunnyMapLayout.FILL_ROOM_TYPES that have been
    // turned on, and Blood starts on as it has always filled.
    var fillCompletedRoomsEnabled: Boolean = true,
    var fillCompletedRoomTypes: MutableSet<String> = mutableSetOf("BLOOD"),
    var fillCompletedColor: Int = DEFAULT_FILL_COMPLETED_COLOR,
    var mapBackgroundColor: Int = DEFAULT_MAP_BACKGROUND_COLOR,
    // The Map Info under the map: secrets, score, bonus score and deaths. Named for the single
    // secrets line it replaced, so the setting carries over.
    var totalSecretsEnabled: Boolean = false,
    // The Map Info's third line, with each puzzle and whether it's done.
    var mapInfoPuzzlesEnabled: Boolean = true,
    // 300 Score Portal - see com.frost.dungeon.BossPortal.
    var bossPortalEnabled: Boolean = true,
    // Where the Map Info goes. Until it's been placed, it sits just under the map, at the map's size.
    var mapInfoX: Int = -1,
    var mapInfoY: Int = -1,
    var mapInfoScale: Float = 0f,
    // Boxes around starred mobs through walls - see com.frost.dungeon.DungeonEsp. The color is
    // plain RGB, with no alpha byte, as older configs saved it that way - its alpha is separate.
    // Filled boxes rather than just outlines if set.
    var starMobEspEnabled: Boolean = false,
    var starMobEspColor: Int = DEFAULT_STAR_MOB_ESP_COLOR,
    var starMobEspAlpha: Int = OPAQUE_ALPHA,
    var starMobEspFilled: Boolean = false,
    // The color picker's saved colors, shared by every picker: ARGB, by slot.
    var favoriteColors: MutableMap<Int, Int> = mutableMapOf(),
    // Map Cycle Helper - see com.frost.dungeon.MapCycle and BloodRushAlert. Alerts of a short blood
    // rush, of the kinds toggled, and can tell the party what it is. Map Cycle queues the same floor
    // again every 30 seconds until one turns up. Auto Party invites the last full party saved
    // (autoPartyNames), or the autoPartyCommand typed in instead, on autoPartyKey (a GLFW keysym,
    // -1 for none), then warps them in once they've all joined.
    var mapCycleHelperEnabled: Boolean = false,
    var mapCycleEnabled: Boolean = false,
    var mapCycleTwoRoom: Boolean = true,
    var mapCyclePossibleTwoRoom: Boolean = true,
    var mapCycleThreeRoom: Boolean = true,
    var mapCyclePossibleThreeRoom: Boolean = true,
    var announceBloodRushEnabled: Boolean = false,
    var autoPartyEnabled: Boolean = false,
    var autoPartyKey: Int = -1,
    var autoPartyCommand: String = "",
    var autoPartyNames: MutableList<String> = mutableListOf(),
    // Party Finder Warn - see com.frost.party.PartyFinderWarn. Warns the party about someone joining
    // through Party Finder without maxed Murkbat, Prince or Folf shards, with Thorns or Reflection on
    // their armor, with no Legendary Spirit pet, or on the shitter list.
    var partyFinderWarnEnabled: Boolean = false,
    var pfWarnMurkbat: Boolean = true,
    var pfWarnPrince: Boolean = true,
    var pfWarnFolf: Boolean = true,
    var pfWarnArmor: Boolean = true,
    var pfWarnSpirit: Boolean = true,
    var pfWarnCompletions: Boolean = true,
    var pfWarnShitter: Boolean = true,
    // Presses the drop key shortly after entering the M5 boss - see com.frost.dungeon.M5AutoUlt.
    var m5AutoUltEnabled: Boolean = false,
    // Faces the way a spirit leap's target is facing - see com.frost.dungeon.LeapFix.
    var leapFixEnabled: Boolean = false,
    var leapFixTimeout: Int = com.frost.dungeon.LeapFixRules.DEFAULT_TIMEOUT_TICKS,
    // Leaps to whoever opens a wither door - see com.frost.dungeon.AutoLeap. A cheat.
    var autoLeapEnabled: Boolean = false,
    // Leap Menu - see com.frost.dungeon.LeapMenu. leapMenuSort is a LeapMenuRules.Sort index.
    var leapMenuEnabled: Boolean = true,
    var leapMenuSort: Int = 0,
    var leapMenuScale: Int = 100,
    var leapMenuKeys: Boolean = true,
    // Goes by the classes Frost remembers (PartyClasses) instead of the tab list's, so the class bug can't shuffle them.
    var leapMenuClassFix: Boolean = false,
    var leapAnnounce: Boolean = false,
    // Blood Rush Helper - see com.frost.dungeon.LeapMenu. As Mage or Archer, puts the doorman (a class, Healer by
    // default) in the middle of the leap menu, and lights their box up once they're at a closed wither door.
    var bloodRushHelper: Boolean = false,
    var bloodRushDoorman: String = DEFAULT_DOORMAN,
    var bloodRushDoorHighlight: Boolean = true,
    // /ft leaporder: names forced into the leap menu's corners, in order. Null or empty for the usual layout.
    var leapOrder: List<String>? = null,
    var bloodRushDoorColor: Int = DEFAULT_DOORMAN_READY_COLOR,
    // A box through walls around the fairy room's way out - also com.frost.dungeon.DungeonEsp.
    // Dungeon Map room colors chosen in the menu, by room type. A type that's missing uses its Map Style's own.
    var mapRoomColors: MutableMap<String, Int> = mutableMapOf(),
    // The border around the map: mapOutlineMode indexes MapOutline (the style's own, always or never).
    // A null color is the style's own.
    var mapOutlineMode: Int = 0,
    var mapOutlineColor: Int? = null,
    // The Map Info's look. A null background is the same as the map's.
    var mapInfoBackgroundColor: Int? = null,
    var mapInfoOutline: Boolean = false,
    var mapInfoOutlineColor: Int = DEFAULT_OUTLINE_COLOR,
    var mapInfoTextColor: Int = DEFAULT_MAP_INFO_TEXT_COLOR,
    var fairyDoorEspEnabled: Boolean = false,
    var fairyDoorEspFilled: Boolean = true,
    var fairyDoorEspWidth: Int = DEFAULT_FAIRY_DOOR_ESP_WIDTH,
    var fairyDoorEspOutlineColor: Int = DEFAULT_FAIRY_DOOR_OUTLINE_COLOR,
    var fairyDoorEspFillColor: Int = DEFAULT_FAIRY_DOOR_FILL_COLOR,
    // Only near the fairy room: in it, or in the room you reach it from.
    var fairyDoorEspNearOnly: Boolean = true,
    // Door ESP's doors (the fairyDoorEsp* settings are its, from when it was Fairy Door ESP): every shut
    // wither door, off by default, and the fairy room's way in and way out, on.
    var doorEspWither: Boolean? = null,
    var doorEspFairyEnter: Boolean? = null,
    var doorEspFairyExit: Boolean? = null,
    // How the wither doors and the fairy room's way in look (the way out's are the fairyDoorEsp* above):
    // wither doors white, the way in the same pink as the way out.
    var doorEspWitherFilled: Boolean? = null,
    var doorEspWitherWidth: Int? = null,
    var doorEspWitherOutlineColor: Int? = null,
    var doorEspWitherFillColor: Int? = null,
    // How many wither doors to show, from the one out of your room on: MAX_DOOR_ESP_COUNT shows them all.
    var doorEspWitherCount: Int? = null,
    var doorEspEnterFilled: Boolean? = null,
    var doorEspEnterWidth: Int? = null,
    var doorEspEnterOutlineColor: Int? = null,
    var doorEspEnterFillColor: Int? = null,
    // Marks the starred mobs in the player's current room on Funny Map.
    var starMobsEnabled: Boolean = false,
    // Uses the room, door and secret data NoammAddons' websocket shares, when it's installed -
    // see com.frost.dungeon.NoammBridge.
    var noammDataEnabled: Boolean = true,
    // On: Funny Map only identifies rooms that have been opened. Off: it shows every room.
    // funnyMapModeKey is the raw GLFW keysym that switches between them (see CustomKeybind), -1
    // meaning "not bound".
    var funnyMapLegit: Boolean = true,
    var funnyMapModeKey: Int = -1,
    // Held in boss to show the dungeon map, which is hidden there otherwise. -1 means "not bound".
    var bossMapKey: Int = -1,
    // Turns the door out of the entrance room into glass - see com.frost.dungeon.GlassDoors. The
    // second setting extends that to wither doors.
    var glassDoorsEnabled: Boolean = false,
    var glassWitherDoorsEnabled: Boolean = false,
    // Players flagged on the M5 Shitters list get their names shown in red - see
    // com.frost.shitters.M5Shitters. The list comes from the database at m5ShittersUrl, plus
    // any added here by hand with /frost shitters add, by name, each with its reason. An empty
    // URL means no database, rather than going back to the default.
    var m5ShittersEnabled: Boolean = false,
    var m5ShittersUrl: String? = DEFAULT_M5_SHITTERS_URL,
    var m5ShittersLocal: MutableMap<String, String> = mutableMapOf(),
    // Key Pickup - see com.frost.dungeon.KeyPickup. Its notification is centered on a point given
    // as a fraction of the screen's width and height, so it stays put across window sizes, at a
    // size in percent of normal text. The sound is a Minecraft sound event's ID, with its
    // volume and pitch in percent.
    var keyPickupEnabled: Boolean = false,
    var keyNotificationEnabled: Boolean = true,
    // Only for the blood rush classes - Healer, Archer and Mage.
    var keyPickupBrClassOnly: Boolean = false,
    var keyNotificationX: Float = DEFAULT_KEY_NOTIFICATION_X,
    var keyNotificationY: Float = DEFAULT_KEY_NOTIFICATION_Y,
    var keyNotificationSize: Int = DEFAULT_KEY_NOTIFICATION_SIZE,
    var keyNotificationSeconds: Int = DEFAULT_KEY_NOTIFICATION_SECONDS,
    var witherKeyColor: Int = DEFAULT_WITHER_KEY_COLOR,
    var bloodKeyColor: Int = DEFAULT_BLOOD_KEY_COLOR,
    var keySoundEnabled: Boolean = true,
    var keySound: String = DEFAULT_KEY_SOUND,
    var keySoundVolume: Int = DEFAULT_SOUND_PERCENT,
    var keySoundPitch: Int = DEFAULT_SOUND_PERCENT,
    // Mimic - see com.frost.dungeon.Mimic. Tells the party when this player kills the Mimic, a
    // prince or a bat, each message on its own toggle.
    // Puzzle Done Messages - see com.frost.dungeon.PuzzleDone. Tells the party when you finish each
    // toggled puzzle.
    // Auto Refill - see com.frost.dungeon.AutoRefill. Tops up pearls and Superboom TNT with Odin's
    // /od ep and /od sb on entering a dungeon.
    var autoRefillEnabled: Boolean = false,
    var autoRefillPearls: Boolean = true,
    var autoRefillSuperboom: Boolean = true,
    var puzzleDoneEnabled: Boolean = false,
    var puzzleDoneBlaze: Boolean = true,
    var puzzleDoneTicTacToe: Boolean = true,
    var puzzleDoneCreeperBeams: Boolean = true,
    var mimicEnabled: Boolean = false,
    var mimicMessageEnabled: Boolean = true,
    var princeMessageEnabled: Boolean = true,
    var batMessageEnabled: Boolean = true,
    // Lag Time - see com.frost.dungeon.LagTime. Shows the time a run lost to server lag in chat
    // once it ends.
    var lagTimeEnabled: Boolean = false,
    // Auto Update - see com.frost.update.AutoUpdater. Installs newer Frost jars from GitHub when
    // the game closes: full releases, betas, or both.
    // Custom FOV - see com.frost.mixin.CameraMixin. Replaces the FOV from Video Settings, past its 110 cap.
    var customFovEnabled: Boolean = false,
    var customFov: Int = DEFAULT_CUSTOM_FOV,
    var autoUpdateEnabled: Boolean = true,
    var autoUpdateReleases: Boolean = true,
    var autoUpdateBetas: Boolean = false,
    // Blood Timer - see com.frost.dungeon.BloodTimer. The time since the blood door opened, where
    // it's shown and how, then the Return to Blood warning and the Kill Alert, and their sound. The timer
    // goes by the server's ticks ("Tick Time") unless bloodTimerStopwatch is on ("Real Time": a stopwatch).
    // It replaced bloodTimerServerTicks, whose names were the other way round, so everyone starts on Tick Time.
    var bloodTimerEnabled: Boolean = false,
    var bloodTimerMageOnly: Boolean = false,
    var bloodTimerStopwatch: Boolean = false,
    var bloodTimerX: Float = DEFAULT_BLOOD_TIMER_X,
    var bloodTimerY: Float = DEFAULT_BLOOD_TIMER_Y,
    var bloodTimerSize: Int = DEFAULT_BLOOD_TIMER_SIZE,
    var bloodTimerColor: Int = DEFAULT_BLOOD_TIMER_COLOR,
    var bloodWarningEnabled: Boolean = true,
    var bloodWarningSeconds: Int = DEFAULT_BLOOD_WARNING_SECONDS,
    var bloodWarningMessage: String = DEFAULT_BLOOD_WARNING_MESSAGE,
    var bloodWarningColor: Int = DEFAULT_BLOOD_WARNING_COLOR,
    var bloodDoneAlertEnabled: Boolean = true,
    var bloodKillSeconds: Int = DEFAULT_BLOOD_KILL_SECONDS,
    var bloodDoneMessage: String = DEFAULT_BLOOD_DONE_MESSAGE,
    var bloodDoneColor: Int = DEFAULT_BLOOD_DONE_COLOR,
    var bloodAlertX: Float = DEFAULT_KEY_NOTIFICATION_X,
    var bloodAlertY: Float = DEFAULT_KEY_NOTIFICATION_Y,
    var bloodAlertSize: Int = DEFAULT_KEY_NOTIFICATION_SIZE,
    var bloodAlertSeconds: Int = DEFAULT_KEY_NOTIFICATION_SECONDS,
    var bloodAlertSoundEnabled: Boolean = true,
    var bloodAlertSound: String = DEFAULT_KEY_SOUND,
    var bloodAlertSoundVolume: Int = DEFAULT_SOUND_PERCENT,
    var bloodAlertSoundPitch: Int = DEFAULT_SOUND_PERCENT,
    // Instaclear Detection - see com.frost.dungeon.Instaclear. The on-screen message, its color
    // and how long it shows, then whether to tell the party and queue the floor again.
    // Room PB - see com.frost.dungeon.RoomPb. roomPbs is each room's best secrets time in
    // milliseconds, by room name.
    var roomPbEnabled: Boolean = false,
    var roomPbs: MutableMap<String, Long> = mutableMapOf(),
    var instaclearEnabled: Boolean = false,
    var instaclearMessage: String = DEFAULT_INSTACLEAR_MESSAGE,
    var instaclearColor: Int = DEFAULT_INSTACLEAR_COLOR,
    var instaclearSeconds: Int = DEFAULT_INSTACLEAR_SECONDS,
    var instaclearChatEnabled: Boolean = false,
    // Chat Ping - see com.frost.qol.ChatPing. A sound when someone writes @ and your name in chat.
    // Math - see com.frost.qol.ChatMath: the answer to a sum typed in chat, and in place of one on a sign.
    var mathEnabled: Boolean = true,
    var mathSignsEnabled: Boolean = true,
    var chatPingEnabled: Boolean = false,
    var chatPingSound: String = DEFAULT_CHAT_PING_SOUND,
    var chatPingSoundVolume: Int = DEFAULT_SOUND_PERCENT,
    var chatPingSoundPitch: Int = DEFAULT_SOUND_PERCENT,
    var instaclearSoundEnabled: Boolean = true,
    var instaclearSound: String = DEFAULT_INSTACLEAR_SOUND,
    var instaclearSoundVolume: Int = DEFAULT_SOUND_PERCENT,
    var instaclearSoundPitch: Int = DEFAULT_SOUND_PERCENT,
    var autoRestartOnInstaclearEnabled: Boolean = false,
    // Etherwarp Container Fix - see com.frost.qol.EtherwarpContainerFix.
    var etherwarpContainerFixEnabled: Boolean = false,
    // Chat Regex - see com.frost.qol.ChatRegex. Each rule matches chat lines and shows text on
    // screen and/or plays a sound.
    var chatRegexEnabled: Boolean = false,
    var chatRegexRules: MutableList<ChatRegexRule> = mutableListOf(),
    // Where each click GUI column has been dragged to, by column name. A column not listed here
    // hasn't been moved, and goes to its default spot.
    var clickGuiPanels: MutableMap<String, ClickGuiPanelState> = mutableMapOf(),
)

/**
 * One Chat Regex rule: when a chat line matches [pattern] - plain text, or a regular expression
 * with [regex] - it can show [text] on screen (the chat line itself if blank) and play [sound].
 * The text's position is its center as a fraction of the screen, its size a percent of normal
 * text, and the sound's volume and pitch percents. [id] tells rules apart, even identical ones.
 */
data class ChatRegexRule(
    var id: String = java.util.UUID.randomUUID().toString(),
    var enabled: Boolean = true,
    var pattern: String = "",
    var regex: Boolean = false,
    var matchCase: Boolean = false,
    var showText: Boolean = true,
    var text: String = "",
    var color: Int = 0xFFFFFFFF.toInt(),
    var x: Float = DEFAULT_KEY_NOTIFICATION_X,
    var y: Float = 0.25f,
    var size: Int = DEFAULT_CHAT_REGEX_SIZE,
    var seconds: Int = DEFAULT_KEY_NOTIFICATION_SECONDS,
    var playSound: Boolean = true,
    var sound: String = DEFAULT_KEY_SOUND,
    var volume: Int = DEFAULT_SOUND_PERCENT,
    var pitch: Int = DEFAULT_SOUND_PERCENT,
)

const val DEFAULT_CHAT_REGEX_SIZE = 200

/** A click GUI column's saved position, in the GUI's own fixed-scale pixels. */
data class ClickGuiPanelState(var x: Int = 0, var y: Int = 0, var extended: Boolean = true)

const val DEFAULT_MAP_ELEMENT_SIZE = 100
const val MIN_MAP_ELEMENT_SIZE = 50
const val MAX_MAP_ELEMENT_SIZE = 200
const val DEFAULT_STAR_MOB_ESP_COLOR = 0xFFC21A
const val OPAQUE_ALPHA = 0xFF
const val DEFAULT_CROESUS_TEXT_COLOR = 0xFFFFFFFF.toInt()
const val DEFAULT_CROESUS_WARNING_COLOR = 0xFFFF2020.toInt()
const val DEFAULT_CROESUS_WARNING_AT = 55
const val CROESUS_CHEST_LIMIT = 60
const val DEFAULT_HUD_BACKGROUND_COLOR = 0x90000000.toInt()
const val DEFAULT_PROFIT_ITEMS_SHOWN = 12
const val MAX_PROFIT_ITEMS_SHOWN = 40
// The Profit Tracker's drops, first in this order until they're dragged around: the ones that matter most from M5.
val DEFAULT_PROFIT_ORDER = listOf("Third Master Star", "Enchanted Book (Legion I)", "Wither Essence", "Undead Essence", "Shadow Fury")
const val DEFAULT_OUTLINE_COLOR = 0xFF000000.toInt()
const val DEFAULT_MAP_INFO_TEXT_COLOR = 0xFFFFFFFF.toInt()
// Pink, like the fairy room on the map, and a see-through version to fill the door with.
const val DEFAULT_FAIRY_DOOR_OUTLINE_COLOR = 0xFFFF6EC7.toInt()
const val DEFAULT_FAIRY_DOOR_FILL_COLOR = 0x50FF6EC7
const val DEFAULT_FAIRY_DOOR_ESP_WIDTH = 2
const val DEFAULT_WITHER_DOOR_OUTLINE_COLOR = 0xFFFFFFFF.toInt()
const val DEFAULT_WITHER_DOOR_FILL_COLOR = 0x50FFFFFF
const val MIN_DOOR_ESP_COUNT = 1
const val MAX_DOOR_ESP_COUNT = 10
const val LEAP_MODE_NORMAL = 0
const val LEAP_MODE_EASY = 1
const val LEAP_MODE_AUTO = 2
const val MIN_ESP_WIDTH = 1
const val MAX_ESP_WIDTH = 10
const val DEFAULT_FILL_COMPLETED_COLOR = 0xFF2E96DC.toInt()
const val DEFAULT_MAP_BACKGROUND_COLOR = 0xB0080B10.toInt()
const val DEFAULT_AIM_ASSIST_STRENGTH = 50
const val DEFAULT_KEY_NOTIFICATION_X = 0.5f
const val DEFAULT_KEY_NOTIFICATION_Y = 0.3f
const val DEFAULT_KEY_NOTIFICATION_SIZE = 250
const val MIN_LEAP_MENU_SCALE = 50
const val MAX_LEAP_MENU_SCALE = 200

// How small and big the Croesus count and the Map Info can be made, as a scale.
const val MIN_HUD_SCALE = 0.5f
const val MAX_HUD_SCALE = 3f

const val MIN_KEY_NOTIFICATION_SIZE = 50
const val MAX_KEY_NOTIFICATION_SIZE = 500
const val DEFAULT_KEY_NOTIFICATION_SECONDS = 2
const val MIN_KEY_NOTIFICATION_SECONDS = 1
const val MAX_KEY_NOTIFICATION_SECONDS = 10
const val DEFAULT_WITHER_KEY_COLOR = 0xFFC8C8C8.toInt()
const val DEFAULT_BLOOD_KEY_COLOR = 0xFFFF5555.toInt()
const val DEFAULT_INSTACLEAR_MESSAGE = "Instacleared"
const val DEFAULT_INSTACLEAR_COLOR = 0xFFFF5555.toInt()
const val DEFAULT_INSTACLEAR_SECONDS = 3
const val DEFAULT_INSTACLEAR_SOUND = "minecraft:block.note_block.pling"
const val DEFAULT_CHAT_PING_SOUND = "minecraft:entity.experience_orb.pickup"
const val DEFAULT_BLOOD_TIMER_X = 0.5f
const val DEFAULT_BLOOD_TIMER_Y = 0.6f
const val DEFAULT_BLOOD_TIMER_SIZE = 150
const val DEFAULT_BLOOD_TIMER_COLOR = 0xFFFF5555.toInt()
const val DEFAULT_BLOOD_WARNING_SECONDS = 3
const val MIN_BLOOD_WARNING_SECONDS = 1
const val MAX_BLOOD_WARNING_SECONDS = 5
const val DEFAULT_BLOOD_KILL_SECONDS = 20
const val MIN_BLOOD_KILL_SECONDS = 10
const val MAX_BLOOD_KILL_SECONDS = 30
const val DEFAULT_BLOOD_WARNING_MESSAGE = "Return to Blood!"
const val DEFAULT_BLOOD_WARNING_COLOR = 0xFFFFAA00.toInt()
const val DEFAULT_DOORMAN = "Healer"
const val DEFAULT_DOORMAN_READY_COLOR = 0xFF55FF55.toInt()
const val DEFAULT_BLOOD_DONE_MESSAGE = "Kill Mobs!"

// The Kill Alert's first default, saved into configs before it changed; read as the new one.
private const val OLD_BLOOD_DONE_MESSAGE = "20s Since Blood!"
const val DEFAULT_BLOOD_DONE_COLOR = 0xFFFF5555.toInt()
const val BLOOD_MESSAGE_MAX_LENGTH = 40
const val DEFAULT_AUTO_CROESUS_DELAY = 400
const val MIN_AUTO_CROESUS_DELAY = 150
const val MAX_AUTO_CROESUS_DELAY = 1000
const val DEFAULT_AUTO_CROESUS_RANDOM_DELAY = 100
const val MIN_AUTO_CROESUS_RANDOM_DELAY = 1
const val MAX_AUTO_CROESUS_RANDOM_DELAY = 500
const val DEFAULT_AUTO_CROESUS_KEY_EXTRA = 100
const val MAX_AUTO_CROESUS_KEY_EXTRA = 1000
const val DEFAULT_KISMET_KEEP_ABOVE = 5
const val MAX_KISMET_KEEP_ABOVE = 100
const val DEFAULT_KEY_SOUND = "minecraft:block.note_block.pling"
const val DEFAULT_SOUND_PERCENT = 100
const val MAX_SOUND_VOLUME = 100
const val MIN_SOUND_PITCH = 50
const val MAX_SOUND_PITCH = 200
const val DEFAULT_M5_SHITTERS_URL = "https://jsonhosting.com/api/json/e7619cc9/raw"
const val MIN_CUSTOM_FOV = 110
const val MAX_CUSTOM_FOV = 180
const val DEFAULT_CUSTOM_FOV = 120
const val MIN_AIM_ASSIST_STRENGTH = 1
const val MAX_AIM_ASSIST_STRENGTH = 100


/**
 * One user-configured "press [keyCode], run [command]" binding. [keyCode] is a raw GLFW
 * keysym (see [net.minecraft.client.util.InputUtil.Type.KEYSYM]); -1 means "not bound yet"
 * (a freshly-added row before the player has pressed a key for it). [command] is sent
 * exactly as typed - a leading "/" is treated as a real command (e.g. "/pc gg"), anything
 * else as plain chat.
 */
data class CustomKeybind(var command: String = "", var keyCode: Int = -1)

/**
 * Loads/saves [ModConfigData] as JSON under the Fabric config directory. The API key is
 * a personal secret from developer.hypixel.net — it lives only in this local file
 * (already covered by .gitignore) and is never bundled, hardcoded, or transmitted
 * anywhere except in requests to api.hypixel.net.
 */
object ModConfig {
    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val path: Path = FabricLoader.getInstance().configDir.resolve("frost.json")

    // The mod used to be called "Dungeon Stats" - migrate a config saved under its old
    // filename once, so renaming the mod doesn't silently lose an already-saved API key.
    private val legacyPath: Path = FabricLoader.getInstance().configDir.resolve("dungeonstats.json")

    private var cached: ModConfigData? = null

    fun get(): ModConfigData {
        cached?.let { return it }
        val loaded = if (Files.exists(path)) {
            readFrom(path) ?: ModConfigData()
        } else if (Files.exists(legacyPath)) {
            (readFrom(legacyPath) ?: ModConfigData()).also { save(it) }
        } else {
            ModConfigData()
        }
        if (splitSpiritPet(loaded)) save(loaded)
        cached = loaded
        return loaded
    }

    /** The Spirit pet used to be one drop, and is now an Epic and a Legendary one. If it was
     * ignored, both are. True if anything changed. */
    private fun splitSpiritPet(config: ModConfigData): Boolean {
        val seen = config.croesusSeenDrops.remove(com.frost.dungeon.CroesusDrops.OLD_SPIRIT)
        if (!config.croesusIgnoredDrops.remove(com.frost.dungeon.CroesusDrops.OLD_SPIRIT)) return seen
        config.croesusIgnoredDrops += listOf(com.frost.dungeon.CroesusDrops.SPIRIT_EPIC, com.frost.dungeon.CroesusDrops.SPIRIT_LEGENDARY)
        return true
    }

    private fun readFrom(file: Path): ModConfigData? = try {
        Files.newBufferedReader(file).use { gson.fromJson(it, ModConfigData::class.java) }
    } catch (e: Exception) {
        null
    }

    fun save(config: ModConfigData) {
        cached = config
        Files.createDirectories(path.parent)
        Files.newBufferedWriter(path).use { gson.toJson(config, it) }
    }

    /** Cheat mode shows and allows the features against Hypixel's rules; Legit hides them and keeps them off. */
    fun isCheatMode(): Boolean = get().cheatMode
    fun setCheatMode(enabled: Boolean) = update { it.cheatMode = enabled }

    fun setApiKey(key: String) {
        val config = get()
        config.hypixelApiKey = key
        save(config)
    }

    /** A room nobody's customized yet is worth exactly as much as any other (1.0), not 0 -
     * weights only ever make a room worth MORE or LESS relative to that neutral default. */
    fun getRoomWeight(roomName: String): Double = get().roomWeights[roomName] ?: 1.0

    /** Merges every entry in [weights] into the saved config with a single file write,
     * rather than one write per room - a whole category screen's worth of edits (up to 93
     * rooms for 1x1) shouldn't mean 93 disk writes on close. */
    fun setRoomWeights(weights: Map<String, Double>) {
        val config = get()
        config.roomWeights.putAll(weights)
        save(config)
    }

    /** /frost roomweights reset - replaces the whole map wholesale (not a merge, unlike
     * [setRoomWeights]) with [DEFAULT_ROOM_WEIGHTS], so a room customized away from default
     * and then removed from DEFAULT_ROOM_WEIGHTS in some future update doesn't linger. */
    fun resetRoomWeightsToDefault() {
        val config = get()
        config.roomWeights = DEFAULT_ROOM_WEIGHTS.toMutableMap()
        save(config)
    }

    fun setChatAnnounceChannel(channel: String) {
        val config = get()
        config.chatAnnounceChannel = channel
        save(config)
    }

    fun markWelcomeSeen() {
        val config = get()
        config.hasSeenWelcome = true
        save(config)
    }

    fun isDungeonContributionsEnabled(): Boolean = get().dungeonContributionsEnabled
    fun setDungeonContributionsEnabled(enabled: Boolean) {
        val config = get()
        config.dungeonContributionsEnabled = enabled
        save(config)
    }


    fun isKeybindsEnabled(): Boolean = get().keybindsEnabled
    fun setKeybindsEnabled(enabled: Boolean) {
        val config = get()
        config.keybindsEnabled = enabled
        save(config)
    }

    fun isSpotifyLinkEnabled(): Boolean = get().spotifyLinkEnabled
    fun setSpotifyLinkEnabled(enabled: Boolean) {
        val config = get()
        config.spotifyLinkEnabled = enabled
        save(config)
    }

    fun setSpotifyJamLink(link: String?) {
        val config = get()
        config.spotifyJamLink = link
        save(config)
    }

    fun isSpotifyJamReplyEnabled(): Boolean = get().spotifyJamReplyEnabled
    fun setSpotifyJamReplyEnabled(enabled: Boolean) {
        val config = get()
        config.spotifyJamReplyEnabled = enabled
        save(config)
    }


    // Columns are saved under the layout they belong to. When the columns were regrouped into Visual,
    // Gameplay, QoL, Chat and Misc, the old positions would have put the new columns on top of each
    // other, so every column starts again from its default spot.
    private const val PANEL_LAYOUT = "v2/"

    fun getClickGuiPanel(name: String): ClickGuiPanelState? = get().clickGuiPanels[PANEL_LAYOUT + name]
    fun setClickGuiPanel(name: String, x: Int, y: Int, extended: Boolean) {
        val config = get()
        config.clickGuiPanels[PANEL_LAYOUT + name] = ClickGuiPanelState(x, y, extended)
        save(config)
    }

    fun isLimitRoomNamesEnabled(): Boolean = get().limitRoomNamesEnabled
    fun setLimitRoomNamesEnabled(enabled: Boolean) {
        val config = get()
        config.limitRoomNamesEnabled = enabled
        save(config)
    }

    fun isRoomNameShown(roomType: String): Boolean = roomType !in get().hiddenRoomNameTypes
    fun setRoomNameShown(roomType: String, shown: Boolean) {
        val config = get()
        if (shown) config.hiddenRoomNameTypes.remove(roomType) else config.hiddenRoomNameTypes.add(roomType)
        save(config)
    }

    fun isBloodRushPathEnabled(): Boolean = get().bloodRushPathEnabled
    fun setBloodRushPathEnabled(enabled: Boolean) {
        val config = get()
        config.bloodRushPathEnabled = enabled
        save(config)
    }

    fun isNoammDataEnabled(): Boolean = get().noammDataEnabled
    fun setNoammDataEnabled(enabled: Boolean) = update { it.noammDataEnabled = enabled }

    fun isStarMobsEnabled(): Boolean = get().starMobsEnabled
    fun setStarMobsEnabled(enabled: Boolean) {
        val config = get()
        config.starMobsEnabled = enabled
        save(config)
    }

    /** The Funny Map feature in the menu. Off is what makes Dungeon Map legit. */
    fun isFunnyModeEnabled(): Boolean = !get().funnyMapLegit && isCheatMode()
    fun setFunnyModeEnabled(enabled: Boolean) {
        val config = get()
        config.funnyMapLegit = !enabled
        save(config)
    }

    fun isMapCycleHelperEnabled(): Boolean = get().mapCycleHelperEnabled && isCheatMode()
    fun setMapCycleHelperEnabled(enabled: Boolean) = update { it.mapCycleHelperEnabled = enabled }
    fun isMapCycleEnabled(): Boolean = get().mapCycleEnabled
    fun setMapCycleEnabled(enabled: Boolean) = update { it.mapCycleEnabled = enabled }
    fun isMapCycleTwoRoom(): Boolean = get().mapCycleTwoRoom
    fun setMapCycleTwoRoom(enabled: Boolean) = update { it.mapCycleTwoRoom = enabled }
    fun isMapCyclePossibleTwoRoom(): Boolean = get().mapCyclePossibleTwoRoom
    fun setMapCyclePossibleTwoRoom(enabled: Boolean) = update { it.mapCyclePossibleTwoRoom = enabled }
    fun isMapCycleThreeRoom(): Boolean = get().mapCycleThreeRoom
    fun setMapCycleThreeRoom(enabled: Boolean) = update { it.mapCycleThreeRoom = enabled }
    fun isMapCyclePossibleThreeRoom(): Boolean = get().mapCyclePossibleThreeRoom
    fun setMapCyclePossibleThreeRoom(enabled: Boolean) = update { it.mapCyclePossibleThreeRoom = enabled }
    fun isAnnounceBloodRushEnabled(): Boolean = get().announceBloodRushEnabled
    fun setAnnounceBloodRushEnabled(enabled: Boolean) = update { it.announceBloodRushEnabled = enabled }
    fun isAutoPartyEnabled(): Boolean = get().autoPartyEnabled
    /** Auto Party isn't a cheat, so in Legit mode it runs on its own; in Cheat mode it's a setting of Map Cycle Helper. */
    fun isAutoPartyActive(): Boolean = isAutoPartyEnabled() && (!isCheatMode() || isMapCycleHelperEnabled())
    fun setAutoPartyEnabled(enabled: Boolean) = update { it.autoPartyEnabled = enabled }
    fun getAutoPartyKey(): Int = get().autoPartyKey
    fun setAutoPartyKey(keyCode: Int) = update { it.autoPartyKey = keyCode }
    fun getAutoPartyCommand(): String = get().autoPartyCommand.orEmpty()
    fun setAutoPartyCommand(command: String) = update { it.autoPartyCommand = command }
    fun getAutoPartyNames(): List<String> = get().autoPartyNames.orEmpty().toList()
    fun setAutoPartyNames(names: List<String>) = update { it.autoPartyNames = names.toMutableList() }

    fun isPartyFinderWarnEnabled(): Boolean = get().partyFinderWarnEnabled
    fun setPartyFinderWarnEnabled(enabled: Boolean) = update { it.partyFinderWarnEnabled = enabled }
    fun isPfWarnMurkbat(): Boolean = get().pfWarnMurkbat
    fun setPfWarnMurkbat(enabled: Boolean) = update { it.pfWarnMurkbat = enabled }
    fun isPfWarnPrince(): Boolean = get().pfWarnPrince
    fun setPfWarnPrince(enabled: Boolean) = update { it.pfWarnPrince = enabled }
    fun isPfWarnFolf(): Boolean = get().pfWarnFolf
    fun setPfWarnFolf(enabled: Boolean) = update { it.pfWarnFolf = enabled }
    fun isPfWarnArmor(): Boolean = get().pfWarnArmor
    fun setPfWarnArmor(enabled: Boolean) = update { it.pfWarnArmor = enabled }
    fun isPfWarnSpirit(): Boolean = get().pfWarnSpirit
    fun setPfWarnSpirit(enabled: Boolean) = update { it.pfWarnSpirit = enabled }
    fun isPfWarnCompletions(): Boolean = get().pfWarnCompletions
    fun setPfWarnCompletions(enabled: Boolean) = update { it.pfWarnCompletions = enabled }
    fun isPfWarnShitter(): Boolean = get().pfWarnShitter
    fun setPfWarnShitter(enabled: Boolean) = update { it.pfWarnShitter = enabled }

    fun isM5AutoUltEnabled(): Boolean = get().m5AutoUltEnabled && isCheatMode()
    fun setM5AutoUltEnabled(enabled: Boolean) {
        val config = get()
        config.m5AutoUltEnabled = enabled
        save(config)
    }

    fun isLeapMenuEnabled(): Boolean = get().leapMenuEnabled
    fun setLeapMenuEnabled(enabled: Boolean) = update { it.leapMenuEnabled = enabled }
    fun isLeapMenuClassFixEnabled(): Boolean = get().leapMenuClassFix
    fun setLeapMenuClassFixEnabled(enabled: Boolean) = update { it.leapMenuClassFix = enabled }
    fun getLeapMenuSort(): Int = get().leapMenuSort
    fun setLeapMenuSort(index: Int) = update { it.leapMenuSort = index }
    fun getLeapMenuScale(): Int = get().leapMenuScale.coerceIn(MIN_LEAP_MENU_SCALE, MAX_LEAP_MENU_SCALE)
    fun setLeapMenuScale(percent: Int) = update { it.leapMenuScale = percent }
    fun isLeapMenuKeysEnabled(): Boolean = get().leapMenuKeys
    fun setLeapMenuKeysEnabled(enabled: Boolean) = update { it.leapMenuKeys = enabled }
    fun isLeapAnnounceEnabled(): Boolean = get().leapAnnounce
    fun setLeapAnnounceEnabled(enabled: Boolean) = update { it.leapAnnounce = enabled }
    /** Easy leap mode, Blood Rush Helper's doorman layout: off in Auto mode, which takes its place. */
    fun isBloodRushHelperEnabled(): Boolean = get().bloodRushHelper && !isAutoLeapEnabled()
    fun setBloodRushHelperEnabled(enabled: Boolean) = update { it.bloodRushHelper = enabled }

    /** The doorman's class - Healer if what's saved isn't one of the five. */
    fun getBloodRushDoorman(): String = com.frost.party.PartyClassRules.CLASSES.firstOrNull { it.equals(get().bloodRushDoorman.trim(), ignoreCase = true) } ?: DEFAULT_DOORMAN
    fun setBloodRushDoorman(text: String) = update { it.bloodRushDoorman = text.trim() }
    /** /ft leaporder's names, in corner order: empty when it isn't set. */
    fun getLeapOrder(): List<String> = get().leapOrder.orEmpty()
    fun setLeapOrder(names: List<String>) = update { it.leapOrder = names.ifEmpty { null } }
    fun isBloodRushDoorHighlightEnabled(): Boolean = get().bloodRushDoorHighlight
    fun setBloodRushDoorHighlightEnabled(enabled: Boolean) = update { it.bloodRushDoorHighlight = enabled }
    fun getBloodRushDoorColor(): Int = get().bloodRushDoorColor
    fun setBloodRushDoorColor(argb: Int) {
        get().bloodRushDoorColor = argb
    }

    fun getLeapFixTimeout(): Int =
        get().leapFixTimeout.coerceIn(com.frost.dungeon.LeapFixRules.MIN_TIMEOUT_TICKS, com.frost.dungeon.LeapFixRules.MAX_TIMEOUT_TICKS)
    fun setLeapFixTimeout(ticks: Int) = update { it.leapFixTimeout = ticks }

    fun isAutoLeapEnabled(): Boolean = get().autoLeapEnabled && isCheatMode()
    fun setAutoLeapEnabled(enabled: Boolean) = update { it.autoLeapEnabled = enabled }

    /** The Leap Menu's Leap Mode: [LEAP_MODE_NORMAL], [LEAP_MODE_EASY] (Blood Rush Helper's doorman
     * layout) or [LEAP_MODE_AUTO] (Auto Leap, a cheat, so only in Cheat mode). */
    fun getLeapMode(): Int = when {
        isAutoLeapEnabled() -> LEAP_MODE_AUTO
        isBloodRushHelperEnabled() -> LEAP_MODE_EASY
        else -> LEAP_MODE_NORMAL
    }

    /** Sets the Leap Mode, one of them on and the others off. Auto in Legit mode is Normal instead. */
    fun setLeapMode(mode: Int) = update {
        val chosen = if (mode == LEAP_MODE_AUTO && !isCheatMode()) LEAP_MODE_NORMAL else mode
        it.bloodRushHelper = chosen == LEAP_MODE_EASY
        it.autoLeapEnabled = chosen == LEAP_MODE_AUTO
    }

    fun isLeapFixEnabled(): Boolean = get().leapFixEnabled && isCheatMode()
    fun setLeapFixEnabled(enabled: Boolean) {
        val config = get()
        config.leapFixEnabled = enabled
        save(config)
    }

    fun isStarMobEspFilled(): Boolean = get().starMobEspFilled
    fun setStarMobEspFilled(filled: Boolean) {
        val config = get()
        config.starMobEspFilled = filled
        save(config)
    }

    fun getBossMapKey(): Int = get().bossMapKey
    fun setBossMapKey(keyCode: Int) = update { it.bossMapKey = keyCode }

    fun getFunnyMapModeKey(): Int = get().funnyMapModeKey
    fun setFunnyMapModeKey(keyCode: Int) {
        val config = get()
        config.funnyMapModeKey = keyCode
        save(config)
    }

    /** Clamped on read, so a hand-edited value in frost.json can't make these absurdly large. */
    fun getFunnyMapHeadSize(): Int = get().funnyMapHeadSize.coerceIn(MIN_MAP_ELEMENT_SIZE, MAX_MAP_ELEMENT_SIZE)
    fun setFunnyMapHeadSize(size: Int) {
        val config = get()
        config.funnyMapHeadSize = size
        save(config)
    }

    fun getFunnyMapTextSize(): Int = get().funnyMapTextSize.coerceIn(MIN_MAP_ELEMENT_SIZE, MAX_MAP_ELEMENT_SIZE)
    fun setFunnyMapTextSize(size: Int) {
        val config = get()
        config.funnyMapTextSize = size
        save(config)
    }

    fun isStarMobEspEnabled(): Boolean = get().starMobEspEnabled && isCheatMode()
    fun setStarMobEspEnabled(enabled: Boolean) {
        val config = get()
        config.starMobEspEnabled = enabled
        save(config)
    }

    /** The color pickers' setters only change the color in memory, as they run on every step of a
     * drag. [saveCurrent] writes it once the drag ends. */
    fun saveCurrent() = save(get())

    fun getStarMobEspColor(): Int = (get().starMobEspAlpha.coerceIn(0, OPAQUE_ALPHA) shl 24) or (get().starMobEspColor and 0xFFFFFF)
    fun setStarMobEspColor(argb: Int) {
        val config = get()
        config.starMobEspColor = argb and 0xFFFFFF
        config.starMobEspAlpha = argb ushr 24
    }

    fun isFillCompletedRoomsEnabled(): Boolean = get().fillCompletedRoomsEnabled
    fun setFillCompletedRoomsEnabled(enabled: Boolean) {
        val config = get()
        config.fillCompletedRoomsEnabled = enabled
        save(config)
    }

    fun getFilledRoomTypes(): Set<String> = get().fillCompletedRoomTypes
    fun isRoomTypeFilled(roomType: String): Boolean = roomType in get().fillCompletedRoomTypes
    fun setRoomTypeFilled(roomType: String, filled: Boolean) {
        val config = get()
        if (filled) config.fillCompletedRoomTypes.add(roomType) else config.fillCompletedRoomTypes.remove(roomType)
        save(config)
    }

    /** Null until the Map Info's been placed on its own, when it follows the map. */
    fun getMapInfoPlacement(): Triple<Int, Int, Float>? = get().takeIf { it.mapInfoX >= 0 }?.let {
        Triple(it.mapInfoX, it.mapInfoY, it.mapInfoScale.coerceIn(MIN_HUD_SCALE, MAX_HUD_SCALE))
    }
    fun setMapInfoPlacement(x: Int, y: Int, scale: Float) = update {
        it.mapInfoX = x
        it.mapInfoY = y
        it.mapInfoScale = scale
    }

    fun isMapInfoPuzzlesEnabled(): Boolean = get().mapInfoPuzzlesEnabled
    fun setMapInfoPuzzlesEnabled(enabled: Boolean) = update { it.mapInfoPuzzlesEnabled = enabled }

    fun isBossPortalEnabled(): Boolean = get().bossPortalEnabled
    fun setBossPortalEnabled(enabled: Boolean) = update { it.bossPortalEnabled = enabled }

    fun isTotalSecretsEnabled(): Boolean = get().totalSecretsEnabled
    fun setTotalSecretsEnabled(enabled: Boolean) {
        val config = get()
        config.totalSecretsEnabled = enabled
        save(config)
    }

    fun getFillCompletedColor(): Int = get().fillCompletedColor
    fun setFillCompletedColor(argb: Int) {
        get().fillCompletedColor = argb
    }

    fun getMapRoomColors(): Map<String, Int> = get().mapRoomColors
    fun getMapRoomColor(type: String): Int =
        get().mapRoomColors[type] ?: com.frost.gui.map.MapPainter.defaultRoomColor(getMapStyle(), type)

    /** In memory only, like the other color pickers. Picking the style's own color forgets the choice. */
    fun setMapRoomColor(type: String, argb: Int) {
        val colors = get().mapRoomColors
        if (argb == com.frost.gui.map.MapPainter.defaultRoomColor(getMapStyle(), type)) colors.remove(type) else colors[type] = argb
    }

    fun resetMapRoomColors() = update { it.mapRoomColors.clear() }

    fun getMapOutlineMode(): Int = get().mapOutlineMode
    fun setMapOutlineMode(index: Int) = update { it.mapOutlineMode = index }
    fun getMapOutlineOverride(): Int? = get().mapOutlineColor
    fun getMapOutlineColor(): Int = get().mapOutlineColor ?: com.frost.gui.map.MapPainter.defaultOutlineColor(getMapStyle())
    fun setMapOutlineColor(argb: Int) {
        get().mapOutlineColor = argb.takeIf { it != com.frost.gui.map.MapPainter.defaultOutlineColor(getMapStyle()) }
    }

    fun getMapInfoBackgroundOverride(): Int? = get().mapInfoBackgroundColor
    fun getMapInfoBackgroundColor(): Int = get().mapInfoBackgroundColor ?: getMapBackgroundColor()
    /** Picking the map's own background goes back to following it. */
    fun setMapInfoBackgroundColor(argb: Int) {
        get().mapInfoBackgroundColor = argb.takeIf { it != getMapBackgroundColor() }
    }
    fun isMapInfoOutlineEnabled(): Boolean = get().mapInfoOutline
    fun setMapInfoOutlineEnabled(enabled: Boolean) = update { it.mapInfoOutline = enabled }
    fun getMapInfoOutlineColor(): Int = get().mapInfoOutlineColor
    fun setMapInfoOutlineColor(argb: Int) {
        get().mapInfoOutlineColor = argb
    }
    fun getMapInfoTextColor(): Int = get().mapInfoTextColor
    fun setMapInfoTextColor(argb: Int) {
        get().mapInfoTextColor = argb
    }

    /** The map background chosen in the menu, or null for the Map Style's own. Frost's own color
     * stands for none chosen, as that's what it was saved as before every style could be changed. */
    fun getMapBackgroundOverride(): Int? = get().mapBackgroundColor.takeIf { it != DEFAULT_MAP_BACKGROUND_COLOR }
    fun getMapBackgroundColor(): Int = getMapBackgroundOverride() ?: com.frost.gui.map.MapPainter.defaultBackgroundColor(getMapStyle())

    /** In memory only, like the other color pickers. Picking the style's own color forgets the choice. */
    fun setMapBackgroundColor(argb: Int) {
        val own = com.frost.gui.map.MapPainter.defaultBackgroundColor(getMapStyle())
        get().mapBackgroundColor = if (argb == own) DEFAULT_MAP_BACKGROUND_COLOR else argb
    }

    const val FAVORITE_COLOR_SLOTS = 4

    fun getFavoriteColor(slot: Int): Int? = get().favoriteColors[slot]
    fun setFavoriteColor(slot: Int, argb: Int) {
        val config = get()
        config.favoriteColors[slot] = argb
        save(config)
    }

    fun isFairyDoorEspEnabled(): Boolean = get().fairyDoorEspEnabled && isCheatMode()
    fun setFairyDoorEspEnabled(enabled: Boolean) {
        val config = get()
        config.fairyDoorEspEnabled = enabled
        save(config)
    }

    fun isFairyDoorEspFilled(): Boolean = get().fairyDoorEspFilled
    fun setFairyDoorEspFilled(filled: Boolean) = update { it.fairyDoorEspFilled = filled }
    fun getFairyDoorEspWidth(): Int = get().fairyDoorEspWidth.coerceIn(MIN_ESP_WIDTH, MAX_ESP_WIDTH)
    fun setFairyDoorEspWidth(width: Int) = update { it.fairyDoorEspWidth = width }
    fun getFairyDoorEspOutlineColor(): Int = get().fairyDoorEspOutlineColor
    fun setFairyDoorEspOutlineColor(argb: Int) {
        get().fairyDoorEspOutlineColor = argb
    }
    fun getFairyDoorEspFillColor(): Int = get().fairyDoorEspFillColor
    fun setFairyDoorEspFillColor(argb: Int) {
        get().fairyDoorEspFillColor = argb
    }
    fun isFairyDoorEspNearOnly(): Boolean = get().fairyDoorEspNearOnly
    fun setFairyDoorEspNearOnly(nearOnly: Boolean) = update { it.fairyDoorEspNearOnly = nearOnly }
    fun isDoorEspWither(): Boolean = get().doorEspWither ?: false
    fun setDoorEspWither(on: Boolean) = update { it.doorEspWither = on }
    fun isDoorEspFairyEnter(): Boolean = get().doorEspFairyEnter ?: true
    fun setDoorEspFairyEnter(on: Boolean) = update { it.doorEspFairyEnter = on }
    fun isDoorEspFairyExit(): Boolean = get().doorEspFairyExit ?: true
    fun setDoorEspFairyExit(on: Boolean) = update { it.doorEspFairyExit = on }
    fun isDoorEspWitherFilled(): Boolean = get().doorEspWitherFilled ?: true
    fun setDoorEspWitherFilled(filled: Boolean) = update { it.doorEspWitherFilled = filled }
    fun getDoorEspWitherWidth(): Int = (get().doorEspWitherWidth ?: DEFAULT_FAIRY_DOOR_ESP_WIDTH).coerceIn(MIN_ESP_WIDTH, MAX_ESP_WIDTH)
    fun setDoorEspWitherWidth(width: Int) = update { it.doorEspWitherWidth = width }
    fun getDoorEspWitherOutlineColor(): Int = get().doorEspWitherOutlineColor ?: DEFAULT_WITHER_DOOR_OUTLINE_COLOR
    fun setDoorEspWitherOutlineColor(argb: Int) {
        get().doorEspWitherOutlineColor = argb
    }
    fun getDoorEspWitherFillColor(): Int = get().doorEspWitherFillColor ?: DEFAULT_WITHER_DOOR_FILL_COLOR
    fun setDoorEspWitherFillColor(argb: Int) {
        get().doorEspWitherFillColor = argb
    }
    fun getDoorEspWitherCount(): Int = (get().doorEspWitherCount ?: MAX_DOOR_ESP_COUNT).coerceIn(MIN_DOOR_ESP_COUNT, MAX_DOOR_ESP_COUNT)
    fun setDoorEspWitherCount(count: Int) = update { it.doorEspWitherCount = count }
    fun isDoorEspEnterFilled(): Boolean = get().doorEspEnterFilled ?: true
    fun setDoorEspEnterFilled(filled: Boolean) = update { it.doorEspEnterFilled = filled }
    fun getDoorEspEnterWidth(): Int = (get().doorEspEnterWidth ?: DEFAULT_FAIRY_DOOR_ESP_WIDTH).coerceIn(MIN_ESP_WIDTH, MAX_ESP_WIDTH)
    fun setDoorEspEnterWidth(width: Int) = update { it.doorEspEnterWidth = width }
    fun getDoorEspEnterOutlineColor(): Int = get().doorEspEnterOutlineColor ?: DEFAULT_FAIRY_DOOR_OUTLINE_COLOR
    fun setDoorEspEnterOutlineColor(argb: Int) {
        get().doorEspEnterOutlineColor = argb
    }
    fun getDoorEspEnterFillColor(): Int = get().doorEspEnterFillColor ?: DEFAULT_FAIRY_DOOR_FILL_COLOR
    fun setDoorEspEnterFillColor(argb: Int) {
        get().doorEspEnterFillColor = argb
    }

    fun isLagTimeEnabled(): Boolean = get().lagTimeEnabled
    fun setLagTimeEnabled(enabled: Boolean) = update { it.lagTimeEnabled = enabled }

    fun isCustomFovEnabled(): Boolean = get().customFovEnabled
    fun setCustomFovEnabled(enabled: Boolean) = update { it.customFovEnabled = enabled }
    fun getCustomFov(): Int = get().customFov.coerceIn(MIN_CUSTOM_FOV, MAX_CUSTOM_FOV)
    fun setCustomFov(fov: Int) = update { it.customFov = fov.coerceIn(MIN_CUSTOM_FOV, MAX_CUSTOM_FOV) }

    fun isAutoUpdateEnabled(): Boolean = get().autoUpdateEnabled
    fun setAutoUpdateEnabled(enabled: Boolean) = update { it.autoUpdateEnabled = enabled }
    fun isAutoUpdateReleases(): Boolean = get().autoUpdateReleases
    fun setAutoUpdateReleases(enabled: Boolean) = update { it.autoUpdateReleases = enabled }
    fun isAutoUpdateBetas(): Boolean = get().autoUpdateBetas
    fun setAutoUpdateBetas(enabled: Boolean) = update { it.autoUpdateBetas = enabled }

    fun isMimicEnabled(): Boolean = get().mimicEnabled
    fun setMimicEnabled(enabled: Boolean) = update { it.mimicEnabled = enabled }

    fun isMimicMessageEnabled(): Boolean = get().mimicMessageEnabled
    fun setMimicMessageEnabled(enabled: Boolean) = update { it.mimicMessageEnabled = enabled }

    fun isPrinceMessageEnabled(): Boolean = get().princeMessageEnabled
    fun setPrinceMessageEnabled(enabled: Boolean) = update { it.princeMessageEnabled = enabled }

    fun isBatMessageEnabled(): Boolean = get().batMessageEnabled
    fun setBatMessageEnabled(enabled: Boolean) = update { it.batMessageEnabled = enabled }

    fun isAutoRefillEnabled(): Boolean = get().autoRefillEnabled
    fun setAutoRefillEnabled(enabled: Boolean) = update { it.autoRefillEnabled = enabled }
    fun isAutoRefillPearls(): Boolean = get().autoRefillPearls
    fun setAutoRefillPearls(enabled: Boolean) = update { it.autoRefillPearls = enabled }
    fun isAutoRefillSuperboom(): Boolean = get().autoRefillSuperboom
    fun setAutoRefillSuperboom(enabled: Boolean) = update { it.autoRefillSuperboom = enabled }

    fun isPuzzleDoneEnabled(): Boolean = get().puzzleDoneEnabled
    fun setPuzzleDoneEnabled(enabled: Boolean) = update { it.puzzleDoneEnabled = enabled }
    fun isPuzzleDoneBlaze(): Boolean = get().puzzleDoneBlaze
    fun setPuzzleDoneBlaze(enabled: Boolean) = update { it.puzzleDoneBlaze = enabled }
    fun isPuzzleDoneTicTacToe(): Boolean = get().puzzleDoneTicTacToe
    fun setPuzzleDoneTicTacToe(enabled: Boolean) = update { it.puzzleDoneTicTacToe = enabled }
    fun isPuzzleDoneCreeperBeams(): Boolean = get().puzzleDoneCreeperBeams
    fun setPuzzleDoneCreeperBeams(enabled: Boolean) = update { it.puzzleDoneCreeperBeams = enabled }

    fun isBloodTimerEnabled(): Boolean = get().bloodTimerEnabled
    fun setBloodTimerEnabled(enabled: Boolean) = update { it.bloodTimerEnabled = enabled }

    fun isBloodTimerMageOnly(): Boolean = get().bloodTimerMageOnly
    fun setBloodTimerMageOnly(enabled: Boolean) = update { it.bloodTimerMageOnly = enabled }

    fun isBloodTimerServerTicks(): Boolean = !get().bloodTimerStopwatch
    fun setBloodTimerServerTicks(serverTicks: Boolean) = update { it.bloodTimerStopwatch = !serverTicks }

    fun getBloodTimerX(): Float = get().bloodTimerX.coerceIn(0f, 1f)
    fun getBloodTimerY(): Float = get().bloodTimerY.coerceIn(0f, 1f)
    fun setBloodTimerPosition(x: Float, y: Float) = update {
        it.bloodTimerX = x.coerceIn(0f, 1f)
        it.bloodTimerY = y.coerceIn(0f, 1f)
    }

    fun getBloodTimerSize(): Int = get().bloodTimerSize.coerceIn(MIN_KEY_NOTIFICATION_SIZE, MAX_KEY_NOTIFICATION_SIZE)
    fun setBloodTimerSize(size: Int) = update { it.bloodTimerSize = size.coerceIn(MIN_KEY_NOTIFICATION_SIZE, MAX_KEY_NOTIFICATION_SIZE) }

    // Like the other color pickers, these only change memory; the picker saves on release.
    fun getBloodTimerColor(): Int = get().bloodTimerColor
    fun setBloodTimerColor(argb: Int) {
        get().bloodTimerColor = argb
    }

    fun isBloodWarningEnabled(): Boolean = get().bloodWarningEnabled
    fun setBloodWarningEnabled(enabled: Boolean) = update { it.bloodWarningEnabled = enabled }
    fun getBloodWarningSeconds(): Int = get().bloodWarningSeconds.coerceIn(MIN_BLOOD_WARNING_SECONDS, MAX_BLOOD_WARNING_SECONDS)
    fun setBloodWarningSeconds(seconds: Int) = update { it.bloodWarningSeconds = seconds }

    /** A blank message goes back to the default, rather than showing nothing. */
    fun getBloodWarningMessage(): String = get().bloodWarningMessage.ifBlank { DEFAULT_BLOOD_WARNING_MESSAGE }
    fun setBloodWarningMessage(message: String) = update { it.bloodWarningMessage = message.trim() }

    fun getBloodWarningColor(): Int = get().bloodWarningColor
    fun setBloodWarningColor(argb: Int) {
        get().bloodWarningColor = argb
    }

    fun isBloodDoneAlertEnabled(): Boolean = get().bloodDoneAlertEnabled
    fun setBloodDoneAlertEnabled(enabled: Boolean) = update { it.bloodDoneAlertEnabled = enabled }
    fun getBloodKillSeconds(): Int = get().bloodKillSeconds.coerceIn(MIN_BLOOD_KILL_SECONDS, MAX_BLOOD_KILL_SECONDS)
    fun setBloodKillSeconds(seconds: Int) = update { it.bloodKillSeconds = seconds }

    fun getBloodDoneMessage(): String = get().bloodDoneMessage.takeUnless { it.isBlank() || it == OLD_BLOOD_DONE_MESSAGE } ?: DEFAULT_BLOOD_DONE_MESSAGE
    fun setBloodDoneMessage(message: String) = update { it.bloodDoneMessage = message.trim() }

    fun getBloodDoneColor(): Int = get().bloodDoneColor
    fun setBloodDoneColor(argb: Int) {
        get().bloodDoneColor = argb
    }

    fun getBloodAlertX(): Float = get().bloodAlertX.coerceIn(0f, 1f)
    fun getBloodAlertY(): Float = get().bloodAlertY.coerceIn(0f, 1f)
    fun setBloodAlertPosition(x: Float, y: Float) = update {
        it.bloodAlertX = x.coerceIn(0f, 1f)
        it.bloodAlertY = y.coerceIn(0f, 1f)
    }

    fun getBloodAlertSize(): Int = get().bloodAlertSize.coerceIn(MIN_KEY_NOTIFICATION_SIZE, MAX_KEY_NOTIFICATION_SIZE)
    fun setBloodAlertSize(size: Int) = update { it.bloodAlertSize = size.coerceIn(MIN_KEY_NOTIFICATION_SIZE, MAX_KEY_NOTIFICATION_SIZE) }

    fun getBloodAlertSeconds(): Int = get().bloodAlertSeconds.coerceIn(MIN_KEY_NOTIFICATION_SECONDS, MAX_KEY_NOTIFICATION_SECONDS)
    fun setBloodAlertSeconds(seconds: Int) = update { it.bloodAlertSeconds = seconds }

    fun isBloodAlertSoundEnabled(): Boolean = get().bloodAlertSoundEnabled
    fun setBloodAlertSoundEnabled(enabled: Boolean) = update { it.bloodAlertSoundEnabled = enabled }

    fun getBloodAlertSound(): String = get().bloodAlertSound.ifBlank { DEFAULT_KEY_SOUND }
    fun setBloodAlertSound(id: String) = update { it.bloodAlertSound = id }

    fun getBloodAlertSoundVolume(): Int = get().bloodAlertSoundVolume.coerceIn(0, MAX_SOUND_VOLUME)
    fun setBloodAlertSoundVolume(volume: Int) = update { it.bloodAlertSoundVolume = volume }

    fun getBloodAlertSoundPitch(): Int = get().bloodAlertSoundPitch.coerceIn(MIN_SOUND_PITCH, MAX_SOUND_PITCH)
    fun setBloodAlertSoundPitch(pitch: Int) = update { it.bloodAlertSoundPitch = pitch }

    fun isRoomPbEnabled(): Boolean = get().roomPbEnabled
    fun setRoomPbEnabled(enabled: Boolean) = update { it.roomPbEnabled = enabled }
    fun getRoomPb(room: String): Long? = get().roomPbs[room]
    fun setRoomPb(room: String, millis: Long) = update { it.roomPbs[room] = millis }

    fun isInstaclearEnabled(): Boolean = get().instaclearEnabled && isCheatMode()
    fun setInstaclearEnabled(enabled: Boolean) = update { it.instaclearEnabled = enabled }

    /** A blank message goes back to the default, rather than showing nothing. */
    fun getInstaclearMessage(): String = get().instaclearMessage.ifBlank { DEFAULT_INSTACLEAR_MESSAGE }
    fun setInstaclearMessage(message: String) = update { it.instaclearMessage = message.trim() }

    // Like the other color pickers, this only changes memory; the picker saves on release.
    fun getInstaclearColor(): Int = get().instaclearColor
    fun setInstaclearColor(argb: Int) {
        get().instaclearColor = argb
    }

    fun getInstaclearSeconds(): Int = get().instaclearSeconds.coerceIn(MIN_KEY_NOTIFICATION_SECONDS, MAX_KEY_NOTIFICATION_SECONDS)
    fun setInstaclearSeconds(seconds: Int) = update { it.instaclearSeconds = seconds }

    fun isMathEnabled(): Boolean = get().mathEnabled
    fun setMathEnabled(enabled: Boolean) = update { it.mathEnabled = enabled }
    fun isMathSignsEnabled(): Boolean = get().mathSignsEnabled
    fun setMathSignsEnabled(enabled: Boolean) = update { it.mathSignsEnabled = enabled }

    fun isChatPingEnabled(): Boolean = get().chatPingEnabled
    fun setChatPingEnabled(enabled: Boolean) = update { it.chatPingEnabled = enabled }
    fun getChatPingSound(): String = get().chatPingSound.ifBlank { DEFAULT_CHAT_PING_SOUND }
    fun setChatPingSound(id: String) = update { it.chatPingSound = id }
    fun getChatPingSoundVolume(): Int = get().chatPingSoundVolume.coerceIn(0, MAX_SOUND_VOLUME)
    fun setChatPingSoundVolume(volume: Int) = update { it.chatPingSoundVolume = volume }
    fun getChatPingSoundPitch(): Int = get().chatPingSoundPitch.coerceIn(MIN_SOUND_PITCH, MAX_SOUND_PITCH)
    fun setChatPingSoundPitch(pitch: Int) = update { it.chatPingSoundPitch = pitch }

    fun isInstaclearSoundEnabled(): Boolean = get().instaclearSoundEnabled
    fun setInstaclearSoundEnabled(enabled: Boolean) = update { it.instaclearSoundEnabled = enabled }

    fun getInstaclearSound(): String = get().instaclearSound.ifBlank { DEFAULT_INSTACLEAR_SOUND }
    fun setInstaclearSound(id: String) = update { it.instaclearSound = id }

    fun getInstaclearSoundVolume(): Int = get().instaclearSoundVolume.coerceIn(0, MAX_SOUND_VOLUME)
    fun setInstaclearSoundVolume(volume: Int) = update { it.instaclearSoundVolume = volume }

    fun getInstaclearSoundPitch(): Int = get().instaclearSoundPitch.coerceIn(MIN_SOUND_PITCH, MAX_SOUND_PITCH)
    fun setInstaclearSoundPitch(pitch: Int) = update { it.instaclearSoundPitch = pitch }

    fun isInstaclearChatEnabled(): Boolean = get().instaclearChatEnabled
    fun setInstaclearChatEnabled(enabled: Boolean) = update { it.instaclearChatEnabled = enabled }

    fun isAutoRestartOnInstaclearEnabled(): Boolean = get().autoRestartOnInstaclearEnabled
    fun setAutoRestartOnInstaclearEnabled(enabled: Boolean) = update { it.autoRestartOnInstaclearEnabled = enabled }

    fun isEtherwarpContainerFixEnabled(): Boolean = get().etherwarpContainerFixEnabled
    fun setEtherwarpContainerFixEnabled(enabled: Boolean) = update { it.etherwarpContainerFixEnabled = enabled }

    fun isChatRegexEnabled(): Boolean = get().chatRegexEnabled
    fun setChatRegexEnabled(enabled: Boolean) = update { it.chatRegexEnabled = enabled }

    fun getChatRegexRules(): List<ChatRegexRule> = get().chatRegexRules

    fun addChatRegexRule(): ChatRegexRule = ChatRegexRule().also { rule -> update { it.chatRegexRules += rule } }

    fun removeChatRegexRule(rule: ChatRegexRule) = update { config -> config.chatRegexRules.removeIf { it.id == rule.id } }

    fun isKeyPickupEnabled(): Boolean = get().keyPickupEnabled
    fun setKeyPickupEnabled(enabled: Boolean) = update { it.keyPickupEnabled = enabled }

    fun isKeyPickupBrClassOnly(): Boolean = get().keyPickupBrClassOnly
    fun setKeyPickupBrClassOnly(enabled: Boolean) = update { it.keyPickupBrClassOnly = enabled }

    fun isKeyNotificationEnabled(): Boolean = get().keyNotificationEnabled
    fun setKeyNotificationEnabled(enabled: Boolean) = update { it.keyNotificationEnabled = enabled }

    fun getKeyNotificationX(): Float = get().keyNotificationX.coerceIn(0f, 1f)
    fun getKeyNotificationY(): Float = get().keyNotificationY.coerceIn(0f, 1f)
    fun setKeyNotificationPosition(x: Float, y: Float) = update {
        it.keyNotificationX = x.coerceIn(0f, 1f)
        it.keyNotificationY = y.coerceIn(0f, 1f)
    }

    fun getKeyNotificationSize(): Int = get().keyNotificationSize.coerceIn(MIN_KEY_NOTIFICATION_SIZE, MAX_KEY_NOTIFICATION_SIZE)
    fun setKeyNotificationSize(size: Int) = update { it.keyNotificationSize = size.coerceIn(MIN_KEY_NOTIFICATION_SIZE, MAX_KEY_NOTIFICATION_SIZE) }

    fun getKeyNotificationSeconds(): Int = get().keyNotificationSeconds.coerceIn(MIN_KEY_NOTIFICATION_SECONDS, MAX_KEY_NOTIFICATION_SECONDS)
    fun setKeyNotificationSeconds(seconds: Int) = update { it.keyNotificationSeconds = seconds }

    // Like the other color pickers, these only change memory; the picker saves on release.
    fun getWitherKeyColor(): Int = get().witherKeyColor
    fun setWitherKeyColor(argb: Int) {
        get().witherKeyColor = argb
    }

    fun getBloodKeyColor(): Int = get().bloodKeyColor
    fun setBloodKeyColor(argb: Int) {
        get().bloodKeyColor = argb
    }

    fun isKeySoundEnabled(): Boolean = get().keySoundEnabled
    fun setKeySoundEnabled(enabled: Boolean) = update { it.keySoundEnabled = enabled }

    fun getKeySound(): String = get().keySound.ifBlank { DEFAULT_KEY_SOUND }
    fun setKeySound(id: String) = update { it.keySound = id }

    fun getKeySoundVolume(): Int = get().keySoundVolume.coerceIn(0, MAX_SOUND_VOLUME)
    fun setKeySoundVolume(volume: Int) = update { it.keySoundVolume = volume }

    fun getKeySoundPitch(): Int = get().keySoundPitch.coerceIn(MIN_SOUND_PITCH, MAX_SOUND_PITCH)
    fun setKeySoundPitch(pitch: Int) = update { it.keySoundPitch = pitch }

    private inline fun update(change: (ModConfigData) -> Unit) {
        val config = get()
        change(config)
        save(config)
    }

    fun isM5ShittersEnabled(): Boolean = get().m5ShittersEnabled
    fun setM5ShittersEnabled(enabled: Boolean) {
        val config = get()
        config.m5ShittersEnabled = enabled
        save(config)
    }

    fun getM5ShittersUrl(): String = get().m5ShittersUrl.orEmpty()
    fun setM5ShittersUrl(url: String) {
        val config = get()
        config.m5ShittersUrl = url.trim()
        save(config)
    }

    /** The players added by hand, by name, with their reasons. */
    fun getLocalShitters(): Map<String, String> = get().m5ShittersLocal

    fun addLocalShitter(name: String, reason: String) {
        val config = get()
        config.m5ShittersLocal.keys.filter { it.equals(name, ignoreCase = true) }.forEach(config.m5ShittersLocal::remove)
        config.m5ShittersLocal[name] = reason
        save(config)
    }

    /** Returns whether [name] was on the hand-added list. */
    fun removeLocalShitter(name: String): Boolean {
        val config = get()
        val removed = config.m5ShittersLocal.keys.filter { it.equals(name, ignoreCase = true) }
        removed.forEach(config.m5ShittersLocal::remove)
        if (removed.isNotEmpty()) save(config)
        return removed.isNotEmpty()
    }

    fun isShowPrincesEnabled(): Boolean = get().showPrinces
    fun setShowPrincesEnabled(enabled: Boolean) = update { it.showPrinces = enabled }

    fun isHidePrincesOnKillEnabled(): Boolean = get().hidePrincesOnKill
    fun setHidePrincesOnKillEnabled(enabled: Boolean) = update { it.hidePrincesOnKill = enabled }

    fun getPrinceIconSize(): Int = get().princeIconSize.coerceIn(MIN_MAP_ELEMENT_SIZE, MAX_MAP_ELEMENT_SIZE)
    fun setPrinceIconSize(size: Int) = update { it.princeIconSize = size }

    fun isPrinceIconCenter(): Boolean = get().princeIconCenter
    fun setPrinceIconCenter(center: Boolean) = update { it.princeIconCenter = center }

    fun isLRoomLabelCentered(): Boolean = get().lRoomLabelCentered
    fun setLRoomLabelCentered(centered: Boolean) = update { it.lRoomLabelCentered = centered }

    fun getNaRoomText(): NaRoomText = NaRoomText.fromName(get().naRoomText)
    fun setNaRoomText(text: NaRoomText) = update { it.naRoomText = text.name }

    fun getMapStyle(): MapStyle = MapStyle.fromName(get().mapStyle)
    fun setMapStyle(style: MapStyle) {
        val config = get()
        config.mapStyle = style.name
        save(config)
    }

    fun isFunnyMapEnabled(): Boolean = get().funnyMapEnabled
    fun setFunnyMapEnabled(enabled: Boolean) {
        val config = get()
        config.funnyMapEnabled = enabled
        save(config)
    }

    fun getFunnyMapX(): Int = get().funnyMapX
    fun getFunnyMapY(): Int = get().funnyMapY
    fun getFunnyMapScale(): Float = get().funnyMapScale.coerceIn(FunnyMapLayout.MIN_SCALE, FunnyMapLayout.MAX_SCALE)
    fun setFunnyMapPlacement(x: Int, y: Int, scale: Float) {
        val config = get()
        config.funnyMapX = x
        config.funnyMapY = y
        config.funnyMapScale = scale
        save(config)
    }

    fun isCroesusEnabled(): Boolean = get().croesusEnabled
    fun setCroesusEnabled(enabled: Boolean) {
        val config = get()
        config.croesusEnabled = enabled
        save(config)
    }

    /** Auto Croesus is a setting of Croesus, so it only runs with Croesus on too. */
    fun isAutoCroesusActive(): Boolean = isCroesusEnabled() && isAutoCroesusEnabled()

    fun isAutoCroesusEnabled(): Boolean = get().autoCroesusEnabled && isCheatMode()
    fun setAutoCroesusEnabled(enabled: Boolean) = update { it.autoCroesusEnabled = enabled }

    fun getAutoCroesusDelay(): Int = get().autoCroesusDelay.coerceIn(MIN_AUTO_CROESUS_DELAY, MAX_AUTO_CROESUS_DELAY)
    fun setAutoCroesusDelay(millis: Int) = update { it.autoCroesusDelay = millis }

    fun isAutoCroesusRandomDelayEnabled(): Boolean = get().autoCroesusRandomDelay
    fun setAutoCroesusRandomDelayEnabled(enabled: Boolean) = update { it.autoCroesusRandomDelay = enabled }

    fun getAutoCroesusRandomDelayMax(): Int = get().autoCroesusRandomDelayMax.coerceIn(MIN_AUTO_CROESUS_RANDOM_DELAY, MAX_AUTO_CROESUS_RANDOM_DELAY)
    fun setAutoCroesusRandomDelayMax(millis: Int) = update { it.autoCroesusRandomDelayMax = millis }

    fun isAutoCroesusUseKeyEnabled(): Boolean = get().autoCroesusUseKey
    fun setAutoCroesusUseKeyEnabled(enabled: Boolean) = update { it.autoCroesusUseKey = enabled }

    fun getAutoCroesusKeyExtra(): Int = get().autoCroesusKeyExtra.coerceIn(0, MAX_AUTO_CROESUS_KEY_EXTRA)
    fun setAutoCroesusKeyExtra(thousands: Int) = update { it.autoCroesusKeyExtra = thousands }
    fun getAutoCroesusKismetKeepAbove(): Int = get().autoCroesusKismetKeepAbove.coerceIn(0, MAX_KISMET_KEEP_ABOVE)
    fun setAutoCroesusKismetKeepAbove(millions: Int) = update { it.autoCroesusKismetKeepAbove = millions }

    fun getIgnoredCroesusDrops(): Set<String> = get().croesusIgnoredDrops

    fun isCroesusIgnoreDropsEnabled(): Boolean = get().croesusIgnoreDropsEnabled
    fun setCroesusIgnoreDropsEnabled(enabled: Boolean) = update { it.croesusIgnoreDropsEnabled = enabled }

    /** The drops Auto Croesus counts as worth nothing: the ignored ones, unless they're switched off. */
    fun getActiveIgnoredCroesusDrops(): Set<String> = if (isCroesusIgnoreDropsEnabled()) getIgnoredCroesusDrops() else emptySet()
    fun setCroesusDropIgnored(drop: String, ignored: Boolean) = update {
        if (ignored) it.croesusIgnoredDrops.add(drop) else it.croesusIgnoredDrops.remove(drop)
    }

    fun getSeenCroesusDrops(): Set<String> = get().croesusSeenDrops

    /** Saves only when there's something new, as this runs for every run Auto Croesus opens. */
    fun rememberSeenCroesusDrops(drops: Collection<String>) {
        val config = get()
        if (config.croesusSeenDrops.addAll(drops)) save(config)
    }

    fun isCroesusHudEnabled(): Boolean = get().croesusHudEnabled
    fun setCroesusHudEnabled(enabled: Boolean) {
        val config = get()
        config.croesusHudEnabled = enabled
        save(config)
    }

    fun getCroesusChests(): Int = get().croesusChests
    fun setCroesusChests(count: Int) {
        val config = get()
        config.croesusChests = count
        save(config)
    }

    fun getCroesusHudLabel(): Int = get().croesusHudLabel
    fun setCroesusHudLabel(index: Int) = update { it.croesusHudLabel = index }
    fun getCroesusHudColor(): Int = get().croesusHudColor
    fun setCroesusHudColor(argb: Int) {
        get().croesusHudColor = argb
    }
    fun getCroesusWarningColor(): Int = get().croesusWarningColor
    fun setCroesusWarningColor(argb: Int) {
        get().croesusWarningColor = argb
    }
    fun getCroesusWarningAt(): Int = get().croesusWarningAt.coerceIn(1, CROESUS_CHEST_LIMIT)
    fun setCroesusWarningAt(count: Int) = update { it.croesusWarningAt = count }
    fun isCroesusWarningAlertEnabled(): Boolean = get().croesusWarningAlert
    fun setCroesusWarningAlertEnabled(enabled: Boolean) = update { it.croesusWarningAlert = enabled }
    fun isCroesusHudShadowEnabled(): Boolean = get().croesusHudShadow
    fun setCroesusHudShadowEnabled(enabled: Boolean) = update { it.croesusHudShadow = enabled }
    fun isCroesusHudBackgroundEnabled(): Boolean = get().croesusHudBackground
    fun setCroesusHudBackgroundEnabled(enabled: Boolean) = update { it.croesusHudBackground = enabled }
    fun getCroesusHudBackgroundColor(): Int = get().croesusHudBackgroundColor
    fun setCroesusHudBackgroundColor(argb: Int) {
        get().croesusHudBackgroundColor = argb
    }

    fun getCroesusHudScale(): Float = get().croesusHudScale.coerceIn(MIN_HUD_SCALE, MAX_HUD_SCALE)
    fun setCroesusHudScale(scale: Float) = update { it.croesusHudScale = scale }

    fun isSessionInfoEnabled(): Boolean = get().sessionInfoEnabled
    fun setSessionInfoEnabled(enabled: Boolean) = update { it.sessionInfoEnabled = enabled }
    fun getSessionInfoX(): Int = get().sessionInfoX
    fun getSessionInfoY(): Int = get().sessionInfoY
    fun getSessionInfoScale(): Float = get().sessionInfoScale.coerceIn(MIN_HUD_SCALE, MAX_HUD_SCALE)
    fun setSessionInfoPlacement(x: Int, y: Int, scale: Float) = update {
        it.sessionInfoX = x
        it.sessionInfoY = y
        it.sessionInfoScale = scale
    }
    fun isSessionInfoBackgroundEnabled(): Boolean = get().sessionInfoBackground
    fun setSessionInfoBackgroundEnabled(enabled: Boolean) = update { it.sessionInfoBackground = enabled }
    fun getSessionInfoOrder(): List<String> = get().sessionInfoOrder.orEmpty()
    fun setSessionInfoOrder(order: List<String>) = update { it.sessionInfoOrder = order.toList() }
    fun getSessionInfoHidden(): Set<String> = get().sessionInfoHidden.orEmpty().toSet()
    fun setSessionInfoLineShown(id: String, shown: Boolean) = update {
        val hidden = it.sessionInfoHidden.orEmpty().toMutableSet()
        if (shown) hidden -= id else hidden += id
        it.sessionInfoHidden = hidden.toList()
    }

    fun getSessionInfoShowHub(): Set<String> = (get().sessionInfoShowHub ?: SessionInfoRules.DEFAULT_SHOW).toSet()
    fun setSessionInfoShowHub(chosen: Set<String>) = update { it.sessionInfoShowHub = chosen.toList() }
    fun getSessionInfoShowRuns(): Set<String> = (get().sessionInfoShowRuns ?: SessionInfoRules.DEFAULT_SHOW).toSet()
    fun setSessionInfoShowRuns(chosen: Set<String>) = update { it.sessionInfoShowRuns = chosen.toList() }

    fun isProfitTrackerEnabled(): Boolean = get().profitTrackerEnabled
    fun setProfitTrackerEnabled(enabled: Boolean) = update { it.profitTrackerEnabled = enabled }
    fun getProfitHudX(): Int = get().profitHudX
    fun getProfitHudY(): Int = get().profitHudY
    fun getProfitHudScale(): Float = get().profitHudScale.coerceIn(MIN_HUD_SCALE, MAX_HUD_SCALE)
    fun setProfitHudPlacement(x: Int, y: Int, scale: Float) = update {
        it.profitHudX = x
        it.profitHudY = y
        it.profitHudScale = scale
    }
    fun isProfitHudBackgroundEnabled(): Boolean = get().profitHudBackground
    fun setProfitHudBackgroundEnabled(enabled: Boolean) = update { it.profitHudBackground = enabled }
    fun getProfitHudBackgroundColor(): Int = get().profitHudBackgroundColor
    fun setProfitHudBackgroundColor(argb: Int) {
        get().profitHudBackgroundColor = argb
    }
    fun getProfitItemsShown(): Int = get().profitItemsShown.coerceIn(1, MAX_PROFIT_ITEMS_SHOWN)
    fun setProfitItemsShown(count: Int) = update { it.profitItemsShown = count.coerceIn(1, MAX_PROFIT_ITEMS_SHOWN) }
    fun getProfitFloor(): String = get().profitFloor
    fun setProfitFloor(floor: String) = update { it.profitFloor = floor }
    fun isProfitTotal(): Boolean = get().profitTotal
    fun setProfitTotal(total: Boolean) = update { it.profitTotal = total }
    fun isProfitCollapsed(): Boolean = get().profitCollapsed
    fun setProfitCollapsed(collapsed: Boolean) = update { it.profitCollapsed = collapsed }
    fun getProfitHidden(): Set<String> = get().profitHidden ?: emptySet()
    fun getProfitOrder(): List<String> = get().profitOrder ?: DEFAULT_PROFIT_ORDER
    fun setProfitOrder(order: List<String>) = update { it.profitOrder = order.distinct().toMutableList() }
    fun toggleProfitHidden(name: String) = update {
        val hidden = it.profitHidden ?: mutableSetOf<String>().also { set -> it.profitHidden = set }
        if (!hidden.remove(name)) hidden += name
    }

    fun getCroesusHudX(): Int = get().croesusHudX
    fun getCroesusHudY(): Int = get().croesusHudY
    fun setCroesusHudPosition(x: Int, y: Int) {
        val config = get()
        config.croesusHudX = x
        config.croesusHudY = y
        save(config)
    }

    fun isGlassDoorsEnabled(): Boolean = get().glassDoorsEnabled && isCheatMode()
    fun setGlassDoorsEnabled(enabled: Boolean) {
        val config = get()
        config.glassDoorsEnabled = enabled
        save(config)
    }

    fun isGlassWitherDoorsEnabled(): Boolean = get().glassWitherDoorsEnabled
    fun setGlassWitherDoorsEnabled(enabled: Boolean) {
        val config = get()
        config.glassWitherDoorsEnabled = enabled
        save(config)
    }

    fun isAimAssistEnabled(): Boolean = get().aimAssistEnabled && isCheatMode()
    fun setAimAssistEnabled(enabled: Boolean) {
        val config = get()
        config.aimAssistEnabled = enabled
        save(config)
    }

    /** Clamped on read too, so a hand-edited out-of-range value in frost.json can't make the
     * assist snap harder than the slider allows. */
    fun getAimAssistStrength(): Int =
        get().aimAssistStrength.coerceIn(MIN_AIM_ASSIST_STRENGTH, MAX_AIM_ASSIST_STRENGTH)
    fun setAimAssistStrength(strength: Int) {
        val config = get()
        config.aimAssistStrength = strength.coerceIn(MIN_AIM_ASSIST_STRENGTH, MAX_AIM_ASSIST_STRENGTH)
        save(config)
    }

    /** Raw stored anchor name for [key] (see [ModConfigData.aimAssistAnchors]), or null if
     * that waypoint was never edited. */
    fun getAimAssistAnchor(key: String): String? = get().aimAssistAnchors[key]

    /** Saves [anchorName] for [key]; null (the default, center) removes the entry instead of
     * storing it, so the file only ever holds waypoints that actually differ from default. */
    fun setAimAssistAnchor(key: String, anchorName: String?) {
        val config = get()
        if (anchorName == null) config.aimAssistAnchors.remove(key) else config.aimAssistAnchors[key] = anchorName
        save(config)
    }

    /** Replaces the whole custom-keybinds list and saves once - the Keybinds screen calls
     * this on close with its full current list rather than saving per-edit. */
    fun setCustomKeybinds(keybinds: List<CustomKeybind>) {
        val config = get()
        config.customKeybinds = keybinds.toMutableList()
        save(config)
    }

    fun setSpotifyClientId(clientId: String) {
        val config = get()
        config.spotifyClientId = clientId
        save(config)
    }

    fun setSpotifyRefreshToken(refreshToken: String?) {
        val config = get()
        config.spotifyRefreshToken = refreshToken
        save(config)
    }
}
