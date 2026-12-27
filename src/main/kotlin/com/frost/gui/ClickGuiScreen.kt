package com.frost.gui

import com.frost.config.DEFAULT_BLOOD_KEY_COLOR
import com.frost.config.DEFAULT_FILL_COMPLETED_COLOR
import com.frost.config.MAX_AUTO_CROESUS_DELAY
import com.frost.config.MAX_AUTO_CROESUS_RANDOM_DELAY
import com.frost.config.MAX_AUTO_CROESUS_KEY_EXTRA
import com.frost.config.MIN_AUTO_CROESUS_DELAY
import com.frost.config.MAX_LEAP_MENU_SCALE
import com.frost.config.MIN_LEAP_MENU_SCALE
import com.frost.config.MIN_AUTO_CROESUS_RANDOM_DELAY
import com.frost.config.BLOOD_MESSAGE_MAX_LENGTH
import com.frost.config.DEFAULT_BLOOD_DONE_COLOR
import com.frost.config.DEFAULT_BLOOD_TIMER_COLOR
import com.frost.config.DEFAULT_BLOOD_WARNING_COLOR
import com.frost.config.DEFAULT_DOORMAN_READY_COLOR
import com.frost.party.PartyClassRules
import com.frost.config.DEFAULT_INSTACLEAR_COLOR
import com.frost.config.MAX_BLOOD_KILL_SECONDS
import com.frost.config.MAX_BLOOD_WARNING_SECONDS
import com.frost.config.MIN_BLOOD_KILL_SECONDS
import com.frost.config.MIN_BLOOD_WARNING_SECONDS
import com.frost.config.DEFAULT_WITHER_KEY_COLOR
import com.frost.config.MAX_KEY_NOTIFICATION_SECONDS
import com.frost.config.MAX_KEY_NOTIFICATION_SIZE
import com.frost.config.MAX_SOUND_PITCH
import com.frost.config.MAX_SOUND_VOLUME
import com.frost.config.MIN_KEY_NOTIFICATION_SECONDS
import com.frost.config.MIN_KEY_NOTIFICATION_SIZE
import com.frost.config.MIN_SOUND_PITCH
import com.frost.config.DEFAULT_STAR_MOB_ESP_COLOR
import com.frost.config.MAX_KISMET_KEEP_ABOVE
import com.frost.config.DEFAULT_FAIRY_DOOR_FILL_COLOR
import com.frost.config.DEFAULT_FAIRY_DOOR_OUTLINE_COLOR
import com.frost.config.DEFAULT_WITHER_DOOR_FILL_COLOR
import com.frost.config.DEFAULT_WITHER_DOOR_OUTLINE_COLOR
import com.frost.config.LEAP_MODE_EASY
import com.frost.config.MAX_DOOR_ESP_COUNT
import com.frost.config.MIN_DOOR_ESP_COUNT
import com.frost.config.MAX_ESP_WIDTH
import com.frost.config.MIN_ESP_WIDTH
import com.frost.config.MAX_AIM_ASSIST_STRENGTH
import com.frost.config.MAX_MAP_ELEMENT_SIZE
import com.frost.config.MAX_CUSTOM_FOV
import com.frost.config.MIN_AIM_ASSIST_STRENGTH
import com.frost.config.MIN_CUSTOM_FOV
import com.frost.config.MIN_MAP_ELEMENT_SIZE
import com.frost.config.DEFAULT_OUTLINE_COLOR
import com.frost.config.DEFAULT_MAP_INFO_TEXT_COLOR
import com.frost.config.DEFAULT_CROESUS_TEXT_COLOR
import com.frost.config.DEFAULT_CROESUS_WARNING_COLOR
import com.frost.config.DEFAULT_CROESUS_WARNING_AT
import com.frost.config.DEFAULT_HUD_BACKGROUND_COLOR
import com.frost.config.CROESUS_CHEST_LIMIT
import com.frost.config.MIN_HUD_SCALE
import com.frost.config.MAX_PROFIT_ITEMS_SHOWN
import com.frost.config.MAX_HUD_SCALE
import com.frost.config.ModConfig
import com.frost.dungeon.AimAssist
import com.frost.dungeon.AutoCroesus
import com.frost.dungeon.Croesus
import com.frost.dungeon.FunnyMapLayout
import com.frost.config.ChatRegexRule
import com.frost.dungeon.BloodTimer
import com.frost.dungeon.Instaclear
import com.frost.dungeon.KeyPickup
import com.frost.dungeon.LeapFixRules
import com.frost.dungeon.LeapMenuRules
import com.frost.qol.ChatPing
import com.frost.qol.ChatRegex
import com.frost.parsing.DungeonKey
import com.frost.util.Sounds
import com.frost.dungeon.MapStyle
import com.frost.gui.map.MapPainter
import com.frost.gui.map.NaRoomText
import com.frost.shitters.M5Shitters
import com.frost.update.AutoUpdater
import com.frost.dungeon.MapCycle
import com.frost.dungeon.SessionInfoRules
import com.frost.spotify.SpotifyJamRules
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.MouseButtonInfo
import net.minecraft.network.chat.Component

/**
 * The /frost menu, in the style of Odin's and NoammAddons' click GUIs: a draggable column per
 * category, with each feature a row that left-click toggles and right-click drops its settings
 * open beneath. There's also a search bar along the bottom, and tooltips on hover.
 *
 * Everything is drawn in "virtual" pixels at a fixed scale, regardless of the game's GUI scale
 * - see [ClickGuiLayout]. Mouse positions are converted on the way in, and nothing here is a
 * vanilla widget except the [EditBox]es doing the typing.
 */
class ClickGuiScreen : Screen(Component.literal("Frost")) {
    private val panels: MutableList<GuiPanel> = buildPanels().toMutableList()
    private var query = ""
    private var searchBox: EditBox? = null
    private var focusedBox: EditBox? = null
    private var dragSetting: GuiSetting? = null
    private var capturingKey: KeybindSetting? = null
    private var lastFrameNanos = 0L

    private var tooltipOwner: Any? = null
    private var tooltipText = ""
    private var tooltipNextOwner: Any? = null
    private var tooltipNextText = ""
    private var tooltipHoverStart = 0L

    private val uiScale: Float get() = ClickGuiLayout.UI_SCALE / minecraft.window.guiScale
    private val virtualWidth: Int get() = (width / uiScale).toInt()
    private val virtualHeight: Int get() = (height / uiScale).toInt()

    override fun init() {
        val all = panels.toList()
        all.forEachIndexed { index, panel -> panel.restoreOrPlace(index, all.size, virtualWidth) }
        val box = searchBox ?: EditBox(font, 0, 0, SEARCH_WIDTH, SEARCH_TEXT_HEIGHT, Component.literal("Search")).also {
            it.setBordered(false)
            it.setMaxLength(SEARCH_MAX_LENGTH)
            it.setResponder { text -> query = text }
            searchBox = it
        }
        focusTextBox(box)
    }

    // Deliberately no blur: a light dim keeps the game (and the map being configured) visible.
    override fun extractBackground(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        context.fillGradient(0, 0, width, height, BACKDROP_TOP, BACKDROP_BOTTOM)
    }

    override fun extractRenderState(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        val now = System.nanoTime()
        val dtMillis = if (lastFrameNanos == 0L) 0f else ((now - lastFrameNanos) / 1_000_000f).coerceAtMost(MAX_FRAME_MILLIS)
        lastFrameNanos = now

        val scale = uiScale
        val virtualMouseX = (mouseX / scale).toInt()
        val virtualMouseY = (mouseY / scale).toInt()
        tooltipNextOwner = null

        context.pose().pushMatrix()
        context.pose().scale(scale, scale)

        val frame = GuiFrame(context, font, virtualMouseX, virtualMouseY, dtMillis, this)
        drawSearchBar(frame)
        // Only the topmost column under the mouse reacts to it. Panels draw back-to-front, so
        // the last one in the list is the one on top.
        val topPanel = panels.lastOrNull { it.isOver(virtualMouseX.toDouble(), virtualMouseY.toDouble()) }
        for (panel in panels) panel.draw(if (panel === topPanel) frame else frame.withoutMouse(), query, virtualWidth, virtualHeight)
        drawModeSwitch(frame)
        // Last, so its "Contact me" hover card sits on top of any column dragged underneath.
        FrostTheme.drawWordmark(context, font, virtualWidth, virtualMouseX, virtualMouseY)
        drawTooltip(frame, now)

        context.pose().popMatrix()
    }

    // The Legit / Cheat switch under "by Bdlt". Drawn over the columns, and before the wordmark so
    // its "Contact me" card covers it.
    private fun modeSegmentWidth() = maxOf(font.width(MODE_LEGIT), font.width(MODE_CHEAT)) + MODE_PADDING * 2
    private fun modeSwitchLeft() = (virtualWidth - modeSegmentWidth() * 2) / 2
    private fun modeSwitchTop() = FrostTheme.wordmarkContentStartY(font) - MODE_RAISE

    private fun isOverModeSwitch(x: Double, y: Double): Boolean {
        val left = modeSwitchLeft()
        val top = modeSwitchTop()
        return x >= left && x < left + modeSegmentWidth() * 2 && y >= top && y < top + MODE_HEIGHT
    }

    private fun drawModeSwitch(frame: GuiFrame) {
        val context = frame.context
        val segment = modeSegmentWidth()
        val left = modeSwitchLeft()
        val top = modeSwitchTop()
        val cheat = ModConfig.isCheatMode()
        val hovered = isOverModeSwitch(frame.mouseX.toDouble(), frame.mouseY.toDouble())
        context.softFill(left, top, left + segment * 2, top + MODE_HEIGHT, if (hovered) ClickGuiColors.SURFACE_HOVER else ClickGuiColors.SURFACE)
        val activeLeft = if (cheat) left + segment else left
        context.softFill(activeLeft, top, activeLeft + segment, top + MODE_HEIGHT, if (cheat) MODE_CHEAT_COLOR else ClickGuiColors.ACCENT)
        val textY = top + (MODE_HEIGHT - 8) / 2 + 1
        context.text(font, MODE_LEGIT, left + (segment - font.width(MODE_LEGIT)) / 2, textY, if (cheat) ClickGuiColors.TEXT_DIM else ClickGuiColors.TEXT, false)
        context.text(font, MODE_CHEAT, left + segment + (segment - font.width(MODE_CHEAT)) / 2, textY, if (cheat) ClickGuiColors.TEXT else ClickGuiColors.TEXT_DIM, false)
        if (hovered) hoverTooltip(MODE_LEGIT, MODE_TOOLTIP)
    }

    private fun clickModeSwitch(x: Double) {
        val cheat = x >= modeSwitchLeft() + modeSegmentWidth()
        if (cheat == ModConfig.isCheatMode()) return
        ModConfig.setCheatMode(cheat)
        playClick()
    }

    private fun drawSearchBar(frame: GuiFrame) {
        val box = searchBox ?: return
        val left = (virtualWidth - SEARCH_WIDTH) / 2
        val top = virtualHeight - SEARCH_BOTTOM_MARGIN
        val context = frame.context
        context.softFill(left, top, left + SEARCH_WIDTH, top + SEARCH_HEIGHT, ClickGuiColors.HEADER)
        context.fill(left, top + SEARCH_HEIGHT - 1, left + SEARCH_WIDTH, top + SEARCH_HEIGHT, if (box.isFocused) ClickGuiColors.ACCENT else ClickGuiColors.SURFACE)
        box.x = left + SEARCH_TEXT_INSET
        box.y = top + (SEARCH_HEIGHT - 8) / 2
        box.width = SEARCH_WIDTH - SEARCH_TEXT_INSET * 2
        box.extractRenderState(context, frame.mouseX, frame.mouseY, 0f)
        if (query.isEmpty() && !box.isFocused) {
            context.text(font, SEARCH_PLACEHOLDER, left + (SEARCH_WIDTH - font.width(SEARCH_PLACEHOLDER)) / 2, box.y, ClickGuiColors.TEXT_DIM, false)
        }
    }

