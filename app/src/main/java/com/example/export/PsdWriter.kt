package com.example.export

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets

/**
 * Pure Kotlin 8-bit RGB layered PSD v1 writer engineered for reliable Clip Studio Paint,
 * Photoshop, Procreate, and Krita compatibility.
 *
 * Layers (bottom -> top in PSD stacking order):
 * 1. White Base (normal, opaque white)
 * 2. Blank Transparent (normal, transparent — pre-selected)
 * 3. Lines / Colored Artwork (multiply, page artwork RGBA)
 *
 * Includes a flattened RGB composite preview over solid white and the required
 * 4-byte Global layer mask info length (0) at the end of the Layer and Mask Information section.
 */
object PsdWriter {

    private const val SIGNATURE = "8BPS"
    private const val VERSION_PSD = 1
    private const val DEPTH_8_BIT = 8
    private const val COLOR_MODE_RGB = 3
    private const val COMPRESSION_RLE = 1

    private const val BLEND_SIGNATURE = "8BIM"
    private const val BLEND_NORMAL = "norm"
    private const val BLEND_MULTIPLY = "mul "

    private const val CHANNEL_ALPHA = -1
    private const val CHANNEL_RED = 0
    private const val CHANNEL_GREEN = 1
    private const val CHANNEL_BLUE = 2

    private const val RESOURCE_LAYER_STATE_INFO = 1024
    private const val RESOURCE_LAYER_SELECTION_IDS = 1069
    private const val LAYER_ID_BLOCK_KEY = "lyid"
    private const val BLANK_COLORING_LAYER_INDEX = 1
    private const val BLANK_COLORING_LAYER_ID = 2

    data class LayerSpec(
        val layerId: Int,
        val name: String,
        val blendModeKey: String,
        val alpha: ByteArray,
        val red: ByteArray,
        val green: ByteArray,
        val blue: ByteArray
    )

    private class EncodedChannel(
        val channelId: Int,
        val bytes: ByteArray
    )

    fun writeLayeredPsd(
        width: Int,
        height: Int,
        artworkArgbPixels: IntArray,
        topLayerName: String = "Lines",
        outputStream: OutputStream
    ) {
        require(width > 0 && height > 0) { "PSD dimensions must be positive." }
        require(artworkArgbPixels.size == width * height) {
            "Expected ${width * height} pixels, got ${artworkArgbPixels.size}."
        }

        val pixelCount = width * height
        val whiteFull = ByteArray(pixelCount) { 0xFF.toByte() }
        val zeroFull = ByteArray(pixelCount)

        val artA = ByteArray(pixelCount)
        val artR = ByteArray(pixelCount)
        val artG = ByteArray(pixelCount)
        val artB = ByteArray(pixelCount)

        val compR = ByteArray(pixelCount)
        val compG = ByteArray(pixelCount)
        val compB = ByteArray(pixelCount)

        for (i in 0 until pixelCount) {
            val px = artworkArgbPixels[i]
            val a = (px ushr 24) and 0xFF
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF

            artA[i] = a.toByte()
            artR[i] = r.toByte()
            artG[i] = g.toByte()
            artB[i] = b.toByte()

            // Flatten artwork over opaque white for the merged RGB composite preview.
            val alphaF = a / 255f
            val invAlphaF = 1f - alphaF
            compR[i] = (r * alphaF + 255f * invAlphaF).toInt().coerceIn(0, 255).toByte()
            compG[i] = (g * alphaF + 255f * invAlphaF).toInt().coerceIn(0, 255).toByte()
            compB[i] = (b * alphaF + 255f * invAlphaF).toInt().coerceIn(0, 255).toByte()
        }

        val layers = listOf(
            LayerSpec(
                layerId = 1,
                name = "White Base",
                blendModeKey = BLEND_NORMAL,
                alpha = whiteFull,
                red = whiteFull,
                green = whiteFull,
                blue = whiteFull
            ),
            LayerSpec(
                layerId = BLANK_COLORING_LAYER_ID,
                name = "Blank Transparent",
                blendModeKey = BLEND_NORMAL,
                alpha = zeroFull,
                red = zeroFull,
                green = zeroFull,
                blue = zeroFull
            ),
            LayerSpec(
                layerId = 3,
                name = sanitizeLayerName(topLayerName),
                blendModeKey = BLEND_MULTIPLY,
                alpha = artA,
                red = artR,
                green = artG,
                blue = artB
            )
        )

        val encodedLayers: List<Pair<LayerSpec, List<EncodedChannel>>> = layers.map { layer ->
            val channels = listOf(
                EncodedChannel(CHANNEL_ALPHA, encodeChannelRle(layer.alpha, width, height)),
                EncodedChannel(CHANNEL_RED, encodeChannelRle(layer.red, width, height)),
                EncodedChannel(CHANNEL_GREEN, encodeChannelRle(layer.green, width, height)),
                EncodedChannel(CHANNEL_BLUE, encodeChannelRle(layer.blue, width, height))
            )
            layer to channels
        }

        val imageResourcesBytes = buildImageResourcesBytes(
            activeLayerIndex = BLANK_COLORING_LAYER_INDEX,
            selectedLayerId = BLANK_COLORING_LAYER_ID
        )
        val layerInfoBody = buildLayerInfoBytes(width, height, encodedLayers)
        val out = DataOutputStream(outputStream)

        // 1. File Header Section (26 bytes)
        out.write(SIGNATURE.toByteArray(StandardCharsets.US_ASCII))
        out.writeShort(VERSION_PSD)
        out.write(ByteArray(6)) // Reserved
        out.writeShort(3) // 3 RGB channels for merged composite
        out.writeInt(height)
        out.writeInt(width)
        out.writeShort(DEPTH_8_BIT)
        out.writeShort(COLOR_MODE_RGB)

        // 2. Color Mode Data Section (4 bytes)
        out.writeInt(0)

        // 3. Image Resources Section (active/selected coloring layer metadata)
        out.writeInt(imageResourcesBytes.size)
        out.write(imageResourcesBytes)

        // 4. Layer and Mask Information Section
        // Total length = Layer Info length prefix (4) + Layer Info body (even-aligned) + Global layer mask info length (4)
        val globalLayerMaskInfoLength = 0
        val layerAndMaskSectionLength = 4 + layerInfoBody.size + 4
        out.writeInt(layerAndMaskSectionLength)
        out.writeInt(layerInfoBody.size)
        out.write(layerInfoBody)
        // Required 4-byte Global layer mask info length (0)
        out.writeInt(globalLayerMaskInfoLength)

        // 5. Image Data Section (flattened RGB composite over white, PackBits RLE)
        writeCompositeImageDataRle(out, width, height, compR, compG, compB)
        out.flush()
    }

