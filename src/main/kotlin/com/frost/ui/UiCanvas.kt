package com.frost.ui

import com.frost.Frost
import com.mojang.blaze3d.platform.NativeImage
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.FontDescription
import net.minecraft.resources.Identifier
import kotlin.math.roundToInt

/**
 * Frost's own GUI drawing: smooth rounded shapes, soft shadows, icons and Inter text, in the screen's
 * real pixels rather than Minecraft's blocky GUI pixels.
 *
 * Things are laid out in design units - one unit is one GUI pixel at a scale of 1 - from an origin
 * given in GUI pixels, and [scale] makes the whole thing bigger or smaller.
 *
 * Shapes aren't drawn as they're asked for: they're collected, painted into a picture a pixel at a
 * time (see [UiRaster]), and the picture is drawn in one go. It's painted again only when the shapes
 * change - otherwise last frame's is drawn as it was - so a card costs about as much as one image.
 * Shapes go in layers, each its own picture, so something that changes often (a button lighting up)
 * doesn't repaint the rest; [layer] starts the next. Text is drawn over all of it at the end.
 *
 * [key] names the drawing, so its pictures are kept between frames: give each thing drawn its own.
 * Use it between [begin] and [end].
 */
class UiCanvas(
    val context: GuiGraphicsExtractor,
    originX: Float,
    originY: Float,
    val scale: Float = 1f,
    private val key: String,
    // For a drawing with no background: grey text is white instead, and all of it has a shadow, so it
    // reads over the world behind it.
    private val plainText: Boolean = false,
) {
    private val client = Minecraft.getInstance()
    private val guiScale = client.window.guiScale.toFloat()

    /** Real pixels per design unit. */
    val pixelsPerUnit = guiScale * scale

    // The origin in real pixels, on a whole pixel: shapes are kept relative to it, so moving the
    // drawing doesn't mean painting it again.
    private val baseX = (originX * guiScale).roundToInt()
    private val baseY = (originY * guiScale).roundToInt()

    private val layers = mutableListOf(mutableListOf<UiShape>())
    private var current = 0
    private val texts = mutableListOf<PlacedText>()

    private class PlacedText(val component: Component, val x: Int, val y: Int, val color: Int)

    fun begin() {}

    /** Draws the shapes, a picture per layer, then the text over them. */
    fun end() {
        val pose = context.pose()
        pose.pushMatrix()
        pose.scale(1f / guiScale, 1f / guiScale)
        pose.translate(baseX.toFloat(), baseY.toFloat())
        layers.forEachIndexed { index, shapes ->
            val picture = Pictures.of("${key}_$index", shapes) ?: return@forEachIndexed
            context.blit(RenderPipelines.GUI_TEXTURED, picture.id, picture.left, picture.top, 0f, 0f, picture.width, picture.height, picture.width, picture.height)
        }
        for (text in texts) {
            pose.pushMatrix()
            pose.translate(text.x.toFloat(), text.y.toFloat())
            context.text(client.font, text.component, 0, 0, text.color, plainText)
            pose.popMatrix()
        }
        pose.popMatrix()
    }

    /** Starts the next layer of shapes, drawn over the last as its own picture. */
    fun layer() {
        if (layers[current].isNotEmpty()) useLayer(layers.size)
    }

    /**
     * Puts the shapes that follow on layer [index], counting from 0 at the bottom: for a drawing that
     * goes back and forth, keeping what changes often (highlights under the mouse) on a layer of its
     * own wherever in the drawing it comes.
     */
    fun useLayer(index: Int) {
        while (layers.size <= index) layers += mutableListOf<UiShape>()
        current = index
    }

    private fun add(shape: UiShape) {
        layers[current] += shape
    }

    // Design units to real pixels from the origin.
    private fun px(x: Float) = x * pixelsPerUnit
    private fun py(y: Float) = y * pixelsPerUnit

    // ---- Shapes ----

    /** A rectangle with corners rounded to [radius], all in design units. */
    fun roundedRect(x: Float, y: Float, w: Float, h: Float, radius: Float, color: Int) {
        if (w <= 0 || h <= 0 || alpha(color) == 0) return
        add(RoundRect(px(x).roundToInt(), py(y).roundToInt(), px(x + w).roundToInt(), py(y + h).roundToInt(), radius * pixelsPerUnit, color))
    }

    /** A soft shadow under a rounded rectangle, a little below it, fading out over [spread] units. */
    fun shadow(x: Float, y: Float, w: Float, h: Float, radius: Float, spread: Float, color: Int = SHADOW) {
        val drop = spread / 3
        add(
            Shadow(
                px(x).roundToInt(), py(y + drop).roundToInt(), px(x + w).roundToInt(), py(y + h + drop).roundToInt(),
                radius * pixelsPerUnit, spread * pixelsPerUnit, color,
            ),
        )
    }

    /** A rounded rectangle with a border one real pixel wide around it. */
    fun panel(x: Float, y: Float, w: Float, h: Float, radius: Float, fill: Int, border: Int) {
        val left = px(x).roundToInt()
        val top = py(y).roundToInt()
        val right = px(x + w).roundToInt()
        val bottom = py(y + h).roundToInt()
        val r = radius * pixelsPerUnit
        add(RoundRect(left, top, right, bottom, r, border))
        add(RoundRect(left + 1, top + 1, right - 1, bottom - 1, (r - 1).coerceAtLeast(0f), fill))
    }

    /** A line one real pixel tall, however big the scale. */
    fun hairline(x: Float, y: Float, w: Float, color: Int) {
        val top = py(y).roundToInt()
        add(RoundRect(px(x).roundToInt(), top, px(x + w).roundToInt(), top + 1, 0f, color))
    }

    fun circle(centerX: Float, centerY: Float, radius: Float, color: Int) =
        roundedRect(centerX - radius, centerY - radius, radius * 2, radius * 2, radius, color)

    // ---- Icons, each in a [size] square ----

    fun pauseIcon(x: Float, y: Float, size: Float, color: Int) = icon(IconKind.PAUSE, x, y, size, color)

    fun playIcon(x: Float, y: Float, size: Float, color: Int) = icon(IconKind.PLAY, x, y, size, color)

    /** A circular arrow, for resetting. */
    fun resetIcon(x: Float, y: Float, size: Float, color: Int) = icon(IconKind.RESET, x, y, size, color)

    fun icon(kind: IconKind, x: Float, y: Float, size: Float, color: Int) = add(Icon(kind, px(x), py(y), size * pixelsPerUnit, color))

    // ---- Text ----

    enum class Weight(val font: String) { REGULAR("regular"), BOLD("bold") }

    /**
     * [text] in the copy of Inter drawn at the whole pixel size closest to what [size] asks for. It's
     * always drawn at exactly that size, never stretched: Minecraft samples its font texture without
     * smoothing, so text stretched even a little gets uneven strokes and stray pixels from the letters
     * next to it in the texture.
     */
    private class Sized(val component: Component, val drawnPx: Int)

    private fun sized(text: String, weight: Weight, size: Float): Sized {
        val drawn = fontSize(EM * size * pixelsPerUnit)
        return Sized(styled(text, weight, drawn), drawn)
    }

    /** How wide [text] is in design units, at [size] times the usual size. */
    fun textWidth(text: String, weight: Weight = Weight.REGULAR, size: Float = 1f): Float =
        client.font.width(sized(text, weight, size).component) / pixelsPerUnit

    /**
     * [text] starting at [x], with the top of its capitals at [y] and its baseline [TEXT_HEIGHT] times
     * [size] below, on whole pixels. Minecraft puts a font's baseline 7 of its own units down whatever
     * its size, so the text is moved to put it where it should be. Drawn at [end], over the shapes.
     */
    fun text(text: String, x: Float, y: Float, color: Int, weight: Weight = Weight.REGULAR, size: Float = 1f) {
        val sized = sized(text, weight, size)
        val baseline = py(y) + CAP_HEIGHT * sized.drawnPx
        val shown = if (plainText && (color == UiTheme.MUTED || color == UiTheme.DIM)) UiTheme.TEXT else color
        texts += PlacedText(sized.component, px(x).roundToInt(), (baseline - MC_BASELINE).roundToInt(), shown)
    }

    /** [text] ending at [right]. */
    fun textRight(text: String, right: Float, y: Float, color: Int, weight: Weight = Weight.REGULAR, size: Float = 1f) =
        text(text, right - textWidth(text, weight, size), y, color, weight, size)

    /**
     * The pictures painted from each drawing's layers, kept as textures between frames and painted
     * again only when that layer's shapes change. One the same size as before is painted over in
     * place; otherwise the old texture is let go and a new one made.
     */
    private object Pictures {
        class Picture(val id: Identifier, val texture: DynamicTexture, val shapes: List<UiShape>, val left: Int, val top: Int, val width: Int, val height: Int)

        private val pictures = HashMap<String, Picture>()

        fun of(name: String, shapes: List<UiShape>): Picture? {
            val kept = pictures[name]
            if (kept != null && kept.shapes == shapes) return kept
            val raster = UiRaster.of(shapes)
            if (raster == null || raster.width > MAX_PICTURE || raster.height > MAX_PICTURE) return null
            val textures = Minecraft.getInstance().textureManager
            val texture = if (kept != null && kept.width == raster.width && kept.height == raster.height) {
                kept.texture
            } else {
                kept?.let { textures.release(it.id) }
                DynamicTexture({ "Frost UI $name" }, NativeImage(raster.width, raster.height, false)).also {
                    textures.register(Identifier.fromNamespaceAndPath(Frost.MOD_ID, "ui/$name"), it)
                }
            }
            val image = texture.pixels ?: return null
            for (y in 0 until raster.height) for (x in 0 until raster.width) image.setPixel(x, y, raster.pixels[y * raster.width + x])
            texture.upload()
            return Picture(Identifier.fromNamespaceAndPath(Frost.MOD_ID, "ui/$name"), texture, shapes.toList(), raster.left, raster.top, raster.width, raster.height)
                .also { pictures[name] = it }
        }
    }

    companion object {
        const val SHADOW = 0x66000000

        /** The biggest picture painted, across or down, in pixels. */
        private const val MAX_PICTURE = 4096

        /** Design units to the em at size 1. */
        private const val EM = 9f

        /**
         * How tall capitals are, in design units at size 1: Inter's capitals are 0.727 of the em.
         * Text is placed and centered by its capitals.
         */
        const val TEXT_HEIGHT = 6.5f

        /** Inter's capitals, as a share of the em. */
        private const val CAP_HEIGHT = 0.727f

        /** Where Minecraft puts a font's baseline, in the font's own units from the top. */
        private const val MC_BASELINE = 7f

        /** The sizes, in pixels to the em, Frost's copies of Inter are drawn at (assets/frost/font). */
        private val FONT_SIZES = (6..64).toList() + (72..128 step 8)

        /** The drawn size closest to [emPx], looked up by whole pixel. */
        private val closestSize = IntArray(FONT_SIZES.last() + 1) { px -> FONT_SIZES.minBy { kotlin.math.abs(it - px) } }

        private fun fontSize(emPx: Float): Int = closestSize[emPx.roundToInt().coerceIn(0, closestSize.lastIndex)]

        private val fontIds = HashMap<Int, Identifier>()

        private fun fontId(weight: Weight, px: Int): Identifier =
            fontIds.getOrPut(px * 2 + weight.ordinal) { Identifier.fromNamespaceAndPath(Frost.MOD_ID, "inter_${weight.font}_$px") }

        private fun styled(text: String, weight: Weight, px: Int): Component =
            Component.literal(text).withStyle { it.withFont(FontDescription.Resource(fontId(weight, px))) }

        /** How wide [text] is in design units at [size], for something drawn at [scale] - for sizing before drawing. */
        fun measure(text: String, weight: Weight = Weight.REGULAR, size: Float = 1f, scale: Float = 1f): Float {
            val client = Minecraft.getInstance()
            val pixelsPerUnit = client.window.guiScale * scale
            val drawn = fontSize(EM * size * pixelsPerUnit)
            return client.font.width(styled(text, weight, drawn)) / pixelsPerUnit
        }

        fun alpha(color: Int) = color ushr 24

        /** [color] with its see-through-ness multiplied by [factor]. */
        fun withAlpha(color: Int, factor: Float): Int = ((alpha(color) * factor).roundToInt().coerceIn(0, 255) shl 24) or (color and 0xFFFFFF)

        /** Between [from] and [to] by [t], 0 to 1, every channel. */
        fun mix(from: Int, to: Int, t: Float): Int {
            fun channel(shift: Int) = (((from ushr shift) and 0xFF) + (((to ushr shift) and 0xFF) - ((from ushr shift) and 0xFF)) * t).roundToInt() and 0xFF
            return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
        }
    }
}
