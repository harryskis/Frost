package com.frost.ui

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A shape for Frost's GUI, in real screen pixels from the canvas's origin. Shapes are plain data,
 * so a frame's can be compared with the last frame's: when nothing changed, the picture painted
 * from them is drawn again as it was.
 */
sealed interface UiShape {
    /** The pixels it can touch: left, top, right, bottom (right and bottom not included). */
    fun bounds(): IntArray

    fun paint(raster: UiRaster)
}

/** A rectangle with its corners rounded to [radius] pixels, its edges on whole pixels. */
data class RoundRect(val left: Int, val top: Int, val right: Int, val bottom: Int, val radius: Float, val color: Int) : UiShape {
    override fun bounds() = intArrayOf(left, top, right, bottom)

    override fun paint(raster: UiRaster) {
        if (right <= left || bottom <= top) return
        val r = radius.coerceIn(0f, min(right - left, bottom - top) / 2f)
        for (y in max(top, raster.top) until min(bottom, raster.bottom)) {
            val cy = y + 0.5f
            val dy = max(max(top + r - cy, cy - (bottom - r)), 0f)
            for (x in max(left, raster.left) until min(right, raster.right)) {
                val cx = x + 0.5f
                val dx = max(max(left + r - cx, cx - (right - r)), 0f)
                // Off the corners every pixel is fully in, the edges being on whole pixels; in a corner,
                // how much of the pixel is inside the curve.
                val coverage = if (dx <= 0f || dy <= 0f) 1f else (r + 0.5f - sqrt(dx * dx + dy * dy)).coerceIn(0f, 1f)
                raster.blend(x, y, color, coverage)
            }
        }
    }
}

/** A soft shadow around a rounded rectangle, fading to nothing [spread] pixels out. */
data class Shadow(val left: Int, val top: Int, val right: Int, val bottom: Int, val radius: Float, val spread: Float, val color: Int) : UiShape {
    override fun bounds(): IntArray {
        val grow = ceil(spread).toInt()
        return intArrayOf(left - grow, top - grow, right + grow, bottom + grow)
    }

    override fun paint(raster: UiRaster) {
        val (minX, minY, maxX, maxY) = bounds().toList()
        val centerX = (left + right) / 2f
        val centerY = (top + bottom) / 2f
        val r = radius.coerceIn(0f, min(right - left, bottom - top) / 2f)
        val halfW = (right - left) / 2f - r
        val halfH = (bottom - top) / 2f - r
        for (y in max(minY, raster.top) until min(maxY, raster.bottom)) {
            val qy = abs(y + 0.5f - centerY) - halfH
            for (x in max(minX, raster.left) until min(maxX, raster.right)) {
                val qx = abs(x + 0.5f - centerX) - halfW
                // How far outside the rounded rectangle, by its distance field.
                val outside = sqrt(max(qx, 0f).let { it * it } + max(qy, 0f).let { it * it })
                val distance = outside + min(max(qx, qy), 0f) - r
                if (distance >= spread) continue
                val t = (distance / spread).coerceIn(0f, 1f)
                raster.blend(x, y, color, (1 - t) * (1 - t))
            }
        }
    }
}

enum class IconKind { PAUSE, PLAY, RESET, CHEVRON_DOWN, CHEVRON_RIGHT, CHEVRON_LEFT }

/** An icon in a [size] pixel square at [x], [y], smoothed by sampling each pixel 4 by 4 times. */
data class Icon(val kind: IconKind, val x: Float, val y: Float, val size: Float, val color: Int) : UiShape {
    override fun bounds() = intArrayOf(floor(x).toInt(), floor(y).toInt(), ceil(x + size).toInt(), ceil(y + size).toInt())

    override fun paint(raster: UiRaster) {
        val (minX, minY, maxX, maxY) = bounds().toList()
        for (py in max(minY, raster.top) until min(maxY, raster.bottom)) {
            for (px in max(minX, raster.left) until min(maxX, raster.right)) {
                var hits = 0
                for (sy in 0 until SAMPLES) for (sx in 0 until SAMPLES) {
                    val u = (px + (sx + 0.5f) / SAMPLES - x) / size
                    val v = (py + (sy + 0.5f) / SAMPLES - y) / size
                    if (inside(u, v)) hits++
                }
                raster.blend(px, py, color, hits / (SAMPLES * SAMPLES).toFloat())
            }
        }
    }