    private fun buildImageResourcesBytes(
        activeLayerIndex: Int,
        selectedLayerId: Int
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        val dos = DataOutputStream(baos)

        // Resource 1024: Layer state information (2-byte 0-based active layer index)
        dos.write(BLEND_SIGNATURE.toByteArray(StandardCharsets.US_ASCII))
        dos.writeShort(RESOURCE_LAYER_STATE_INFO)
        dos.writeShort(0) // Empty Pascal name (length 0 + 1 pad byte = 2 bytes)
        dos.writeInt(2)
        dos.writeShort(activeLayerIndex)

        // Resource 1069: Layer selection ID(s) (2-byte count + 4-byte layer IDs)
        dos.write(BLEND_SIGNATURE.toByteArray(StandardCharsets.US_ASCII))
        dos.writeShort(RESOURCE_LAYER_SELECTION_IDS)
        dos.writeShort(0) // Empty Pascal name (length 0 + 1 pad byte = 2 bytes)
        dos.writeInt(6)
        dos.writeShort(1) // 1 selected layer
        dos.writeInt(selectedLayerId)

        dos.flush()
        return baos.toByteArray()
    }

    private fun buildLayerInfoBytes(
        width: Int,
        height: Int,
        encodedLayers: List<Pair<LayerSpec, List<EncodedChannel>>>
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        val dos = DataOutputStream(baos)

        // Positive layer count (bottom-to-top)
        dos.writeShort(encodedLayers.size)

        // Layer Records
        for ((layer, channels) in encodedLayers) {
            // Bounds: top, left, bottom, right
            dos.writeInt(0)
            dos.writeInt(0)
            dos.writeInt(height)
            dos.writeInt(width)

            // Number of channels (A, R, G, B)
            dos.writeShort(channels.size)
            for (ch in channels) {
                dos.writeShort(ch.channelId)
                dos.writeInt(ch.bytes.size)
            }

            // Blend mode signature & key
            dos.write(BLEND_SIGNATURE.toByteArray(StandardCharsets.US_ASCII))
            dos.write(layer.blendModeKey.toByteArray(StandardCharsets.US_ASCII))

            dos.writeByte(255) // Opacity
            dos.writeByte(0)   // Clipping (base)
            dos.writeByte(0)   // Flags (visible)
            dos.writeByte(0)   // Filler

            // Extra data field: layer mask data (4) + blending ranges (4) + padded Pascal name + lyid block (16)
            val pascalName = buildPaddedPascalName(layer.name)
            val extraLen = 4 + 4 + pascalName.size + 16
            dos.writeInt(extraLen)
            dos.writeInt(0) // Layer mask data length
            dos.writeInt(0) // Layer blending ranges length
            dos.write(pascalName)
            dos.write(BLEND_SIGNATURE.toByteArray(StandardCharsets.US_ASCII))
            dos.write(LAYER_ID_BLOCK_KEY.toByteArray(StandardCharsets.US_ASCII))
            dos.writeInt(4)
            dos.writeInt(layer.layerId)
        }

        // Channel Image Data
        for ((_, channels) in encodedLayers) {
            for (ch in channels) {
                dos.write(ch.bytes)
            }
        }

        // Layer info length must be even
        if (baos.size() % 2 != 0) {
            dos.writeByte(0)
        }
        dos.flush()
        return baos.toByteArray()
    }