    /** Called while drawing by whatever the mouse is over; a tooltip shows after a short rest
     * on the same thing, so they don't flicker up while the mouse is just passing through. */
    fun hoverTooltip(owner: Any, text: String) {
        if (text.isEmpty()) return
        tooltipNextOwner = owner
        tooltipNextText = text
    }

    private fun drawTooltip(frame: GuiFrame, now: Long) {
        if (tooltipNextOwner !== tooltipOwner) {
            tooltipOwner = tooltipNextOwner
            tooltipText = tooltipNextText
            tooltipHoverStart = now
        }
        if (tooltipOwner == null || now - tooltipHoverStart < TOOLTIP_DELAY_NANOS) return

        val lines = tooltipText.split('\n').flatMap { paragraph ->
            if (paragraph.isEmpty()) listOf(Component.empty().visualOrderText) else font.split(Component.literal(paragraph), TOOLTIP_WIDTH)
        }
        val boxWidth = lines.maxOf { font.width(it) } + TOOLTIP_PADDING * 2
        val boxHeight = lines.size * font.lineHeight + TOOLTIP_PADDING * 2
        val left = (frame.mouseX + TOOLTIP_CURSOR_GAP).coerceAtMost((virtualWidth - boxWidth).coerceAtLeast(0))
        val top = frame.mouseY.coerceAtMost((virtualHeight - boxHeight).coerceAtLeast(0))
        val context = frame.context
        context.softFill(left - 1, top - 1, left + boxWidth + 1, top + boxHeight + 1, ClickGuiColors.ACCENT)
        context.softFill(left, top, left + boxWidth, top + boxHeight, ClickGuiColors.HEADER)
        lines.forEachIndexed { index, line ->
            context.text(font, line, left + TOOLTIP_PADDING, top + TOOLTIP_PADDING + index * font.lineHeight, ClickGuiColors.TEXT, false)
        }
    }

