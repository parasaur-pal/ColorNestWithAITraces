package com.example

import com.example.export.PsdWriter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.nio.charset.StandardCharsets

class PsdWriterTest {

    @Test
    fun writeLayeredPsd_conformsToPsdV1WithThreeLayersAndGlobalMaskZero() {
        val width = 4
        val height = 3
        // Mix of transparent pixels, opaque terracotta ink, and semi-transparent dark ink
        val pixels = IntArray(width * height) { idx ->
            when (idx % 3) {
                0 -> 0x00000000 // fully transparent paper
                1 -> 0xFFC45B44.toInt() // opaque terracotta line/art
                else -> 0x80000000.toInt() // 50% alpha black anti-aliased edge
            }
        }

        val out = ByteArrayOutputStream()
        PsdWriter.writeLayeredPsd(
            width = width,
            height = height,
            artworkArgbPixels = pixels,
            topLayerName = "Lines",
            outputStream = out
        )
        val bytes = out.toByteArray()
        val dis = DataInputStream(ByteArrayInputStream(bytes))

        // 1. File Header (26 bytes)
        val sig = ByteArray(4).also { dis.readFully(it) }
        assertEquals("8BPS", String(sig, StandardCharsets.US_ASCII))
        assertEquals(1, dis.readUnsignedShort()) // Version 1
        val reserved = ByteArray(6).also { dis.readFully(it) }
        assertArrayEquals(ByteArray(6), reserved)
        assertEquals(3, dis.readUnsignedShort()) // RGB composite channels
        assertEquals(height, dis.readInt())
        assertEquals(width, dis.readInt())
        assertEquals(8, dis.readUnsignedShort()) // 8-bit depth
        assertEquals(3, dis.readUnsignedShort()) // RGB color mode

        // 2. Color Mode Data = 0
        assertEquals(0, dis.readInt())

        // 3. Image Resources (32 bytes: 1024 active layer index + 1069 layer selection ID)
        val imageResourcesLen = dis.readInt()
        assertEquals(32, imageResourcesLen)
        val irSig1 = ByteArray(4).also { dis.readFully(it) }
        assertEquals("8BIM", String(irSig1, StandardCharsets.US_ASCII))
        assertEquals(1024, dis.readUnsignedShort())
        assertEquals(0, dis.readUnsignedShort()) // Empty Pascal name (2 bytes)
        assertEquals(2, dis.readInt())
        assertEquals(1, dis.readUnsignedShort()) // Index 1 = Blank Transparent

        val irSig2 = ByteArray(4).also { dis.readFully(it) }
        assertEquals("8BIM", String(irSig2, StandardCharsets.US_ASCII))
        assertEquals(1069, dis.readUnsignedShort())
        assertEquals(0, dis.readUnsignedShort()) // Empty Pascal name (2 bytes)
        assertEquals(6, dis.readInt())
        assertEquals(1, dis.readUnsignedShort()) // 1 selected layer
        assertEquals(2, dis.readInt()) // Layer ID 2 = Blank Transparent

        // 4. Layer and Mask Information Section
        val layerAndMaskLen = dis.readInt()
        val layerInfoStartOffset = bytes.size - dis.available()
        val layerInfoLen = dis.readInt()
        assertEquals(0, layerInfoLen % 2) // Must be even
        assertEquals(4 + layerInfoLen + 4, layerAndMaskLen)

        val layerInfoBytes = ByteArray(layerInfoLen).also { dis.readFully(it) }
        val layerDis = DataInputStream(ByteArrayInputStream(layerInfoBytes))
        val layerCount = layerDis.readShort().toInt()
        assertEquals(3, layerCount)

        val expectedNames = listOf("White Base", "Blank Transparent", "Lines")
        val expectedBlends = listOf("norm", "norm", "mul ")
        val expectedLayerIds = listOf(1, 2, 3)

        for (i in 0 until layerCount) {
            assertEquals(0, layerDis.readInt()) // top
            assertEquals(0, layerDis.readInt()) // left
            assertEquals(height, layerDis.readInt()) // bottom
            assertEquals(width, layerDis.readInt()) // right
            assertEquals(4, layerDis.readUnsignedShort()) // A, R, G, B
            val channelIds = mutableListOf<Int>()
            repeat(4) {
                channelIds.add(layerDis.readShort().toInt())
                val chLen = layerDis.readInt()
                assertTrue("Channel length must be > 2", chLen > 2)
            }
            assertEquals(listOf(-1, 0, 1, 2), channelIds)
            val bSig = ByteArray(4).also { layerDis.readFully(it) }
            assertEquals("8BIM", String(bSig, StandardCharsets.US_ASCII))
            val bKey = ByteArray(4).also { layerDis.readFully(it) }
            assertEquals(expectedBlends[i], String(bKey, StandardCharsets.US_ASCII))
            assertEquals(255, layerDis.readUnsignedByte()) // Opacity
            assertEquals(0, layerDis.readUnsignedByte()) // Clipping
            assertEquals(0, layerDis.readUnsignedByte()) // Flags
            assertEquals(0, layerDis.readUnsignedByte()) // Filler
            val extraLen = layerDis.readInt()
            assertEquals(0, layerDis.readInt()) // Mask data len
            assertEquals(0, layerDis.readInt()) // Blending ranges len
            val nameFieldLen = extraLen - 8 - 16
            val nameField = ByteArray(nameFieldLen).also { layerDis.readFully(it) }
            val pLen = nameField[0].toInt() and 0xFF
            val parsedName = String(nameField, 1, pLen, StandardCharsets.US_ASCII)
            assertEquals(expectedNames[i], parsedName)
            assertEquals(0, nameFieldLen % 4)
            val lyidSig = ByteArray(4).also { layerDis.readFully(it) }
            assertEquals("8BIM", String(lyidSig, StandardCharsets.US_ASCII))
            val lyidKey = ByteArray(4).also { layerDis.readFully(it) }
            assertEquals("lyid", String(lyidKey, StandardCharsets.US_ASCII))
            assertEquals(4, layerDis.readInt())
            assertEquals(expectedLayerIds[i], layerDis.readInt())
        }

        // Required 4-byte Global layer mask info length (0)
        val globalMaskInfoLen = dis.readInt()
        assertEquals(0, globalMaskInfoLen)
        val afterSectionOffset = bytes.size - dis.available()
        assertEquals(layerAndMaskLen, afterSectionOffset - layerInfoStartOffset)

        // 5. Image Data Section (PackBits RLE flattened RGB composite over white)
        val compression = dis.readUnsignedShort()
        assertEquals(1, compression)
        val rowCounts = IntArray(3 * height) { dis.readUnsignedShort() }
        val decodedPlanes = Array(3) { ByteArray(width * height) }
        for (plane in 0 until 3) {
            for (row in 0 until height) {
                val encoded = ByteArray(rowCounts[plane * height + row]).also { dis.readFully(it) }
                val decoded = decodePackBits(encoded, width)
                System.arraycopy(decoded, 0, decodedPlanes[plane], row * width, width)
            }
        }
        assertEquals(0, dis.available())

        // Pixel 0 (transparent) flattened over white must be #FFFFFF
        assertEquals(255, decodedPlanes[0][0].toInt() and 0xFF)
        assertEquals(255, decodedPlanes[1][0].toInt() and 0xFF)
        assertEquals(255, decodedPlanes[2][0].toInt() and 0xFF)

        // Pixel 1 (opaque terracotta #C45B44) stays #C45B44
        assertEquals(0xC4, decodedPlanes[0][1].toInt() and 0xFF)
        assertEquals(0x5B, decodedPlanes[1][1].toInt() and 0xFF)
        assertEquals(0x44, decodedPlanes[2][1].toInt() and 0xFF)
    }

    @Test
    fun packBits_roundTripsVariedScanline() {
        val row = byteArrayOf(
            0, 0, 0, 0, 0, 1, 2, 3, 4, 4, 5, 5, 5, 5, 7, 8, 9
        )
        val encoded = PsdWriter.encodePackBitsRow(row, 0, row.size)
        val decoded = decodePackBits(encoded, row.size)
        assertArrayEquals(row, decoded)
    }

    private fun decodePackBits(encoded: ByteArray, expectedLength: Int): ByteArray {
        val out = ByteArray(expectedLength)
        var inPos = 0
        var outPos = 0
        while (inPos < encoded.size && outPos < expectedLength) {
            val header = encoded[inPos++].toInt()
            when {
                header in 0..127 -> {
                    val count = header + 1
                    System.arraycopy(encoded, inPos, out, outPos, count)
                    inPos += count
                    outPos += count
                }
                header in -127..-1 -> {
                    val count = 1 - header
                    val value = encoded[inPos++]
                    repeat(count) { out[outPos++] = value }
                }
                else -> Unit // -128 is no-op
            }
        }
        assertEquals(expectedLength, outPos)
        return out
    }
}
