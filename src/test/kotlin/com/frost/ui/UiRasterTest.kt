package com.frost.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UiRasterTest {
    private fun alpha(pixel: Int) = pixel ushr 24

    @Test
    fun `a rounded rectangle is solid inside and clear past its corners`() {
        val raster = UiRaster.of(listOf(RoundRect(0, 0, 40, 20, 8f, 0xFF102030.toInt())))!!
        assertEquals(40, raster.width)
        assertEquals(20, raster.height)
        assertEquals(0xFF102030.toInt(), raster.pixel(20, 10))
        assertEquals(0xFF102030.toInt(), raster.pixel(0, 10))
        assertEquals(0, alpha(raster.pixel(0, 0)))
        assertEquals(0, alpha(raster.pixel(39, 19)))
        // A pixel on the curve is partly covered.
        val edge = alpha(raster.pixel(2, 2))
        assertTrue(edge in 1..254, "edge alpha $edge")
    }

    @Test
    fun `an odd sized pill is painted once through its middle`() {
        // 11 tall: before, the corners both painted the middle row, so it came out darker.
        val raster = UiRaster.of(listOf(RoundRect(0, 0, 30, 11, 5.5f, 0x80FFFFFF.toInt())))!!
        assertEquals(0x80, alpha(raster.pixel(15, 5)))
        assertEquals(alpha(raster.pixel(15, 4)), alpha(raster.pixel(15, 5)))
    }

    @Test
    fun `colors lay over each other`() {
        val raster = UiRaster(0, 0, 1, 1)
        raster.blend(0, 0, 0xFF0000FF.toInt(), 1f)
        raster.blend(0, 0, 0x80FF0000.toInt(), 1f)
        val pixel = raster.pixel(0, 0)
        assertEquals(0xFF, alpha(pixel))
        assertTrue((pixel shr 16 and 0xFF) in 127..129)
        assertTrue((pixel and 0xFF) in 126..128)
    }

    @Test
    fun `a shadow fades out to nothing`() {
        val shadow = Shadow(10, 10, 30, 30, 4f, 8f, 0x66000000)
        val raster = UiRaster.of(listOf(shadow))!!
        assertEquals(2, raster.left)
        assertEquals(0x66, alpha(raster.pixel(20, 20)))
        assertEquals(0, alpha(raster.pixel(2, 20)))
        val near = alpha(raster.pixel(31, 20))
        val far = alpha(raster.pixel(35, 20))
        assertTrue(near > far, "near $near far $far")
    }

    @Test
    fun `the same shapes compare equal, so a picture is painted only once`() {
        val first = listOf(RoundRect(0, 0, 10, 10, 2f, -1), Icon(IconKind.PAUSE, 1f, 1f, 8f, -1))
        val second = listOf(RoundRect(0, 0, 10, 10, 2f, -1), Icon(IconKind.PAUSE, 1f, 1f, 8f, -1))
        assertEquals(first, second)
    }

    @Test
    fun `nothing to paint gives no picture`() {
        assertNull(UiRaster.of(emptyList()))
    }
}