    private fun toVirtual(event: MouseButtonEvent): MouseButtonEvent =
        MouseButtonEvent(event.x() / uiScale, event.y() / uiScale, MouseButtonInfo(event.button(), event.modifiers()))

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val virtual = toVirtual(event)
        focusTextBox(null)
        capturingKey?.capturing = false
        capturingKey = null
        if (isOverModeSwitch(virtual.x(), virtual.y())) {
            if (isLeft(virtual)) clickModeSwitch(virtual.x())
            return true
        }
        val panel = panels.lastOrNull { it.isOver(virtual.x(), virtual.y()) }
        if (panel != null) {
            // Raised first, so a column dragged or clicked ends up on top of the others.
            panels.remove(panel)
            panels.add(panel)
            panel.mouseClicked(virtual, query, this)
            return true
        }
        searchBox?.let { box ->
            if (isOverSearch(virtual.x(), virtual.y()) && isLeft(virtual)) {
                focusTextBox(box)
                box.mouseClicked(virtual, doubleClick)
                return true
            }
        }
        return super.mouseClicked(event, doubleClick)
    }

    private fun isOverSearch(x: Double, y: Double): Boolean {
        val left = (virtualWidth - SEARCH_WIDTH) / 2
        val top = virtualHeight - SEARCH_BOTTOM_MARGIN
        return x >= left && x < left + SEARCH_WIDTH && y >= top && y < top + SEARCH_HEIGHT
    }

    override fun mouseDragged(event: MouseButtonEvent, deltaX: Double, deltaY: Double): Boolean {
        val x = event.x() / uiScale
        val y = event.y() / uiScale
        dragSetting?.let {
            it.mouseDragged(x, y)
            return true
        }
        if (panels.any { it.mouseDragged(x, y) }) return true
        return super.mouseDragged(event, deltaX, deltaY)
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        dragSetting?.mouseReleased()
        dragSetting = null
        panels.forEach { it.mouseReleased() }
        return super.mouseReleased(event)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        val panel = panels.lastOrNull { it.isOver(mouseX / uiScale, mouseY / uiScale) } ?: return false
        panel.mouseScrolled(mouseX / uiScale, mouseY / uiScale, query, scrollY)
        return true
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        capturingKey?.let {
            it.capture(event.key())
            it.capturing = false
            capturingKey = null
            return true
        }
        val box = focusedBox
        if (box != null) {
            if (event.key() == InputConstants.KEY_RETURN) {
                focusTextBox(null)
                return true
            }
            if (box.keyPressed(event)) return true
        }
        return super.keyPressed(event)
    }

    override fun charTyped(event: CharacterEvent): Boolean = focusedBox?.charTyped(event) ?: false

    fun focusTextBox(box: EditBox?) {
        focusedBox?.setFocused(false)
        focusedBox = box
        box?.setFocused(true)
    }

    fun beginKeyCapture(setting: KeybindSetting) {
        capturingKey = setting
        setting.capturing = true
    }

    fun beginDrag(setting: GuiSetting) {
        dragSetting = setting
    }

    fun isLeft(event: MouseButtonEvent) = event.button() == InputConstants.MOUSE_BUTTON_LEFT

    fun playClick() = AbstractWidget.playButtonClickSound(minecraft.soundManager)

    override fun isPauseScreen(): Boolean = false

    private fun open(screen: Screen) {
        Minecraft.getInstance().gui.setScreen(screen)
    }

    // Features marked .cheat() are against Hypixel's rules: they show a red warning sign, and say so
    // at the top of their tooltip.
    private fun buildPanels(): List<GuiPanel> = listOf(
        GuiPanel(
            "Visual",
            listOf(
                dungeonMapFeature(),
                mapInfoFeature(),
                funnyMapFeature().cheat(),
                starMobEspFeature().cheat(),
                fairyDoorEspFeature().cheat(),
                glassDoorsFeature().cheat(),
                customFovFeature(),
            ),
        ),
        GuiPanel(
            "Gameplay",
            listOf(
                aimAssistFeature().cheat(),
                leapMenuFeature(),
                etherwarpContainerFixFeature(),
                m5AutoUltFeature().cheat(),
                autoRefillFeature(),
                mapCycleHelperFeature().cheat(),
                autoPartyFeature().legitOnly(),
                croesusFeature(),
                profitTrackerFeature(),
                sessionInfoFeature(),
            ),
        ),
        GuiPanel(
            "QoL",
            listOf(
                bloodTimerFeature(),
                keyPickupFeature(),
                instaclearFeature().cheat(),
                roomPbFeature(),
                contributionsFeature(),
                lagTimeFeature(),
                keybindsFeature(),
            ),
        ),
        GuiPanel(
            "Chat",
            listOf(
                chatPingFeature(),
                mathFeature(),
                chatRegexFeature(),
                mimicFeature(),
                puzzleDoneFeature(),
                partyFinderWarnFeature(),
                m5ShittersFeature(),
            ),
        ),
        GuiPanel(
            "Misc",
            listOf(
                autoUpdateFeature(),
                hypixelApiFeature(),
                spotifyLinkFeature(),
            ),
        ),
    )

    private fun keybindsFeature() = GuiFeature(
        "Keybinds",
        "Press a key to run any command or chat message.",
        ModConfig::isKeybindsEnabled,
        ModConfig::setKeybindsEnabled,
        listOf(ActionSetting("Edit Keybinds", "Add, change or remove key bindings.") { open(KeybindsScreen(this)) }),
    )

    private fun etherwarpContainerFixFeature() = GuiFeature(
        "Etherwarp Container Fix",
        "Lets you etherwarp onto blocks you'd otherwise open or use when right-clicked up close, like crafting tables, hoppers, cauldrons and furnaces. Levers, skulls, chests and buttons still work as normal, for secrets.",
        ModConfig::isEtherwarpContainerFixEnabled,
        ModConfig::setEtherwarpContainerFixEnabled,
        emptyList(),
    )

    private fun spotifyLinkFeature() = GuiFeature(
        "Spotify",
        "Control Spotify from in-game with /ft spotify, and share your Jam link when someone in the party types !jam.",
        ModConfig::isSpotifyLinkEnabled,
        ModConfig::setSpotifyLinkEnabled,
        listOf(
            TextSetting(
                "Client ID",
                "From your own Spotify Developer app. Afterwards, run /frost spotify login in chat.",
                SPOTIFY_ID_MAX_LENGTH,
                { ModConfig.get().spotifyClientId.orEmpty() },
                { value -> value.trim().takeIf { it.isNotEmpty() }?.let(ModConfig::setSpotifyClientId) },
            ),
            TextSetting(
                "Jam Link",
                "Your Spotify Jam's invite link: in Spotify, start a Jam, then Invite > Copy link, and paste it here. Anyone in your party typing !jam in party chat gets it posted there to join.",
                JAM_LINK_MAX_LENGTH,
                { ModConfig.get().spotifyJamLink.orEmpty() },
                { value ->
                    if (value.isBlank()) ModConfig.setSpotifyJamLink(null)
                    else SpotifyJamRules.link(value)?.let(ModConfig::setSpotifyJamLink)
                },
            ),
            ToggleSetting(
                "Reply to !jam",
                "Posts your Jam link in party chat when anyone in the party, you included, types !jam.",
                ModConfig::isSpotifyJamReplyEnabled,
                ModConfig::setSpotifyJamReplyEnabled,
            ),
        ),
    )

    private fun hypixelApiFeature() = GuiFeature(
        "Hypixel API",
        "Your own API key, used to read each player's secrets for the run summary.",
        null,
        null,
        listOf(ActionSetting("Set API Key", "Enter or change your Hypixel API key.") { open(ApiKeyScreen(this)) }),
    )

    private fun contributionsFeature() = GuiFeature(
        "Contributions",
        "Tracks each player's rooms and secrets, and scores the run when it ends.",
        ModConfig::isDungeonContributionsEnabled,
        ModConfig::setDungeonContributionsEnabled,
        listOf(
            ActionSetting("Room Weights", "How much each room is worth toward the score.") { open(RoomWeightsScreen(this)) },
            TextSetting(
                "Chat Channel",
                "Where the score gets sent, such as /pc or /ac. Blank keeps it local to you.",
                CHAT_CHANNEL_MAX_LENGTH,
                { ModConfig.get().chatAnnounceChannel.orEmpty() },
                { ModConfig.setChatAnnounceChannel(it.trim()) },
            ),
        ),
    )

    private fun aimAssistFeature() = GuiFeature(
        "Aim Assist",
        "Pulls your aim toward Odin's etherwarp waypoints while sneaking with an Aspect of the Void.",
        ModConfig::isAimAssistEnabled,
        ModConfig::setAimAssistEnabled,
        listOf(
            SliderSetting(
                "Strength",
                "How strongly your aim gets pulled.",
                MIN_AIM_ASSIST_STRENGTH,
                MAX_AIM_ASSIST_STRENGTH,
                "%",
                ModConfig::getAimAssistStrength,
                ModConfig::setAimAssistStrength,
            ),
            ToggleSetting(
                "Edit",
                "Left-click a waypoint in-world to change which part of it the assist aims at. Also /frost aim edit.",
                { AimAssist.editMode },
                { AimAssist.editMode = it },
            ),
        ),
    )

    private fun mapInfoFeature() = GuiFeature(
        "Map Info",
        "Lines under the map, like Odin's Map Info. Works with Dungeon Map off too.\n\nSecrets: found (red), still needed for 300 score (yellow) and the dungeon's total (blue). A ? after the total means only part of the dungeon is on the map so far. Then the score, worked out the way NoammAddons does.\n\nBonus: Mimic, Prince, Bats (one per player who kills one) and Crypts, green once they're done. Then deaths.",
        ModConfig::isTotalSecretsEnabled,
        ModConfig::setTotalSecretsEnabled,
        listOf(
            ActionSetting("Move Map Info", "Drag it, or scroll over it to resize. Until it's moved, it sits just under the map.") { open(HudEditScreen(this)) },
            ToggleSetting(
                "Puzzles Line",
                "A third line with the dungeon's puzzles, red until they're done and green after. In Legit, each puzzle is ??? until it's been found.",
                ModConfig::isMapInfoPuzzlesEnabled,
                ModConfig::setMapInfoPuzzlesEnabled,
            ),
            ToggleSetting(
                "300 Score Portal",
                "Lights the blood room's portal to the boss up in Frost blue the moment the run reaches 300 score, going by the Map Info's score.",
                ModConfig::isBossPortalEnabled,
                ModConfig::setBossPortalEnabled,
            ),
            DropdownSetting(
                "Look",
                "Map Info's background, border and text color.",
                listOf(
                    ColorSetting(
                        "Background",
                        "The color behind the lines. It starts as the map's own background, and follows it until you pick another. Clear the box to follow the map again.",
                        ModConfig.getMapBackgroundColor(),
                        ModConfig::getMapInfoBackgroundColor,
                        ModConfig::setMapInfoBackgroundColor,
                    ),
                    ToggleSetting("Outline", "A border around the Map Info.", ModConfig::isMapInfoOutlineEnabled, ModConfig::setMapInfoOutlineEnabled),
                    ColorSetting("Outline Color", "The color of the border.", DEFAULT_OUTLINE_COLOR, ModConfig::getMapInfoOutlineColor, ModConfig::setMapInfoOutlineColor),
                    ColorSetting(
                        "Text Color",
                        "The color of the labels, like \"Secrets:\" and \"Score:\". The numbers keep their own colors: red, yellow and blue, and green once a bonus is done.",
                        DEFAULT_MAP_INFO_TEXT_COLOR,
                        ModConfig::getMapInfoTextColor,
                        ModConfig::setMapInfoTextColor,
                    ),
                ),
            ),
        ),
    )

    private fun dungeonMapFeature(): GuiFeature {
        val specialRoomToggles = FunnyMapLayout.SPECIAL_ROOM_TYPES.map { (label, type) ->
            ToggleSetting(
                label,
                "Show this room type's name on the map.",
                { ModConfig.isRoomNameShown(type) },
                { ModConfig.setRoomNameShown(type, it) },
                indent = ClickGuiLayout.SUB_INDENT,
                height = ClickGuiLayout.SUB_ROW_HEIGHT,
            )
        }
        val fillRoomToggles = FunnyMapLayout.FILL_ROOM_TYPES.map { (label, type) ->
            ToggleSetting(
                label,
                "Fill this room type too once it's completed.",
                { ModConfig.isRoomTypeFilled(type) },
                { ModConfig.setRoomTypeFilled(type, it) },
                indent = ClickGuiLayout.SUB_INDENT,
                height = ClickGuiLayout.SUB_ROW_HEIGHT,
            )
        }
        val roomColors = MAP_ROOM_COLORS.map { (label, type, note) ->
            ColorSetting(
                "$label Room",
                "The color of ${label.lowercase()} rooms on the map. Rooms not opened yet are a darker shade of it.$note Clear the box to go back to the Map Style's own color.",
                MapPainter.defaultRoomColor(ModConfig.getMapStyle(), type),
                { ModConfig.getMapRoomColor(type) },
                { ModConfig.setMapRoomColor(type, it) },
            )
        }
        return GuiFeature(
            "Dungeon Map",
            "A movable dungeon map on your HUD, showing the rooms that have been opened.",
            ModConfig::isFunnyMapEnabled,
            ModConfig::setFunnyMapEnabled,
            listOf(
                ActionSetting("Edit Map", "Drag the map to move it. Hold it and scroll to resize.") { open(FunnyMapMoveScreen(this)) },
                SelectorSetting(
                    "Map Style",
                    "How the map looks. Frost is Frost's own; NA, Odin and LCM look like NoammAddons', Odin's and LegitCatMod's dungeon maps. Works with Funny Map on or off.",
                    MapStyle.entries.map { it.label },
                    { ModConfig.getMapStyle().ordinal },
                    { ModConfig.setMapStyle(MapStyle.entries[it]) },
                ),
                KeybindSetting(
                    "Show in Boss",
                    "Hold this key in boss to show the map, which is hidden there otherwise. Click to set it, Esc to unbind.",
                    ModConfig::getBossMapKey,
                    ModConfig::setBossMapKey,
                ),
                DropdownSetting(
                    "Room Text",
                    "The names, secret counts and checkmarks written on rooms.",
                    listOf(
                        SliderSetting(
                            "Text Size",
                            "How big room names, secret counts and checkmarks are on the map.",
                            MIN_MAP_ELEMENT_SIZE,
                            MAX_MAP_ELEMENT_SIZE,
                            "%",
                            ModConfig::getFunnyMapTextSize,
                            ModConfig::setFunnyMapTextSize,
                        ),
                        SelectorSetting(
                            "NA Text",
                            "What the NA style writes on rooms, as NoammAddons' own Checkmark Style setting: checkmarks, secrets, room names, names and secrets, or secrets with puzzle names.",
                            NaRoomText.entries.map { it.label },
                            { ModConfig.getNaRoomText().ordinal },
                            { ModConfig.setNaRoomText(NaRoomText.entries[it]) },
                        ),
                        ToggleSetting(
                            "Limit Room Names",
                            "On: long names shrink to fit their rooms. Off: every name is the same size and can spill out. Frost style only - the others keep their own mod's text.",
                            ModConfig::isLimitRoomNamesEnabled,
                            ModConfig::setLimitRoomNamesEnabled,
                        ),
                        ChoiceSetting(
                            "L Room Names",
                            "Where an L-shaped room's name goes. Centered puts it between the two tiles side by side. Corner puts it on the tile where the L turns.",
                            listOf("Centered", "Corner"),
                            { if (ModConfig.isLRoomLabelCentered()) 0 else 1 },
                            { ModConfig.setLRoomLabelCentered(it == 0) },
                        ),
                        DropdownSetting("Special Room Names", "Choose which special rooms show their names.", specialRoomToggles),
                    ),
                ),
                DropdownSetting(
                    "Colors",
                    "The map's background and the color of each room type. Each starts as the Map Style's own.",
                    listOf(
                        ColorSetting(
                            "Background",
                            "The color behind the map's rooms, in any Map Style. It covers only as much of the map as the dungeon takes up. Clear the box to go back to the Map Style's own.",
                            MapPainter.defaultBackgroundColor(ModConfig.getMapStyle()),
                            ModConfig::getMapBackgroundColor,
                            ModConfig::setMapBackgroundColor,
                        ),
                        SelectorSetting(
                            "Map Outline",
                            "The border around the map. Style's Own: only where the Map Style has one, like Odin's black and NA's white. Or always, or never.",
                            MAP_OUTLINE_CHOICES,
                            ModConfig::getMapOutlineMode,
                            ModConfig::setMapOutlineMode,
                        ),
                        ColorSetting(
                            "Outline Color",
                            "The color of the border around the map. Clear the box to go back to the Map Style's own.",
                            MapPainter.defaultOutlineColor(ModConfig.getMapStyle()),
                            ModConfig::getMapOutlineColor,
                            ModConfig::setMapOutlineColor,
                        ),
                    ) + roomColors + ActionSetting("Reset Room Colors", "Puts every room color back to the Map Style's own.") { ModConfig.resetMapRoomColors() },
                ),
                DropdownSetting(
                    "Completed Rooms",
                    "Filling rooms with a solid color once they're done.",
                    listOf(
                        ToggleSetting(
                            "Fill Completed Rooms",
                            "Fills a room with a solid color once it's cleared and all its secrets are found. Frost style only.",
                            ModConfig::isFillCompletedRoomsEnabled,
                            ModConfig::setFillCompletedRoomsEnabled,
                        ),
                        ColorSetting(
                            "Fill Color",
                            "The color completed rooms get filled with.",
                            DEFAULT_FILL_COMPLETED_COLOR,
                            ModConfig::getFillCompletedColor,
                            ModConfig::setFillCompletedColor,
                        ),
                        DropdownSetting("Filled Room Types", "Choose which special rooms get filled as well.", fillRoomToggles),
                    ),
                ),
                DropdownSetting(
                    "Heads & Markers",
                    "Player heads, the blood rush line and prince crowns.",
                    listOf(
                        SliderSetting(
                            "Player Head Size",
                            "How big player heads are on the map.",
                            MIN_MAP_ELEMENT_SIZE,
                            MAX_MAP_ELEMENT_SIZE,
                            "%",
                            ModConfig::getFunnyMapHeadSize,
                            ModConfig::setFunnyMapHeadSize,
                        ),
                        ToggleSetting(
                            "Blood Rush Path",
                            "A line following the wither doors toward blood. Green reaches the blood door. Yellow goes as far as what's loaded so far.",
                            ModConfig::isBloodRushPathEnabled,
                            ModConfig::setBloodRushPathEnabled,
                        ),
                        DropdownSetting(
                            "Show Princes",
                            "A crown on every room a prince can be in.",
                            listOf(
                                ToggleSetting(
                                    "Enabled",
                                    "Shows the crowns. In Legit they come as the rooms are opened; in Funny they're all there at once.",
                                    ModConfig::isShowPrincesEnabled,
                                    ModConfig::setShowPrincesEnabled,
                                ),
                                ToggleSetting(
                                    "Hide on Kill",
                                    "Hides every crown once a prince is killed - from Hypixel's \"A Prince falls\" or a party's \"Prince Killed!\" message, which most dungeon mods send.",
                                    ModConfig::isHidePrincesOnKillEnabled,
                                    ModConfig::setHidePrincesOnKillEnabled,
                                ),
                                ChoiceSetting(
                                    "Icon Location",
                                    "Top Left puts the crown in the room's corner. Center puts it in the middle of the room, behind its name.",
                                    listOf("Top Left", "Center"),
                                    { if (ModConfig.isPrinceIconCenter()) 1 else 0 },
                                    { ModConfig.setPrinceIconCenter(it == 1) },
                                ),
                                SliderSetting(
                                    "Crown Size",
                                    "How big the crowns are on the map.",
                                    MIN_MAP_ELEMENT_SIZE,
                                    MAX_MAP_ELEMENT_SIZE,
                                    "%",
                                    ModConfig::getPrinceIconSize,
                                    ModConfig::setPrinceIconSize,
                                ),
                            ),
                        ),
                    ),
                ),
                ToggleSetting(
                    "Use NA Websocket",
                    "With NoammAddons installed, adds what its websocket shares to the map: rooms and doors other players have seen, and each room's secrets found. Frost only listens on NoammAddons' own connection, and never signs in to it itself.",
                    ModConfig::isNoammDataEnabled,
                    ModConfig::setNoammDataEnabled,
                ),
            ),
        )
    }

    private fun funnyMapFeature() = GuiFeature(
        "Funny Map",
        "Shows every room on Dungeon Map before it's been discovered, and turns on the features in here.",
        ModConfig::isFunnyModeEnabled,
        ModConfig::setFunnyModeEnabled,
        listOf(
            KeybindSetting(
                "Toggle Funny",
                "A key that turns Funny Map on and off. Click to set it, Esc to unbind.",
                ModConfig::getFunnyMapModeKey,
                ModConfig::setFunnyMapModeKey,
            ),
            ToggleSetting(
                "Star Mobs",
                "Marks where the starred mobs in your current room are on the map.",
                ModConfig::isStarMobsEnabled,
                ModConfig::setStarMobsEnabled,
            ),
        ),
    )

    private fun starMobEspFeature() = GuiFeature(
        "Star Mob ESP",
        "Highlights every starred mob through walls.",
        ModConfig::isStarMobEspEnabled,
        ModConfig::setStarMobEspEnabled,
        listOf(
            ColorSetting(
                "Color",
                "The highlight's color.",
                ClickGuiLayout.opaque(DEFAULT_STAR_MOB_ESP_COLOR),
                ModConfig::getStarMobEspColor,
                ModConfig::setStarMobEspColor,
            ),
            ChoiceSetting(
                "Mode",
                "Outline draws just the edges of each box. Filled colors it in as well.",
                listOf("Outline", "Filled"),
                { if (ModConfig.isStarMobEspFilled()) 1 else 0 },
                { ModConfig.setStarMobEspFilled(it == 1) },
            ),
        ),
    )

    private fun m5AutoUltFeature() = GuiFeature(
        "M5 Auto Ult",
        "As Healer or Tank, presses your drop key once about 10 seconds after entering the M5 boss, to use your ultimate.",
        ModConfig::isM5AutoUltEnabled,
        ModConfig::setM5AutoUltEnabled,
        emptyList(),
    )

    /** Chat Regex's rows: one dropdown per rule, then a button to add another. Adding or deleting
     * a rule swaps the feature's rows, keeping the dropdowns of rules that are still there - and
     * so whether each is open. */
    private fun chatRegexFeature(): GuiFeature {
        val rows = java.util.IdentityHashMap<ChatRegexRule, GuiSetting>()
        val feature = GuiFeature(
            "Chat Regex",
            "Reacts to chat messages you choose: shows text on screen and plays a sound when one comes in. Add a rule for each message.",
            ModConfig::isChatRegexEnabled,
            ModConfig::setChatRegexEnabled,
            emptyList(),
        )
        fun rebuild(added: ChatRegexRule? = null) {
            val rules = ModConfig.getChatRegexRules()
            rows.keys.removeIf { row -> rules.none { it === row } }
            val addButton = ActionSetting("Add Rule", "Adds a new rule. Type the chat message it should react to into it.") {
                rebuild(ModConfig.addChatRegexRule())
            }
            feature.settings = rules.map { rule -> rows.getOrPut(rule) { chatRegexRule(rule, open = rule === added) { rebuild() } } } + addButton
        }
        rebuild()
        return feature
    }

    private fun chatRegexRule(rule: ChatRegexRule, open: Boolean, onDelete: () -> Unit): GuiSetting {
        fun changed() = ModConfig.saveCurrent()
        val children = listOf(
            ToggleSetting("Enabled", "Turns this rule on or off.", { rule.enabled }, { rule.enabled = it; changed() }),
            TextSetting(
                "Message",
                "The chat message to react to. Matches anywhere in a line, ignoring case and color codes - like \"A Wither Key was picked up\".",
                CHAT_REGEX_MAX_LENGTH,
                { rule.pattern },
                { rule.pattern = it; changed() },
            ),
            ToggleSetting(
                "Regex",
                "Treats Message as a regular expression, like ^\\[BOSS\\] .+: or (\\w+) has obtained (\\w+) Key!. Its groups can go in Text as \$1, \$2...",
                { rule.regex },
                { rule.regex = it; changed() },
            ),
            ToggleSetting("Match Case", "Only matches with the same capitals.", { rule.matchCase }, { rule.matchCase = it; changed() }),
            ToggleSetting("Show Text", "Shows text on screen when the message comes in.", { rule.showText }, { rule.showText = it; changed() }),
            TextSetting(
                "Text",
                "What to show. Blank shows the chat message itself. \$1, \$2... put in a regex's groups, and & codes like &c work.",
                CHAT_REGEX_MAX_LENGTH,
                { rule.text },
                { rule.text = it; changed() },
            ),
            ColorSetting("Color", "The text's color.", 0xFFFFFFFF.toInt(), { rule.color }, { rule.color = it }),
            SliderSetting("Size", "How big the text is.", MIN_KEY_NOTIFICATION_SIZE, MAX_KEY_NOTIFICATION_SIZE, "%", { rule.size }, { rule.size = it; changed() }),
            SliderSetting(
                "Duration",
                "How long the text stays on screen.",
                MIN_KEY_NOTIFICATION_SECONDS,
                MAX_KEY_NOTIFICATION_SECONDS,
                "s",
                { rule.seconds },
                { rule.seconds = it; changed() },
            ),
            ActionSetting("Move Text", "Drag the text to move it. Hold it and scroll to resize.") {
                open(
                    TextMoveScreen(this, ChatRegex.sampleText(rule), rule.color, rule.x, rule.y, rule.size) { x, y, size ->
                        rule.x = x
                        rule.y = y
                        rule.size = size
                        changed()
                    },
                )
            },
            ToggleSetting("Play Sound", "Plays a sound when the message comes in.", { rule.playSound }, { rule.playSound = it; changed() }),
            SoundSetting(
                "Sound",
                "Which Minecraft sound to play. Click one in the list to choose it and hear it.",
                { Sounds.all },
                { rule.sound },
                { rule.sound = it; changed() },
            ) { Sounds.play(rule.sound, rule.volume, rule.pitch) },
            SliderSetting("Volume", "How loud the sound is.", 0, MAX_SOUND_VOLUME, "%", { rule.volume }, { rule.volume = it; changed() }),
            SliderSetting("Pitch", "How high the sound is. 100% is its normal pitch.", MIN_SOUND_PITCH, MAX_SOUND_PITCH, "%", { rule.pitch }, { rule.pitch = it; changed() }),
            ActionSetting("Test", "Shows the text and plays the sound as if the message had come in.") { ChatRegex.test(rule) },
            ActionSetting("Delete Rule", "Removes this rule.") {
                ModConfig.removeChatRegexRule(rule)
                onDelete()
            },
        )
        return DropdownSetting("Rule", "A chat message to react to, and what to do when it comes in.", children, open) {
            val number = ModConfig.getChatRegexRules().indexOfFirst { it === rule } + 1
            val message = when {
                rule.pattern.isBlank() -> "(no message yet)"
                ChatRegex.isBroken(rule) -> "(invalid regex)"
                rule.pattern.length > RULE_LABEL_LENGTH -> rule.pattern.take(RULE_LABEL_LENGTH) + ".."
                else -> rule.pattern
            }
            "$number. $message"
        }
    }

    private fun mimicFeature() = GuiFeature(
        "Mimic",
        "Tells your party when you kill the Mimic, a prince or a bat, with the messages other dungeon mods understand. Each is only sent by whoever got the kill.",
        ModConfig::isMimicEnabled,
        ModConfig::setMimicEnabled,
        listOf(
            ToggleSetting(
                "Mimic Message",
                "Sends \"Mimic Killed!\" when you kill the Mimic on floors 6 and 7 - unless someone in your party already has.",
                ModConfig::isMimicMessageEnabled,
                ModConfig::setMimicMessageEnabled,
            ),
            ToggleSetting(
                "Prince Message",
                "Sends \"Prince Killed!\" when you kill a prince - unless someone in your party already has.",
                ModConfig::isPrinceMessageEnabled,
                ModConfig::setPrinceMessageEnabled,
            ),
            ToggleSetting("Bat Message", "Sends \"Bat Killed!\" each time you kill a bat.", ModConfig::isBatMessageEnabled, ModConfig::setBatMessageEnabled),
        ),
    )

    private fun puzzleDoneFeature() = GuiFeature(
        "Puzzle Done Messages",
        "Tells your party the moment you finish a puzzle: the last blaze dying, the Creeper Beams creeper starting to ignite, or your last Tic Tac Toe move once the bot can only tie. Only sent by whoever solved it, once a run, and not if someone in your party already said it.",
        ModConfig::isPuzzleDoneEnabled,
        ModConfig::setPuzzleDoneEnabled,
        listOf(
            ToggleSetting("Blaze", "Sends \"Blaze Done!\" when you finish the Blaze puzzle.", ModConfig::isPuzzleDoneBlaze, ModConfig::setPuzzleDoneBlaze),
            ToggleSetting("Tic Tac Toe", "Sends \"Tic Tac Toe Done!\" on your last move, once the bot can only tie - a few seconds before Hypixel calls it solved.", ModConfig::isPuzzleDoneTicTacToe, ModConfig::setPuzzleDoneTicTacToe),
            ToggleSetting("Creeper Beams", "Sends \"Creeper Beams Done!\" when you finish Creeper Beams.", ModConfig::isPuzzleDoneCreeperBeams, ModConfig::setPuzzleDoneCreeperBeams),
        ),
    )

    private fun mathFeature() = GuiFeature(
        "Math",
        "Type a sum in chat, like 50*20, and the answer shows after it in green: = 1,000. Click the answer to put it in place of the sum; Enter still sends what you typed. + - * x and / work, with brackets, and k, m and b for thousands, millions and billions (1.5m/4). Rounded to 2 decimal places.",
        ModConfig::isMathEnabled,
        ModConfig::setMathEnabled,
        listOf(
            ToggleSetting(
                "Signs",
                "Works out a sum typed on a sign too, like the Bazaar's and Auction House's amount and price: type 64*9 and it sends 576 when you close it.",
                ModConfig::isMathSignsEnabled,
                ModConfig::setMathSignsEnabled,
            ),
        ),
    )

    private fun chatPingFeature() = GuiFeature(
        "Chat Ping",
        "Plays a sound when someone writes @ and your name in chat - if you're Steve, \"@Steve come to blood\". Not for your own messages.",
        ModConfig::isChatPingEnabled,
        ModConfig::setChatPingEnabled,
        listOf(
            SoundSetting(
                "Sound",
                "Which Minecraft sound to play. Click one in the list to choose it and hear it; scroll the list or search it.",
                { Sounds.all },
                ModConfig::getChatPingSound,
                ModConfig::setChatPingSound,
                ChatPing::playSound,
            ),
            SliderSetting("Volume", "How loud the sound is.", 0, MAX_SOUND_VOLUME, "%", ModConfig::getChatPingSoundVolume, ModConfig::setChatPingSoundVolume),
            SliderSetting(
                "Pitch",
                "How high the sound is. 100% is its normal pitch.",
                MIN_SOUND_PITCH,
                MAX_SOUND_PITCH,
                "%",
                ModConfig::getChatPingSoundPitch,
                ModConfig::setChatPingSoundPitch,
            ),
            ActionSetting("Play Sound", "Plays the sound as it's set up now.") { ChatPing.playSound() },
        ),
    )

    private fun autoRefillFeature() = GuiFeature(
        "Auto Refill",
        "Tops up your ender pearls and Superboom TNT from your sacks as you enter each dungeon, using Odin's /od ep and /od sb, two seconds apart. Needs Odin installed.",
        ModConfig::isAutoRefillEnabled,
        ModConfig::setAutoRefillEnabled,
        listOf(
            ToggleSetting("Ender Pearls", "Runs /od ep, filling your ender pearls back up to a stack from your sacks.", ModConfig::isAutoRefillPearls, ModConfig::setAutoRefillPearls),
            ToggleSetting("Superboom TNT", "Runs /od sb, filling your Superboom TNT back up to a stack from your sacks.", ModConfig::isAutoRefillSuperboom, ModConfig::setAutoRefillSuperboom),
        ),
    )

    private fun keyPickupFeature() = GuiFeature(
        "Key Pickup",
        "When a wither or blood key is picked up, shows it on screen and plays a sound. Each can be turned off in here.",
        ModConfig::isKeyPickupEnabled,
        ModConfig::setKeyPickupEnabled,
        listOf(
            ToggleSetting(
                "Only on BR Class",
                "Only notifies you, and plays the sound, while you're playing a class that blood rushes: Healer, Archer or Mage.",
                ModConfig::isKeyPickupBrClassOnly,
                ModConfig::setKeyPickupBrClassOnly,
            ),
            ToggleSetting(
                "Pickup Notification",
                "Shows \"Wither Key Picked Up\" or \"Blood Key Picked Up\" on screen.",
                ModConfig::isKeyNotificationEnabled,
                ModConfig::setKeyNotificationEnabled,
            ),
            ActionSetting("Move Notification", "Drag the notification to move it. Hold it and scroll to resize.") {
                open(
                    TextMoveScreen(
                        this,
                        KeyPickup.text(DungeonKey.WITHER),
                        ModConfig.getWitherKeyColor(),
                        ModConfig.getKeyNotificationX(),
                        ModConfig.getKeyNotificationY(),
                        ModConfig.getKeyNotificationSize(),
                    ) { x, y, size ->
                        ModConfig.setKeyNotificationPosition(x, y)
                        ModConfig.setKeyNotificationSize(size)
                    },
                )
            },
            SliderSetting(
                "Size",
                "How big the notification is.",
                MIN_KEY_NOTIFICATION_SIZE,
                MAX_KEY_NOTIFICATION_SIZE,
                "%",
                ModConfig::getKeyNotificationSize,
                ModConfig::setKeyNotificationSize,
            ),
            SliderSetting(
                "Duration",
                "How long the notification stays on screen.",
                MIN_KEY_NOTIFICATION_SECONDS,
                MAX_KEY_NOTIFICATION_SECONDS,
                "s",
                ModConfig::getKeyNotificationSeconds,
                ModConfig::setKeyNotificationSeconds,
            ),
            ColorSetting(
                "Wither Key Color",
                "The color of \"Wither Key Picked Up\".",
                DEFAULT_WITHER_KEY_COLOR,
                ModConfig::getWitherKeyColor,
                ModConfig::setWitherKeyColor,
            ),
            ColorSetting(
                "Blood Key Color",
                "The color of \"Blood Key Picked Up\".",
                DEFAULT_BLOOD_KEY_COLOR,
                ModConfig::getBloodKeyColor,
                ModConfig::setBloodKeyColor,
            ),
            ToggleSetting(
                "Pickup Sound",
                "Plays a sound when a key is picked up.",
                ModConfig::isKeySoundEnabled,
                ModConfig::setKeySoundEnabled,
            ),
            SoundSetting(
                "Sound",
                "Which Minecraft sound to play. Click one in the list to choose it and hear it; scroll the list or search it.",
                { Sounds.all },
                ModConfig::getKeySound,
                ModConfig::setKeySound,
                KeyPickup::playSound,
            ),
            SliderSetting("Volume", "How loud the sound is.", 0, MAX_SOUND_VOLUME, "%", ModConfig::getKeySoundVolume, ModConfig::setKeySoundVolume),
            SliderSetting(
                "Pitch",
                "How high the sound is. 100% is its normal pitch.",
                MIN_SOUND_PITCH,
                MAX_SOUND_PITCH,
                "%",
                ModConfig::getKeySoundPitch,
                ModConfig::setKeySoundPitch,
            ),
            ActionSetting("Play Sound", "Plays the sound as it's set up now.") { KeyPickup.playSound() },
        ),
    )

    private fun roomPbFeature() = GuiFeature(
        "Room PB",
        "Times how long you take to get every secret in a room, from your first secret to your last, so clearing mobs or leaving and coming back doesn't count. Says your time in chat and keeps your best for each room. Rooms with one secret, and rooms a teammate was in as a secret was found, aren't counted. See a room's PB with /ft rpb <room>.",
        ModConfig::isRoomPbEnabled,
        ModConfig::setRoomPbEnabled,
        emptyList(),
    )

    private fun instaclearFeature() = GuiFeature(
        "Instaclear Detection",
        "Shows a message in the middle of the screen when a blood rush room is instacleared: opened by a wither door before its mobs spawned, so it clears at once and its key never drops. Needs the room's chunks loaded to know it's on the blood rush.",
        ModConfig::isInstaclearEnabled,
        ModConfig::setInstaclearEnabled,
        listOf(
            TextSetting(
                "Message",
                "What the message says. Clear it to go back to \"Instacleared\".",
                INSTACLEAR_MESSAGE_MAX_LENGTH,
                ModConfig::getInstaclearMessage,
                ModConfig::setInstaclearMessage,
            ),
            ColorSetting(
                "Color",
                "The message's color.",
                DEFAULT_INSTACLEAR_COLOR,
                ModConfig::getInstaclearColor,
                ModConfig::setInstaclearColor,
            ),
            SliderSetting(
                "Duration",
                "How long the message stays on screen.",
                MIN_KEY_NOTIFICATION_SECONDS,
                MAX_KEY_NOTIFICATION_SECONDS,
                "s",
                ModConfig::getInstaclearSeconds,
                ModConfig::setInstaclearSeconds,
            ),
            ActionSetting("Test Message", "Shows the message as it's set up now.") { Instaclear.showAlert() },
            ToggleSetting(
                "Instaclear Sound",
                "Plays a sound when a blood rush room is instacleared.",
                ModConfig::isInstaclearSoundEnabled,
                ModConfig::setInstaclearSoundEnabled,
            ),
            SoundSetting(
                "Sound",
                "Which Minecraft sound to play. Click one in the list to choose it and hear it; scroll the list or search it.",
                { Sounds.all },
                ModConfig::getInstaclearSound,
                ModConfig::setInstaclearSound,
                Instaclear::playSound,
            ),
            SliderSetting("Volume", "How loud the sound is.", 0, MAX_SOUND_VOLUME, "%", ModConfig::getInstaclearSoundVolume, ModConfig::setInstaclearSoundVolume),
            SliderSetting(
                "Pitch",
                "How high the sound is. 100% is its normal pitch.",
                MIN_SOUND_PITCH,
                MAX_SOUND_PITCH,
                "%",
                ModConfig::getInstaclearSoundPitch,
                ModConfig::setInstaclearSoundPitch,
            ),
            ActionSetting("Play Sound", "Plays the sound as it's set up now.") { Instaclear.playSound() },
            ToggleSetting(
                "Chat Message",
                "Also tells your party in party chat, as \"[Frost] Room name Instacleared\".",
                ModConfig::isInstaclearChatEnabled,
                ModConfig::setInstaclearChatEnabled,
            ),
            ToggleSetting(
                "Auto Restart on IC",
                "Queues the same floor again with /joininstance after an instaclear, 30 seconds after the \"entered The Catacombs\" message, when Hypixel lets you queue again, then clicks the re-queue button in chat and the floor in the menu it opens. If someone else leads the party, it says \"!m5\" (or whichever floor) in party chat instead, for their mod to queue it.",
                ModConfig::isAutoRestartOnInstaclearEnabled,
                ModConfig::setAutoRestartOnInstaclearEnabled,
            ),
        ),
    )

    private fun bloodTimerFeature() = GuiFeature(
        "Blood Timer",
        "Shows on screen how long it's been since the blood door opened, can warn you to get back to blood a few seconds before the Kill Alert's time, and can alert you when it comes. The timer goes away at that time.",
        ModConfig::isBloodTimerEnabled,
        ModConfig::setBloodTimerEnabled,
        listOf(
            ToggleSetting(
                "Only on Mage",
                "Only runs the timer and its alerts while you're playing Mage.",
                ModConfig::isBloodTimerMageOnly,
                ModConfig::setBloodTimerMageOnly,
            ),
            ChoiceSetting(
                "Time",
                "Tick Time counts the server's ticks, 20 a second, the way NoammAddons' splits do, so it slows down with lag. Real Time is a stopwatch from the moment blood opens. The warning and the Kill Alert go by the same clock as the timer.",
                listOf("Tick Time", "Real Time"),
                { if (ModConfig.isBloodTimerServerTicks()) 0 else 1 },
                { ModConfig.setBloodTimerServerTicks(it == 0) },
            ),
            ActionSetting("Move Timer", "Drag the timer to move it. Hold it and scroll to resize.") {
                open(
                    TextMoveScreen(
                        this,
                        BloodTimer.sampleText,
                        ModConfig.getBloodTimerColor(),
                        ModConfig.getBloodTimerX(),
                        ModConfig.getBloodTimerY(),
                        ModConfig.getBloodTimerSize(),
                    ) { x, y, size ->
                        ModConfig.setBloodTimerPosition(x, y)
                        ModConfig.setBloodTimerSize(size)
                    },
                )
            },
            SliderSetting(
                "Timer Size",
                "How big the timer is.",
                MIN_KEY_NOTIFICATION_SIZE,
                MAX_KEY_NOTIFICATION_SIZE,
                "%",
                ModConfig::getBloodTimerSize,
                ModConfig::setBloodTimerSize,
            ),
            ColorSetting("Timer Color", "The timer's color.", DEFAULT_BLOOD_TIMER_COLOR, ModConfig::getBloodTimerColor, ModConfig::setBloodTimerColor),
            ToggleSetting(
                "Return to Blood Warning",
                "Warns you to get back to blood a few seconds before the Kill Alert's time.",
                ModConfig::isBloodWarningEnabled,
                ModConfig::setBloodWarningEnabled,
            ),
            SliderSetting(
                "Warning Time",
                "How long before the Kill Alert's time the Return to Blood warning comes.",
                MIN_BLOOD_WARNING_SECONDS,
                MAX_BLOOD_WARNING_SECONDS,
                "s",
                ModConfig::getBloodWarningSeconds,
                ModConfig::setBloodWarningSeconds,
            ),
            ToggleSetting(
                "Kill Alert",
                "Alerts you to kill the blood mobs once the time below has passed and the Watcher's \"Let's see how you can handle this.\" has gone from over his head - he's slow some runs, so it waits for that if it has to.",
                ModConfig::isBloodDoneAlertEnabled,
                ModConfig::setBloodDoneAlertEnabled,
            ),
            SliderSetting(
                "Kill Alert Time",
                "How long after blood opens the Kill Alert comes, and the timer ends.",
                MIN_BLOOD_KILL_SECONDS,
                MAX_BLOOD_KILL_SECONDS,
                "s",
                ModConfig::getBloodKillSeconds,
                ModConfig::setBloodKillSeconds,
            ),
            DropdownSetting(
                "Alert Settings",
                "What the warning and the Kill Alert say, their colors, where they show and their sound.",
                listOf(
                    TextSetting(
                        "Warning Message",
                        "What the warning says. Clear it to go back to \"Return to Blood!\".",
                        BLOOD_MESSAGE_MAX_LENGTH,
                        ModConfig::getBloodWarningMessage,
                        ModConfig::setBloodWarningMessage,
                    ),
                    ColorSetting("Warning Color", "The warning's color.", DEFAULT_BLOOD_WARNING_COLOR, ModConfig::getBloodWarningColor, ModConfig::setBloodWarningColor),
                    TextSetting(
                        "Kill Message",
                        "What the Kill Alert says. Clear it to go back to \"Kill Mobs!\".",
                        BLOOD_MESSAGE_MAX_LENGTH,
                        ModConfig::getBloodDoneMessage,
                        ModConfig::setBloodDoneMessage,
                    ),
                    ColorSetting("Kill Color", "The Kill Alert's color.", DEFAULT_BLOOD_DONE_COLOR, ModConfig::getBloodDoneColor, ModConfig::setBloodDoneColor),
                    ActionSetting("Move Alerts", "Drag the alerts to move them. Hold them and scroll to resize.") {
                        open(
                            TextMoveScreen(
                                this,
                                ModConfig.getBloodWarningMessage(),
                                ModConfig.getBloodWarningColor(),
                                ModConfig.getBloodAlertX(),
                                ModConfig.getBloodAlertY(),
                                ModConfig.getBloodAlertSize(),
                            ) { x, y, size ->
                                ModConfig.setBloodAlertPosition(x, y)
                                ModConfig.setBloodAlertSize(size)
                            },
                        )
                    },
                    SliderSetting(
                        "Alert Size",
                        "How big the alerts are.",
                        MIN_KEY_NOTIFICATION_SIZE,
                        MAX_KEY_NOTIFICATION_SIZE,
                        "%",
                        ModConfig::getBloodAlertSize,
                        ModConfig::setBloodAlertSize,
                    ),
                    SliderSetting(
                        "Duration",
                        "How long each alert stays on screen.",
                        MIN_KEY_NOTIFICATION_SECONDS,
                        MAX_KEY_NOTIFICATION_SECONDS,
                        "s",
                        ModConfig::getBloodAlertSeconds,
                        ModConfig::setBloodAlertSeconds,
                    ),
                    ActionSetting("Test Warning", "Shows the warning as it's set up now.") { BloodTimer.showWarning() },
                    ActionSetting("Test Kill Alert", "Shows the Kill Alert as it's set up now.") { BloodTimer.showDone() },
                    ToggleSetting(
                        "Alert Sound",
                        "Plays a sound with each alert.",
                        ModConfig::isBloodAlertSoundEnabled,
                        ModConfig::setBloodAlertSoundEnabled,
                    ),
                    SoundSetting(
                        "Sound",
                        "Which Minecraft sound to play. Click one in the list to choose it and hear it; scroll the list or search it.",
                        { Sounds.all },
                        ModConfig::getBloodAlertSound,
                        ModConfig::setBloodAlertSound,
                        BloodTimer::playSound,
                    ),
                    SliderSetting("Volume", "How loud the sound is.", 0, MAX_SOUND_VOLUME, "%", ModConfig::getBloodAlertSoundVolume, ModConfig::setBloodAlertSoundVolume),
                    SliderSetting(
                        "Pitch",
                        "How high the sound is. 100% is its normal pitch.",
                        MIN_SOUND_PITCH,
                        MAX_SOUND_PITCH,
                        "%",
                        ModConfig::getBloodAlertSoundPitch,
                        ModConfig::setBloodAlertSoundPitch,
                    ),
                    ActionSetting("Play Sound", "Plays the sound as it's set up now.") { BloodTimer.playSound() },
                ),
            ),
        ),
    )

    private fun m5ShittersFeature() = GuiFeature(
        "M5 Shitters",
        "Shows the names of players on the M5 Shitters list in red, in chat, Party Finder and the tab list. Click a party in Party Finder, or a red name in chat, to see why they're on it.",
        ModConfig::isM5ShittersEnabled,
        ModConfig::setM5ShittersEnabled,
        listOf(
            TextSetting(
                "Database",
                "A link to the list, by username or UUID: the M5 Shitters database to start with, or a Google Sheet, Pastebin, GitHub file, or any JSON, CSV or text. Clear it to use only players added with /frost shitters add.",
                SHITTERS_URL_MAX_LENGTH,
                ModConfig::getM5ShittersUrl,
            ) { url ->
                ModConfig.setM5ShittersUrl(url)
                M5Shitters.onUrlEdited()
            },
            ActionSetting("Reload List", "Fetches the list again now. It also updates on its own every 15 minutes.") { M5Shitters.reload() },
        ),
    )

    private fun partyFinderWarnFeature() = GuiFeature(
        "Party Finder Warn",
        "When someone joins through Party Finder, checks their profile and warns the party in party chat about anything toggled below, all in one line: \"[Frost] Warning <name> for: Missing 32 Prince shards\". The shard, armor, Spirit pet and completions checks need a Hypixel API key.",
        ModConfig::isPartyFinderWarnEnabled,
        ModConfig::setPartyFinderWarnEnabled,
        listOf(
            ToggleSetting(
                "Murkbat Shards",
                "Warns when their Murkbat attribute isn't maxed, with how many shards they're missing.",
                ModConfig::isPfWarnMurkbat,
                ModConfig::setPfWarnMurkbat,
            ),
            ToggleSetting(
                "Prince Shards",
                "Warns when their Prince attribute isn't maxed, with how many shards they're missing.",
                ModConfig::isPfWarnPrince,
                ModConfig::setPfWarnPrince,
            ),
            ToggleSetting(
                "Folf Shards",
                "Warns when their Folf attribute isn't maxed, with how many shards they're missing.",
                ModConfig::isPfWarnFolf,
                ModConfig::setPfWarnFolf,
            ),
            ToggleSetting(
                "Thorns / Reflection",
                "Warns when any armor piece they're wearing has Thorns or Reflection on it. Needs their inventory API on.",
                ModConfig::isPfWarnArmor,
                ModConfig::setPfWarnArmor,
            ),
            ToggleSetting(
                "Legendary Spirit Pet",
                "Warns when they don't own a Legendary Spirit pet (an Epic one holding a Tier Boost counts). With one, the first death in a run only costs 1 score instead of 2.",
                ModConfig::isPfWarnSpirit,
                ModConfig::setPfWarnSpirit,
            ),
            ToggleSetting(
                "Floor Completions",
                "Warns when they have fewer than 5 completions of the normal floor your group's queued for: an M5 or F5 group checks their F5 completions. The floor's read from the Group Builder menu, so this only works for groups you made.",
                ModConfig::isPfWarnCompletions,
                ModConfig::setPfWarnCompletions,
            ),
            ToggleSetting(
                "Shitter List",
                "Says in party chat when they're on the shitter list: \"Warning: <name> is on the shitter list for: <reason>\". Uses the M5 Shitters list, even with M5 Shitters off.",
                ModConfig::isPfWarnShitter,
                ModConfig::setPfWarnShitter,
            ),
        ),
    )

    private fun leapMenuFeature() = GuiFeature(
        "Leap Menu",
        "Shows the Spirit Leap and Infinileap menus as a 2x2 grid of your teammates, like NoammAddons'. Click one, or press 1 to 4, to leap to them.",
        ModConfig::isLeapMenuEnabled,
        ModConfig::setLeapMenuEnabled,
        listOf(
            // No tooltip: it says what it is. Auto is a cheat, so in Legit mode Easy cycles on to Normal.
            ChoiceSetting("Leap Mode", "", listOf("Normal", "Easy", "Auto"), ModConfig::getLeapMode, ModConfig::setLeapMode),
            SelectorSetting(
                "Leap Order",
                "Where everyone goes. A-Z Class: by class, then name. A-Z Name: by name. Odin Sorting: each class has its own corner, set by your own class, like Odin. No Sorting: the order Hypixel has them in.",
                LeapMenuRules.Sort.entries.map { it.label },
                ModConfig::getLeapMenuSort,
                ModConfig::setLeapMenuSort,
            ),
            ToggleSetting(
                "Fix Class Bug",
                "Frost remembers everyone's class for your party, so when Hypixel swaps classes around before a run, nobody moves. A class only changes when that player picks a new one (\"Steve selected the Mage Class!\"). When someone leaves, whoever joins next takes their class. See them with /ft classes, or fix one with /ft class <name> <class>.\n\nOff, the menu goes by the tab list's classes, like a normal leap menu.",
                ModConfig::isLeapMenuClassFixEnabled,
                ModConfig::setLeapMenuClassFixEnabled,
            ),
            SliderSetting("Menu Scale", "How big the leap menu is.", MIN_LEAP_MENU_SCALE, MAX_LEAP_MENU_SCALE, "%", ModConfig::getLeapMenuScale, ModConfig::setLeapMenuScale),
            ToggleSetting("Leap Keybinds", "Press 1, 2, 3 or 4 to leap to the player in that spot: top left, top right, bottom left, bottom right. In Easy mode's layout, 3 is the doorman in the middle and 4 is below them.", ModConfig::isLeapMenuKeysEnabled, ModConfig::setLeapMenuKeysEnabled),
            ToggleSetting("Announce Leap", "Says \"Leaping to <name>!\" in party chat when you leap.", ModConfig::isLeapAnnounceEnabled, ModConfig::setLeapAnnounceEnabled),
            DropdownSetting(
                "Doorman",
                "Easy Leap Mode: while you're playing Mage or Archer, puts the doorman right in the middle of the leap menu, under your cursor as the menu opens, so leaping to them takes no mouse movement. Your other teammates go two above and one below. Goes back to the usual grid as soon as the blood key is picked up.",
                listOf(
                    SelectorSetting(
                        "Class",
                        "The class that opens the wither doors.",
                        PartyClassRules.CLASSES,
                        { PartyClassRules.CLASSES.indexOf(ModConfig.getBloodRushDoorman()) },
                        { ModConfig.setBloodRushDoorman(PartyClassRules.CLASSES[it]) },
                    ),
                ),
            ).shownWhen { ModConfig.getLeapMode() == LEAP_MODE_EASY },
            ToggleSetting(
                "Light Up at Door",
                "Lights a teammate's box up once they're right next to a wither door that's still shut, so you know to leap.",
                ModConfig::isBloodRushDoorHighlightEnabled,
                ModConfig::setBloodRushDoorHighlightEnabled,
            ),
            ColorSetting("Light Up Color", "The color a teammate's box lights up.", DEFAULT_DOORMAN_READY_COLOR, ModConfig::getBloodRushDoorColor, ModConfig::setBloodRushDoorColor),
            ToggleSetting(
                "Leap Fix",
                "After a spirit leap, faces you the way the player you leaped to was facing when you clicked them - turned as you arrive, like RSM's Rotate Fix. Works from Hypixel's own leap menu too.",
                ModConfig::isLeapFixEnabled,
                ModConfig::setLeapFixEnabled,
            ).cheat(),
            SliderSetting(
                "Leap Fix Timeout",
                "How long after clicking a player the leap may take to arrive and still turn you, in ticks (20 a second).",
                LeapFixRules.MIN_TIMEOUT_TICKS,
                LeapFixRules.MAX_TIMEOUT_TICKS,
                " ticks",
                ModConfig::getLeapFixTimeout,
                ModConfig::setLeapFixTimeout,
            ).cheat(),
        ),
    )

    private fun glassDoorsFeature() = GuiFeature(
        "Glass Doors",
        "Turns the door out of the entrance room into glass.",
        ModConfig::isGlassDoorsEnabled,
        ModConfig::setGlassDoorsEnabled,
        listOf(
            ToggleSetting(
                "Wither Doors",
                "Turns wither doors into glass too.",
                ModConfig::isGlassWitherDoorsEnabled,
                ModConfig::setGlassWitherDoorsEnabled,
            ),
        ),
    )

    private fun fairyDoorEspFeature() = GuiFeature(
        "Door ESP",
        "Highlights doors through walls: wither doors, and the fairy room's way in and way out, so you can see which way to go. Each has its own look.",
        ModConfig::isFairyDoorEspEnabled,
        ModConfig::setFairyDoorEspEnabled,
        listOf(
            doorEspGroup(
                "Wither Doors", "Every wither door that's still shut.", ModConfig::isDoorEspWither, ModConfig::setDoorEspWither,
                ModConfig::isDoorEspWitherFilled, ModConfig::setDoorEspWitherFilled, ModConfig::getDoorEspWitherWidth, ModConfig::setDoorEspWitherWidth,
                DEFAULT_WITHER_DOOR_OUTLINE_COLOR, ModConfig::getDoorEspWitherOutlineColor, ModConfig::setDoorEspWitherOutlineColor,
                DEFAULT_WITHER_DOOR_FILL_COLOR, ModConfig::getDoorEspWitherFillColor, ModConfig::setDoorEspWitherFillColor,
                listOf(
                    SliderSetting(
                        "Doors Shown",
                        "How many wither doors to show: 1 is just the one out of the room you're in, 2 that and the next one along, and so on. $MAX_DOOR_ESP_COUNT shows them all.",
                        MIN_DOOR_ESP_COUNT, MAX_DOOR_ESP_COUNT, "", ModConfig::getDoorEspWitherCount, ModConfig::setDoorEspWitherCount,
                    ),
                ),
            ),
            doorEspGroup(
                "Enter Fairy Door",
                "The door into the fairy room. It's open from the start, so there's nothing there but the box. Goes once you've been in the fairy room.",
                ModConfig::isDoorEspFairyEnter, ModConfig::setDoorEspFairyEnter,
                ModConfig::isDoorEspEnterFilled, ModConfig::setDoorEspEnterFilled, ModConfig::getDoorEspEnterWidth, ModConfig::setDoorEspEnterWidth,
                DEFAULT_FAIRY_DOOR_OUTLINE_COLOR, ModConfig::getDoorEspEnterOutlineColor, ModConfig::setDoorEspEnterOutlineColor,
                DEFAULT_FAIRY_DOOR_FILL_COLOR, ModConfig::getDoorEspEnterFillColor, ModConfig::setDoorEspEnterFillColor,
            ),
            doorEspGroup(
                "Exit Fairy Door", "The wither door out of the fairy room, until it's opened.", ModConfig::isDoorEspFairyExit, ModConfig::setDoorEspFairyExit,
                ModConfig::isFairyDoorEspFilled, ModConfig::setFairyDoorEspFilled, ModConfig::getFairyDoorEspWidth, ModConfig::setFairyDoorEspWidth,
                DEFAULT_FAIRY_DOOR_OUTLINE_COLOR, ModConfig::getFairyDoorEspOutlineColor, ModConfig::setFairyDoorEspOutlineColor,
                DEFAULT_FAIRY_DOOR_FILL_COLOR, ModConfig::getFairyDoorEspFillColor, ModConfig::setFairyDoorEspFillColor,
            ),
            ToggleSetting(
                "Only Near Fairy",
                "Only shows the fairy doors while you're in the fairy room or the room before it. Off, they always show. Wither Doors always show.",
                ModConfig::isFairyDoorEspNearOnly,
                ModConfig::setFairyDoorEspNearOnly,
            ),
        ),
    )

    /** One kind of door in Door ESP: a dropdown with whether it shows and how its box looks. Its row
     * says "(off)" while it's hidden, so that shows without opening it. */
    private fun doorEspGroup(
        name: String,
        description: String,
        shown: () -> Boolean,
        setShown: (Boolean) -> Unit,
        filled: () -> Boolean,
        setFilled: (Boolean) -> Unit,
        width: () -> Int,
        setWidth: (Int) -> Unit,
        defaultOutline: Int,
        outline: () -> Int,
        setOutline: (Int) -> Unit,
        defaultFill: Int,
        fill: () -> Int,
        setFill: (Int) -> Unit,
        extra: List<GuiSetting> = emptyList(),
    ) = DropdownSetting(
        name,
        description,
        listOf(
            ToggleSetting("Show", description, shown, setShown),
            *extra.toTypedArray(),
            ChoiceSetting(
                "Mode",
                "Outline draws just the edges of the box. Filled Outline colors it in as well.",
                listOf("Outline", "Filled Outline"),
                { if (filled()) 1 else 0 },
                { setFilled(it == 1) },
            ),
            SliderSetting("Outline Width", "How thick the box's edges are.", MIN_ESP_WIDTH, MAX_ESP_WIDTH, "", width, setWidth),
            ColorSetting("Outline Color", "The color of the box's edges.", defaultOutline, outline, setOutline),
            ColorSetting("Fill Color", "The color inside the box, in Filled Outline mode. Lower its opacity to see through it.", defaultFill, fill, setFill),
        ),
        label = { if (shown()) name else "$name (off)" },
    )

    private fun customFovFeature() = GuiFeature(
        "Custom FOV",
        "Replaces your FOV from Video Settings, and can go past its 110 cap. Sprinting, speed and water still change it as normal.",
        ModConfig::isCustomFovEnabled,
        ModConfig::setCustomFovEnabled,
        listOf(
            SliderSetting("FOV", "Your field of view while Custom FOV is on.", MIN_CUSTOM_FOV, MAX_CUSTOM_FOV, "", ModConfig::getCustomFov, ModConfig::setCustomFov),
        ),
    )

    private fun autoUpdateFeature() = GuiFeature(
        "Auto Update",
        "Downloads new versions of Frost from GitHub in the background, and installs them when you close the game, deleting the old jar.",
        ModConfig::isAutoUpdateEnabled,
        ModConfig::setAutoUpdateEnabled,
        listOf(
            ToggleSetting("Releases", "Install full releases.", ModConfig::isAutoUpdateReleases, ModConfig::setAutoUpdateReleases),
            ToggleSetting("Betas", "Install betas too - newer, but less tested.", ModConfig::isAutoUpdateBetas, ModConfig::setAutoUpdateBetas),
            ActionSetting("Check Now", "Checks for an update straight away, and says in chat what it found.") { AutoUpdater.checkNow() },
        ),
    )

    private fun mapCycleHelperFeature() = GuiFeature(
        "Map Cycle Helper",
        "Helps find a dungeon with a short blood rush: alerts you to one, can queue the floor again until one turns up, and can tell your party the rooms. Reads the dungeon before it's been opened.",
        ModConfig::isMapCycleHelperEnabled,
        ModConfig::setMapCycleHelperEnabled,
        listOf(
            ToggleSetting(
                "Map Cycle",
                "Queues the same floor again 30 seconds after the \"entered The Catacombs\" message, when Hypixel lets you queue again, and clicks the re-queue button in chat and the floor in the menu it opens, until a blood rush below turns up. It keeps checking as more of the map loads, and never leaves a run that's started, unless you're solo.",
                ModConfig::isMapCycleEnabled,
                ModConfig::setMapCycleEnabled,
            ),
            ToggleSetting(
                "2 Room",
                "Alerts \"2 ROOMS\" and stops Map Cycle when the blood rush only goes through 2 rooms, not counting entrance, fairy and blood.",
                ModConfig::isMapCycleTwoRoom,
                ModConfig::setMapCycleTwoRoom,
            ),
            ToggleSetting(
                "Possible 2 Room",
                "Alerts \"2 ROOMS?\" and stops Map Cycle when the part of the dungeon that hasn't loaded could still make it 2 rooms.",
                ModConfig::isMapCyclePossibleTwoRoom,
                ModConfig::setMapCyclePossibleTwoRoom,
            ),
            ToggleSetting(
                "3 Room",
                "Alerts \"3 ROOMS\" and stops Map Cycle for a 3-room blood rush, or a shorter one.",
                ModConfig::isMapCycleThreeRoom,
                ModConfig::setMapCycleThreeRoom,
            ),
            ToggleSetting(
                "Possible 3 Room",
                "Alerts \"3 ROOMS?\" and stops Map Cycle when the part that hasn't loaded could still make it 3 rooms or fewer.",
                ModConfig::isMapCyclePossibleThreeRoom,
                ModConfig::setMapCyclePossibleThreeRoom,
            ),
            ToggleSetting(
                "Announce Blood Rush",
                "Tells your party the blood rush's rooms, like \"Blood Rush: Hallway / Cathedral (2)\", or \"Blood Rush: Red Blue / Pit / ? (Possible 3 room)\" while part of it hasn't loaded.",
                ModConfig::isAnnounceBloodRushEnabled,
                ModConfig::setAnnounceBloodRushEnabled,
            ),
            ToggleSetting(
                "Auto Party",
                AUTO_PARTY_DESCRIPTION,
                ModConfig::isAutoPartyEnabled,
                ModConfig::setAutoPartyEnabled,
            ),
        ) + autoPartySettings(),
    )

    // Auto Party isn't a cheat, but in Cheat mode it's a setting of Map Cycle Helper. Legit mode
    // hides that, so it gets a row of its own there instead.
    private fun autoPartyFeature() = GuiFeature(
        "Auto Party",
        AUTO_PARTY_DESCRIPTION,
        ModConfig::isAutoPartyEnabled,
        ModConfig::setAutoPartyEnabled,
        autoPartySettings(),
    )

    private fun autoPartySettings() = listOf(
        KeybindSetting(
            "Party Key",
            "The key that sends the party invite. Click to set it, Esc to unbind.",
            ModConfig::getAutoPartyKey,
            ModConfig::setAutoPartyKey,
        ),
        TextSetting(
            "Party Command",
            "Sent instead of the saved party, like /p [user1] [user2] ... [user5]. Leave it blank to use the saved party.",
            AUTO_PARTY_COMMAND_MAX_LENGTH,
            ModConfig::getAutoPartyCommand,
            { ModConfig.setAutoPartyCommand(it.trim()) },
        ),
        ActionSetting("Show Saved Party", "Says in chat who's in the saved party.") { MapCycle.showSavedParty() },
    )

    private fun lagTimeFeature() = GuiFeature(
        "Lag Time",
        "When a run ends, says in chat how much time the server lost to lag, from how far its tick clock fell behind real time, and how long the run really took: Hypixel's time for it, less the lag.",
        ModConfig::isLagTimeEnabled,
        ModConfig::setLagTimeEnabled,
        emptyList(),
    )

    private fun sessionInfoFeature() = GuiFeature(
        "Session Info",
        "This session's runs at a glance, every floor together: runs completed and chests still to open, average run time and runs per hour, roughly what they've made (what opened chests really made, plus your usual profit per run for the rest), the Catacombs and class XP they gave, how long the session has run, and the downtime between runs. Each line can be turned off or moved. Shown in runs and the Dungeon Hub as you pick under Show In; with your inventory open, its buttons reset the session (click twice) or pause it. Move it with /ft edithud.",
        ModConfig::isSessionInfoEnabled,
        ModConfig::setSessionInfoEnabled,
        listOf(
            ToggleButtonsSetting(
                "Show In",
                "Where it shows. In the Dungeon Hub: always, or only with your inventory open. In runs, any you pick: always, with your inventory open, or in the bossfight. Its buttons work wherever it shows with your inventory open.",
                listOf(
                    ToggleButtonsSetting.Group(
                        "Dungeon Hub", SessionInfoRules.HUB_SHOW, exclusive = true,
                        ModConfig::getSessionInfoShowHub, ModConfig::setSessionInfoShowHub,
                    ),
                    ToggleButtonsSetting.Group(
                        "Dungeon Runs", SessionInfoRules.RUN_SHOW, exclusive = false,
                        ModConfig::getSessionInfoShowRuns, ModConfig::setSessionInfoShowRuns,
                    ),
                ),
            ),
            OrderedToggleSetting(
                "Lines",
                "Turn each line on or off, and move it up or down with the arrows.",
                SessionInfoRules.LINES,
                ModConfig::getSessionInfoOrder,
                ModConfig::setSessionInfoOrder,
                { id -> id !in ModConfig.getSessionInfoHidden() },
                ModConfig::setSessionInfoLineShown,
            ),
            ToggleSetting(
                "Background",
                "The dark rounded card behind it. Off, just its text and buttons show, the grey text in white with a shadow.",
                ModConfig::isSessionInfoBackgroundEnabled,
                ModConfig::setSessionInfoBackgroundEnabled,
            ),
        ),
    )

    private fun profitTrackerFeature() = GuiFeature(
        "Profit Tracker",
        "In the Dungeon Hub, shows what your runs' Croesus chests were worth, per floor: every drop at live prices, chest costs, Dungeon Chest Keys and Kismet Feathers, the profit, and the profit per hour, over time in runs and over real time with queueing included. Runs are recorded as you finish them and matched to their chests when you open them at Croesus, by hand or with Auto Croesus. Open your inventory in the hub for its controls: Session or All-time, the floor (arrows step through F1 to M7), a reset for the session (click it twice), and a chevron that folds it down to its profit. Drag drops to reorder them, or click one to leave it out. /ft tracker reset forgets the floor showing.",
        ModConfig::isProfitTrackerEnabled,
        ModConfig::setProfitTrackerEnabled,
        listOf(
            ActionSetting("Move HUD", "Drag the tracker to move it. Scroll over it to resize.") { open(HudEditScreen(this)) },
            SliderSetting(
                "Drops Shown",
                "How many drops are listed, most valuable first. The rest are added up in one line.",
                1,
                MAX_PROFIT_ITEMS_SHOWN,
                "",
                ModConfig::getProfitItemsShown,
                ModConfig::setProfitItemsShown,
            ),
            ToggleSetting("Background", "The dark rounded card behind the tracker. Off, just its text and controls show, the grey text in white with a shadow.", ModConfig::isProfitHudBackgroundEnabled, ModConfig::setProfitHudBackgroundEnabled),
        ),
    )

    private fun croesusFeature() = GuiFeature(
        "Croesus",
        "Tracks your unopened Croesus chests, and warns you when you reach 55 (you can change that under HUD Look). The count updates in the Dungeon Hub.",
        ModConfig::isCroesusEnabled,
        ModConfig::setCroesusEnabled,
        listOf(
            ToggleSetting(
                "Chest Count HUD",
                "Shows how many unopened chests you have on your HUD.",
                ModConfig::isCroesusHudEnabled,
                ModConfig::setCroesusHudEnabled,
            ),
            ActionSetting("Move HUD", "Drag the chest count to move it. Scroll over it to resize.") { open(CroesusHudMoveScreen(this)) },
            DropdownSetting(
                "HUD Look",
                "What the chest count says, its colors, size and background, and when it warns you.",
                listOf(
                    SelectorSetting(
                        "Label",
                        "What the chest count says before the count.",
                        Croesus.LABELS.map { if (it.isEmpty()) "Just the Count" else it.trim() },
                        ModConfig::getCroesusHudLabel,
                        ModConfig::setCroesusHudLabel,
                    ),
                    SliderSetting(
                        "HUD Scale",
                        "How big the chest count is.",
                        (MIN_HUD_SCALE * 100).toInt(),
                        (MAX_HUD_SCALE * 100).toInt(),
                        "%",
                        { Math.round(ModConfig.getCroesusHudScale() * 100) },
                        { ModConfig.setCroesusHudScale(it / 100f) },
                    ),
                    ColorSetting("Text Color", "The chest count's color.", DEFAULT_CROESUS_TEXT_COLOR, ModConfig::getCroesusHudColor, ModConfig::setCroesusHudColor),
                    ToggleSetting("Text Shadow", "A shadow under the chest count's text.", ModConfig::isCroesusHudShadowEnabled, ModConfig::setCroesusHudShadowEnabled),
                    ToggleSetting("Background", "A box behind the chest count.", ModConfig::isCroesusHudBackgroundEnabled, ModConfig::setCroesusHudBackgroundEnabled),
                    ColorSetting("Background Color", "The color of the box behind the chest count.", DEFAULT_HUD_BACKGROUND_COLOR, ModConfig::getCroesusHudBackgroundColor, ModConfig::setCroesusHudBackgroundColor),
                    SliderSetting(
                        "Warn At",
                        "How many unopened chests turn the count to the warning color. Hypixel stops at $CROESUS_CHEST_LIMIT.",
                        1,
                        CROESUS_CHEST_LIMIT,
                        " chests",
                        ModConfig::getCroesusWarningAt,
                        ModConfig::setCroesusWarningAt,
                    ),
                    ColorSetting("Warning Color", "The chest count's color once it reaches Warn At, and the warning's.", DEFAULT_CROESUS_WARNING_COLOR, ModConfig::getCroesusWarningColor, ModConfig::setCroesusWarningColor),
                    ToggleSetting(
                        "Warning Alert",
                        "Flashes \"55/60 Unopened Chests!\" on screen for a few seconds when the count goes up past Warn At, and on every world change while it's still there.",
                        ModConfig::isCroesusWarningAlertEnabled,
                        ModConfig::setCroesusWarningAlertEnabled,
                    ),
                ),
            ),
            ToggleSetting(
                "Auto Croesus",
                "Adds a panel beside the Croesus menu. Click its Start, standing next to Croesus, and it claims every run's chests for you, picking the most profitable from live Bazaar and auction prices, and clicking Croesus again each time a chest closes the menu. Its Kismet toggle rerolls each run's Bedrock chest with a Kismet Feather first, and is off every time you open the menu. Click Stop or close the menu to stop it. Clicks menus for you, which Hypixel's rules don't allow.",
                ModConfig::isAutoCroesusEnabled,
                ModConfig::setAutoCroesusEnabled,
            ).cheat(),
            DropdownSetting("Auto Croesus Settings", "How Auto Croesus clicks, and when it uses a Dungeon Chest Key or a Kismet Feather.", autoCroesusSettings()).cheat(),
        ),
    )

    private fun autoCroesusSettings() = listOf(
        SliderSetting(
            "Click Delay",
            "How long it waits between clicks.",
            MIN_AUTO_CROESUS_DELAY,
            MAX_AUTO_CROESUS_DELAY,
            "ms",
            ModConfig::getAutoCroesusDelay,
            ModConfig::setAutoCroesusDelay,
        ),
        ToggleSetting(
            "Random Delay",
            "Adds a random amount, up to the Random Delay Max, on top of the Click Delay - picked again for every click, so no two waits are the same.",
            ModConfig::isAutoCroesusRandomDelayEnabled,
            ModConfig::setAutoCroesusRandomDelayEnabled,
        ),
        SliderSetting(
            "Random Delay Max",
            "The most Random Delay adds to a click. At 400ms Click Delay and 200ms here, each click waits somewhere from 400 to 600ms.",
            MIN_AUTO_CROESUS_RANDOM_DELAY,
            MAX_AUTO_CROESUS_RANDOM_DELAY,
            "ms",
            ModConfig::getAutoCroesusRandomDelayMax,
            ModConfig::setAutoCroesusRandomDelayMax,
        ),
        ToggleSetting(
            "Use Dungeon Chest Key",
            "Also opens the second most profitable chest with a Dungeon Chest Key, when it makes more than the key sells for plus the Key Profit Threshold.",
            ModConfig::isAutoCroesusUseKeyEnabled,
            ModConfig::setAutoCroesusUseKeyEnabled,
        ),
        SliderSetting(
            "Key Profit Threshold",
            "How much more than a Dungeon Chest Key's live price the second chest has to make. At 100k with a key at 320k, it has to make 420k.",
            0,
            MAX_AUTO_CROESUS_KEY_EXTRA,
            "k",
            ModConfig::getAutoCroesusKeyExtra,
            ModConfig::setAutoCroesusKeyExtra,
        ),
        SliderSetting(
            "Kismet Keep Above",
            "With the panel's Kismet on, a Bedrock chest worth at least this much is kept instead of rerolled.",
            0,
            MAX_KISMET_KEEP_ABOVE,
            "M",
            ModConfig::getAutoCroesusKismetKeepAbove,
            ModConfig::setAutoCroesusKismetKeepAbove,
        ),
        ActionSetting("Refresh Prices", "Gets prices again now, and says in chat what a Dungeon Chest Key sells for.") { AutoCroesus.refreshPrices() },
        ToggleSetting(
            "Use Ignored Drops",
            "Turn off to count every drop at its price again without clearing your Ignored Drops list - say, to keep an ironman list and switch it off on a regular profile.",
            ModConfig::isCroesusIgnoreDropsEnabled,
            ModConfig::setCroesusIgnoreDropsEnabled,
        ),
        ActionSetting("Ignored Drops", "Drops to count as worth nothing, so a chest isn't opened for them - for ironman, say. None are ignored unless you choose them.") {
            open(IgnoredDropsScreen(this))
        },
    )

    companion object {
        // Map Outline's choices, in ModConfig.mapOutlineMode's order.
        private val MAP_OUTLINE_CHOICES = listOf("Style's Own", "Always", "Never")

        // The Dungeon Map's room colors: the name shown, the room type, and anything more to say about it.
        private val MAP_ROOM_COLORS = listOf(
            Triple("Normal", "NORMAL", ""),
            Triple("Rare", "RARE", " Only the Frost and LCM styles tell these apart. The others use the Normal color."),
            Triple("Entrance", "ENTRANCE", ""),
            Triple("Blood", "BLOOD", ""),
            Triple("Fairy", "FAIRY", ""),
            Triple("Miniboss", "CHAMPION", ""),
            Triple("Puzzle", "PUZZLE", ""),
            Triple("Trap", "TRAP", ""),
        )

        private const val SEARCH_WIDTH = 120
        private const val SEARCH_HEIGHT = 18
        private const val SEARCH_TEXT_HEIGHT = 10
        private const val SEARCH_TEXT_INSET = 4
        private const val SEARCH_BOTTOM_MARGIN = 30
        private const val SEARCH_MAX_LENGTH = 18
        private const val SEARCH_PLACEHOLDER = "Search..."

        private const val BACKDROP_TOP = 0x64000000
        private const val BACKDROP_BOTTOM = 0x96000000.toInt()
        private const val MAX_FRAME_MILLIS = 100f

        private const val TOOLTIP_DELAY_NANOS = 500_000_000L
        private const val TOOLTIP_WIDTH = 180
        private const val TOOLTIP_PADDING = 5
        private const val TOOLTIP_CURSOR_GAP = 10

        private const val MODE_LEGIT = "Legit"
        private const val MODE_CHEAT = "Cheat"
        private const val MODE_PADDING = 7
        private const val MODE_HEIGHT = 11
        private const val MODE_RAISE = 4
        private val MODE_CHEAT_COLOR = 0xFFC83C3C.toInt()
        private const val MODE_TOOLTIP =
            "Legit hides every feature that's against Hypixel's rules (the ones marked \u26A0) and keeps them all off.\n\nCheat shows them again. Each one keeps its own on/off setting either way."

        private const val SPOTIFY_ID_MAX_LENGTH = 64
        private const val JAM_LINK_MAX_LENGTH = 200
        private const val CHAT_CHANNEL_MAX_LENGTH = 16
        private const val AUTO_PARTY_COMMAND_MAX_LENGTH = 100
        private const val AUTO_PARTY_DESCRIPTION =
            "Saves your last full party from a dungeon. The Party Key invites them all, then warps the party in 2 seconds after everyone has joined."
        private const val SHITTERS_URL_MAX_LENGTH = 512
        private const val CHAT_REGEX_MAX_LENGTH = 256
        private const val INSTACLEAR_MESSAGE_MAX_LENGTH = 64
        private const val RULE_LABEL_LENGTH = 16
    }
}
