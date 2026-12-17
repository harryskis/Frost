package com.frost.dungeon

import com.frost.Frost
import com.frost.config.ModConfig
import net.fabricmc.loader.api.FabricLoader

/**
 * Listens in on NoammAddons' own websocket connection, when it's installed, for the room, door
 * and secret data it shares between players in a dungeon - and feeds it to [FunnyMap].
 *
 * Frost never connects or signs in to Noamm's server itself: Noamm is fine with other mods
 * using NoammAddons' existing connection, but not with them authenticating to it. So this only
 * hears what NoammAddons has already received, through the event it posts for every message.
 * It sends nothing.
 *
 * Found by reflection, so Frost builds and runs the same without NoammAddons. Confirmed against
 * NoammAddons 1.3.3 and 1.3.7 for 26.3; if a later version renames any of this, it's logged once
 * and quietly does nothing.
 */
object NoammBridge {
    private const val MOD_ID = "noammaddons"
    // The event NoammAddons posts with each message, newest name first: 1.3.7 renamed it from
    // the one 1.3.3 used. The message itself is the same raw JSON either way.
    private val MESSAGE_EVENTS = listOf(
        "com.github.noamm9.event.impl.WebSocketMessageEvent",
        "com.github.noamm9.event.impl.WebSocketEvent\$Payload",
    )
    private const val LISTENER = "com.github.noamm9.event.EventListener"
    private const val PRIORITY = "com.github.noamm9.event.priority.EventPriority"

    // How many messages have come in, for the log - to tell an idle connection from a broken one.
    private var received = 0

    fun register() {
        if (!FabricLoader.getInstance().isModLoaded(MOD_ID)) return
        try {
            val payloadClass = MESSAGE_EVENTS.firstNotNullOfOrNull { name -> runCatching { Class.forName(name) }.getOrNull() }
                ?: throw ClassNotFoundException("none of ${MESSAGE_EVENTS.joinToString()}")
            val getMessage = payloadClass.getMethod("getMessage")
            val priorityClass = Class.forName(PRIORITY)
            val low = priorityClass.enumConstants.first { (it as Enum<*>).name == "LOW" }
            val callback: (Any?) -> Unit = { context ->
                val event = context?.javaClass?.getMethod("getEvent")?.invoke(context)
                (event?.let { getMessage.invoke(it) } as? String)?.let(::onMessage)
            }
            val listener = Class.forName(LISTENER)
                .getConstructor(Class::class.java, priorityClass, Boolean::class.javaPrimitiveType, Function1::class.java)
                .newInstance(payloadClass, low, false, callback)
            listener.javaClass.getMethod("register").invoke(listener)
            Frost.logger.info("Listening to NoammAddons' websocket for shared dungeon data (${payloadClass.simpleName})")
        } catch (e: ReflectiveOperationException) {
            Frost.logger.warn("Couldn't listen to NoammAddons' websocket - its classes may have changed", e)
        } catch (e: RuntimeException) {
            Frost.logger.warn("Couldn't listen to NoammAddons' websocket - its classes may have changed", e)
        }
    }

    /** Posted by NoammAddons on the game thread, so it's safe to hand straight to [FunnyMap]. */
    private fun onMessage(json: String) {
        if (!ModConfig.isNoammDataEnabled() || !FunnyMap.inCatacombs) return
        val message = NoammMessages.parse(json) ?: return
        if (received++ % LOG_EVERY == 0) Frost.logger.info("NoammAddons shared data #$received: $message")
        FunnyMap.onShared(message)
    }

    private const val LOG_EVERY = 25
}
