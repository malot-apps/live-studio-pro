package com.example.broadcast

import java.io.ByteArrayOutputStream

data class SpsPpsPair(
    val sps: ByteArray?,
    val pps: ByteArray?,
)

/**
 * Spec-compliant H.264 (Annex-B -> AVCC) and AAC -> FLV/RTMP tag packetizer.
 * Handles combined csd-0 buffers, codec-config output buffers, IDR auto-detection,
 * and ADTS header stripping for broad Android hardware encoder compatibility.
 */
object FlvMuxerHelper {

    const val NALU_NON_IDR = 1
    const val NALU_IDR = 5
    const val NALU_SEI = 6
    const val NALU_SPS = 7
    const val NALU_PPS = 8
    const val NALU_AUD = 9
    const val NALU_FILLER = 12

    fun splitAnnexBNalus(data: ByteArray): List<ByteArray> {
        val nalus = mutableListOf<ByteArray>()
        var i = 0
        var naluStart = -1

        while (i < data.size) {
            val scLen = startCodeLength(data, i)
            if (scLen > 0) {
                if (naluStart >= 0 && i > naluStart) {
                    nalus += data.copyOfRange(naluStart, i)
                }
                i += scLen
                naluStart = i
            } else {
                i++
            }
        }
        if (naluStart >= 0 && naluStart < data.size) {
            nalus += data.copyOfRange(naluStart, data.size)
        }
        if (nalus.isEmpty() && data.isNotEmpty()) {
            nalus += data
        }
        return nalus.filter { it.isNotEmpty() }
    }

    private fun hasAnnexBStartCode(data: ByteArray): Boolean {
        for (i in 0 until data.size - 2) {
            if (startCodeLength(data, i) > 0) return true
        }
        return false
    }

    private fun startCodeLength(data: ByteArray, index: Int): Int {
        if (index + 3 < data.size &&
            data[index] == 0.toByte() &&
            data[index + 1] == 0.toByte() &&
            data[index + 2] == 0.toByte() &&
            data[index + 3] == 1.toByte()
        ) return 4
        if (index + 2 < data.size &&
            data[index] == 0.toByte() &&
            data[index + 1] == 0.toByte() &&
            data[index + 2] == 1.toByte()
        ) return 3
        return 0
    }

    /**
     * Extracts SPS (NAL type 7) and PPS (NAL type 8) from any combination of:
     * - Separate csd-0 (SPS) and csd-1 (PPS)
     * - Combined Annex-B csd-0 containing both SPS and PPS
     * - BUFFER_FLAG_CODEC_CONFIG output packet
     */
    fun extractSpsPps(vararg buffers: ByteArray?): SpsPpsPair {
        var foundSps: ByteArray? = null
        var foundPps: ByteArray? = null
        for (buf in buffers) {
            if (buf == null || buf.isEmpty()) continue
            val nalus = splitAnnexBNalus(buf)
            for (nalu in nalus) {
                val type = nalu[0].toInt() and 0x1F
                when (type) {
                    NALU_SPS -> if (foundSps == null && nalu.size >= 4) foundSps = nalu
                    NALU_PPS -> if (foundPps == null && nalu.isNotEmpty()) foundPps = nalu
                }
            }
        }
        return SpsPpsPair(foundSps, foundPps)
    }

    fun containsIdr(data: ByteArray): Boolean {
        val nalus = if (hasAnnexBStartCode(data)) splitAnnexBNalus(data) else listOf(data)
        return nalus.any { (it[0].toInt() and 0x1F) == NALU_IDR }
    }

    fun buildAvcSequenceHeader(spsInput: ByteArray, ppsInput: ByteArray): ByteArray {
        val pair = extractSpsPps(spsInput, ppsInput)
        val sps = pair.sps ?: splitAnnexBNalus(spsInput).firstOrNull()
            ?: throw IllegalArgumentException("Missing valid H.264 SPS NAL unit")
        val pps = pair.pps ?: splitAnnexBNalus(ppsInput).firstOrNull()
            ?: throw IllegalArgumentException("Missing valid H.264 PPS NAL unit")
        require(sps.size >= 4) { "H.264 SPS too short (${sps.size} bytes)" }
        require(pps.isNotEmpty()) { "H.264 PPS is empty" }

        val profile = sps[1].toInt() and 0xFF
        val compat = sps[2].toInt() and 0xFF
        val level = sps[3].toInt() and 0xFF

        val out = ByteArrayOutputStream(20 + sps.size + pps.size)
        out.write(0x17) // FrameType=1 (Keyframe), CodecID=7 (AVC)
        out.write(0x00) // AVCPacketType=0 (AVC sequence header)
        out.write(0x00); out.write(0x00); out.write(0x00) // CompositionTime = 0

        // ISO/IEC 14496-15 AVCDecoderConfigurationRecord
        out.write(0x01) // configurationVersion
        out.write(profile)
        out.write(compat)
        out.write(level)
        out.write(0xFF) // 6 reserved bits (1) + lengthSizeMinusOne = 3 (4-byte NALU lengths)
        out.write(0xE1) // 3 reserved bits (1) + numOfSequenceParameterSets = 1
        out.write((sps.size shr 8) and 0xFF)
        out.write(sps.size and 0xFF)
        out.write(sps)
        out.write(0x01) // numOfPictureParameterSets = 1
        out.write((pps.size shr 8) and 0xFF)
        out.write(pps.size and 0xFF)
        out.write(pps)
        return out.toByteArray()
    }