    /** Whether a point of the icon's unit square, 0 to 1 across and down, is part of it. */
    private fun inside(u: Float, v: Float): Boolean = when (kind) {
        IconKind.PAUSE -> bar(u, v, 0.14f) || bar(u, v, 0.86f - BAR)
        IconKind.PLAY -> {
            // A triangle pointing right.
            val left = 0.2f
            val tip = 0.9f
            u in left..tip && abs(v - 0.5f) <= 0.4f * (tip - u) / (tip - left)
        }
        IconKind.CHEVRON_DOWN -> stroke(u, v, 0.2f, 0.36f, 0.5f, 0.66f) || stroke(u, v, 0.5f, 0.66f, 0.8f, 0.36f)
        IconKind.CHEVRON_RIGHT -> stroke(u, v, 0.36f, 0.2f, 0.66f, 0.5f) || stroke(u, v, 0.66f, 0.5f, 0.36f, 0.8f)
        IconKind.CHEVRON_LEFT -> stroke(u, v, 0.64f, 0.2f, 0.34f, 0.5f) || stroke(u, v, 0.34f, 0.5f, 0.64f, 0.8f)
        IconKind.RESET -> {
            val dx = u - 0.5f
            val dy = v - 0.5f
            val d = sqrt(dx * dx + dy * dy)
            // A ring with a gap at the top right, by the angle clockwise from the top...
            val angle = (Math.toDegrees(atan2(dx, -dy).toDouble()) + 360) % 360
            val ring = d in RING_INNER..RING_OUTER && angle !in 20.0..75.0
            // ...and an arrowhead at the gap's far end, pointing clockwise.
            val mid = (RING_INNER + RING_OUTER) / 2
            val ax = u - (0.5f + mid * HEAD_SIN)
            val ay = v - (0.5f - mid * HEAD_COS)
            val head = ax >= -HEAD * 0.1f && ax <= HEAD && abs(ay) <= HEAD * (1 - (ax + HEAD * 0.1f) / (HEAD * 1.1f))
            ring || head
        }
    }

    /** Whether a point is on the line from ([x1], [y1]) to ([x2], [y2]), drawn [STROKE] wide with round ends. */
    private fun stroke(u: Float, v: Float, x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        val dx = x2 - x1
        val dy = y2 - y1
        val t = (((u - x1) * dx + (v - y1) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
        val ex = u - (x1 + t * dx)
        val ey = v - (y1 + t * dy)
        return ex * ex + ey * ey <= (STROKE / 2) * (STROKE / 2)
    }

    /** A pause bar with rounded ends, from [left] across. */
    private fun bar(u: Float, v: Float, left: Float): Boolean {
        if (u < left || u > left + BAR || v < 0.1f || v > 0.9f) return false
        val r = BAR / 2
        val cy = v.coerceIn(0.1f + r, 0.9f - r)
        val dx = u - (left + r)
        val dy = v - cy
        return dx * dx + dy * dy <= r * r
    }

    private companion object {
        const val SAMPLES = 4
        const val BAR = 0.28f
        const val STROKE = 0.17f
        const val RING_OUTER = 0.44f
        const val RING_INNER = 0.28f
        const val HEAD = 0.26f
        val HEAD_SIN = sin(Math.toRadians(20.0)).toFloat()
        val HEAD_COS = cos(Math.toRadians(20.0)).toFloat()
    }
}

/**
 * Pixels to paint [UiShape]s into, covering [left]..[right] and [top]..[bottom] in the same pixels
 * as the shapes. Colors are ARGB, not premultiplied, as Minecraft's textures are.
 */
class UiRaster(val left: Int, val top: Int, val width: Int, val height: Int) {
    val right get() = left + width
    val bottom get() = top + height
    val pixels = IntArray(width * height)

    /** [color] laid over pixel [x], [y], [coverage] of the way (0 to 1). */
    fun blend(x: Int, y: Int, color: Int, coverage: Float) {
        val sourceAlpha = (color ushr 24) / 255f * coverage
        if (sourceAlpha <= 0f) return
        val index = (y - top) * width + (x - left)
        val under = pixels[index]
        val underAlpha = (under ushr 24) / 255f * (1 - sourceAlpha)
        val alpha = sourceAlpha + underAlpha
        fun channel(shift: Int) =
            ((((color shr shift) and 0xFF) * sourceAlpha + ((under shr shift) and 0xFF) * underAlpha) / alpha).roundToInt().coerceIn(0, 255)
        pixels[index] = ((alpha * 255).roundToInt().coerceIn(0, 255) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    fun pixel(x: Int, y: Int): Int = pixels[(y - top) * width + (x - left)]

    companion object {
        /** All of [shapes] painted, on pixels just big enough for them, or null if they cover nothing. */
        fun of(shapes: List<UiShape>): UiRaster? {
            if (shapes.isEmpty()) return null
            var minX = Int.MAX_VALUE
            var minY = Int.MAX_VALUE
            var maxX = Int.MIN_VALUE
            var maxY = Int.MIN_VALUE
            for (shape in shapes) {
                val (l, t, r, b) = shape.bounds().toList()
                minX = min(minX, l)
                minY = min(minY, t)
                maxX = max(maxX, r)
                maxY = max(maxY, b)
            }
            if (maxX <= minX || maxY <= minY) return null
            return UiRaster(minX, minY, maxX - minX, maxY - minY).also { raster -> shapes.forEach { it.paint(raster) } }
        }
    }
}
