package com.frost.party

import java.io.DataInput
import java.io.DataInputStream
import java.util.Base64
import java.util.zip.GZIPInputStream

/**
 * Just enough of Minecraft's NBT format to read the item data the Hypixel API hands back -
 * base64 of gzipped NBT, like an inventory's `data` - into plain Kotlin values: a compound is a
 * Map, a list is a List, and numbers and strings are themselves. Kept free of Minecraft types so
 * it's unit-testable, and so it doesn't depend on how the game's own NBT classes change.
 */
object Nbt {
    /** [data] decoded, or null if it isn't valid. */
    fun readBase64Gzip(data: String): Map<String, Any?>? = runCatching {
        val bytes = Base64.getDecoder().decode(data.trim())
        DataInputStream(GZIPInputStream(bytes.inputStream())).use { input ->
            val type = input.readByte().toInt()
            if (type != COMPOUND) return null
            input.readUTF()
            @Suppress("UNCHECKED_CAST")
            payload(input, type) as Map<String, Any?>
        }
    }.getOrNull()

    private fun payload(input: DataInput, type: Int): Any? = when (type) {
        BYTE -> input.readByte()
        SHORT -> input.readShort()
        INT -> input.readInt()
        LONG -> input.readLong()
        FLOAT -> input.readFloat()
        DOUBLE -> input.readDouble()
        BYTE_ARRAY -> ByteArray(input.readInt()).also(input::readFully)
        STRING -> input.readUTF()
        LIST -> {
            val itemType = input.readByte().toInt()
            List(input.readInt()) { payload(input, itemType) }
        }
        COMPOUND -> buildMap {
            while (true) {
                val itemType = input.readByte().toInt()
                if (itemType == END) break
                put(input.readUTF(), payload(input, itemType))
            }
        }
        INT_ARRAY -> IntArray(input.readInt()) { input.readInt() }
        LONG_ARRAY -> LongArray(input.readInt()) { input.readLong() }
        else -> error("unknown NBT tag type $type")
    }

    private const val END = 0
    private const val BYTE = 1
    private const val SHORT = 2
    private const val INT = 3
    private const val LONG = 4
    private const val FLOAT = 5
    private const val DOUBLE = 6
    private const val BYTE_ARRAY = 7
    private const val STRING = 8
    private const val LIST = 9
    private const val COMPOUND = 10
    private const val INT_ARRAY = 11
    private const val LONG_ARRAY = 12
}