    private fun buildPaddedPascalName(rawName: String): ByteArray {
        val clean = sanitizeLayerName(rawName)
        val ascii = clean.toByteArray(StandardCharsets.US_ASCII)
        val len = ascii.size.coerceAtMost(255)
        val unpadded = 1 + len
        val padding = (4 - (unpadded % 4)) % 4
        val result = ByteArray(unpadded + padding)
        result[0] = len.toByte()
        System.arraycopy(ascii, 0, result, 1, len)
        return result
    }

    private fun encodeChannelRle(plane: ByteArray, width: Int, height: Int): ByteArray {
        val encodedRows = Array(height) { row ->
            encodePackBitsRow(plane, row * width, width)
        }
        val totalRowBytes = encodedRows.sumOf { it.size }
        val baos = ByteArrayOutputStream(2 + height * 2 + totalRowBytes)
        val dos = DataOutputStream(baos)

        dos.writeShort(COMPRESSION_RLE)
        for (rowBytes in encodedRows) {
            dos.writeShort(rowBytes.size)
        }
        for (rowBytes in encodedRows) {
            dos.write(rowBytes)
        }
        dos.flush()
        return baos.toByteArray()
    }

    private fun writeCompositeImageDataRle(
        out: DataOutputStream,
        width: Int,
        height: Int,
        rPlane: ByteArray,
        gPlane: ByteArray,
        bPlane: ByteArray
    ) {
        val planes = arrayOf(rPlane, gPlane, bPlane)
        val allRows = ArrayList<ByteArray>(3 * height)
        for (plane in planes) {
            for (row in 0 until height) {
                allRows.add(encodePackBitsRow(plane, row * width, width))
            }
        }
        out.writeShort(COMPRESSION_RLE)
        for (rowBytes in allRows) {
            out.writeShort(rowBytes.size)
        }
        for (rowBytes in allRows) {
            out.write(rowBytes)
        }
    }

    /**
     * Standard TIFF/PSD PackBits RLE encoder for a single scanline.
     */
    internal fun encodePackBitsRow(src: ByteArray, offset: Int, length: Int): ByteArray {
        val out = ByteArrayOutputStream(length + (length / 128) + 2)
        var i = 0
        while (i < length) {
            val current = src[offset + i]
            var runLen = 1
            while (i + runLen < length && runLen < 128 && src[offset + i + runLen] == current) {
                runLen++
            }
            if (runLen >= 3) {
                out.write(257 - runLen) // signed -(runLen - 1)
                out.write(current.toInt() and 0xFF)
                i += runLen
            } else {
                val litStart = i
                var litLen = 0
                while (i < length && litLen < 128) {
                    // Look ahead for a worthwhile repeat run of >= 3 identical bytes
                    if (i + 2 < length &&
                        src[offset + i] == src[offset + i + 1] &&
                        src[offset + i] == src[offset + i + 2]
                    ) {
                        break
                    }
                    i++
                    litLen++
                }
                if (litLen == 0) {
                    // Safety fallback when 2-byte repeat sits at boundary
                    litLen = 1
                    i++
                }
                out.write(litLen - 1)
                out.write(src, offset + litStart, litLen)
            }
        }
        return out.toByteArray()
    }

    fun sanitizeLayerName(name: String): String {
        val ascii = name.replace(Regex("[^\\x20-\\x7E]"), "").trim()
        return ascii.take(64).ifBlank { "Lines" }
    }
}