    /**
     * Converts an H.264 encoded video frame (Annex-B) into an FLV AVCC video tag.
     * Returns null if no video slice NALUs remain after stripping AUD/SPS/PPS/filler.
     */
    fun buildAvcVideoTag(annexBData: ByteArray, hintKeyframe: Boolean): Pair<ByteArray, Boolean>? {
        val nalus = splitAnnexBNalus(annexBData)
        val filtered = ArrayList<ByteArray>(nalus.size)
        var detectedIdr = false

        for (nalu in nalus) {
            if (nalu.isEmpty()) continue
            val type = nalu[0].toInt() and 0x1F
            when (type) {
                NALU_AUD, NALU_SPS, NALU_PPS, NALU_FILLER -> continue
                NALU_IDR -> {
                    detectedIdr = true
                    filtered += nalu
                }
                else -> filtered += nalu
            }
        }
        if (filtered.isEmpty()) return null

        val isKeyframe = hintKeyframe || detectedIdr
        val out = ByteArrayOutputStream(annexBData.size + 32)
        out.write(if (isKeyframe) 0x17 else 0x27)
        out.write(0x01) // AVCPacketType=1 (AVC NALU)
        out.write(0x00); out.write(0x00); out.write(0x00) // CTS = 0 (no B-frames)

        for (nalu in filtered) {
            val len = nalu.size
            out.write((len shr 24) and 0xFF)
            out.write((len shr 16) and 0xFF)
            out.write((len shr 8) and 0xFF)
            out.write(len and 0xFF)
            out.write(nalu)
        }
        return out.toByteArray() to isKeyframe
    }

    /**
     * Builds fallback ISO/IEC 14496-3 AudioSpecificConfig for AAC-LC.
     * Default 44100 Hz stereo -> [0x12, 0x10].
     */
    fun buildDefaultAacLcConfig(sampleRate: Int = 44100, channels: Int = 2): ByteArray {
        val freqIndex = when (sampleRate) {
            96000 -> 0
            88200 -> 1
            64000 -> 2
            48000 -> 3
            44100 -> 4
            32000 -> 5
            24000 -> 6
            22050 -> 7
            16000 -> 8
            12000 -> 9
            11025 -> 10
            8000 -> 11
            else -> 4
        }
        val audioObjectType = 2 // AAC-LC
        val b0 = ((audioObjectType shl 3) or (freqIndex shr 1)) and 0xFF
        val b1 = (((freqIndex and 0x01) shl 7) or ((channels and 0x0F) shl 3)) and 0xFF
        return byteArrayOf(b0.toByte(), b1.toByte())
    }

    fun stripAdtsIfPresent(aacData: ByteArray): ByteArray {
        if (aacData.size >= 7 &&
            (aacData[0].toInt() and 0xFF) == 0xFF &&
            (aacData[1].toInt() and 0xF0) == 0xF0
        ) {
            val protectionAbsent = aacData[1].toInt() and 0x01
            val headerLen = if (protectionAbsent == 1) 7 else 9
            if (aacData.size > headerLen) {
                return aacData.copyOfRange(headerLen, aacData.size)
            }
        }
        return aacData
    }

    fun buildAacSequenceHeader(audioSpecificConfig: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(2 + audioSpecificConfig.size)
        out.write(0xAF) // SoundFormat=AAC(10), 44kHz(3), 16-bit(1), Stereo(1)
        out.write(0x00) // AAC sequence header
        out.write(audioSpecificConfig)
        return out.toByteArray()
    }

    fun buildAacRawTag(aacData: ByteArray): ByteArray {
        val raw = stripAdtsIfPresent(aacData)
        val out = ByteArrayOutputStream(2 + raw.size)
        out.write(0xAF)
        out.write(0x01) // AAC raw
        out.write(raw)
        return out.toByteArray()
    }
}
