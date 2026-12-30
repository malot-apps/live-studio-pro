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

        // Trust actual H.264 IDR NAL unit (type 5) — never falsely tag a non-IDR slice as FLV keyframe 0x17
        // even if a hardware encoder sets BUFFER_FLAG_KEY_FRAME erroneously.
        val isKeyframe = detectedIdr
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

    private fun buildAacHeaderByte(sampleRate: Int, channels: Int): Int {
        // SoundFormat=AAC(10) << 4 | SoundRate | SoundSize=16-bit(1) << 1 | SoundType (0=mono, 1=stereo)
        val rateBits = when {
            sampleRate >= 44100 -> 3 // FLV max represents 44kHz (exact rate carried in AudioSpecificConfig)
            sampleRate >= 22050 -> 2
            sampleRate >= 11025 -> 1
            else -> 0
        }
        val stereoBit = if (channels >= 2) 1 else 0
        return (10 shl 4) or (rateBits shl 2) or (1 shl 1) or stereoBit
    }

    fun buildAacSequenceHeader(
        audioSpecificConfig: ByteArray,
        sampleRate: Int = 44100,
        channels: Int = 2,
    ): ByteArray {
        val out = ByteArrayOutputStream(2 + audioSpecificConfig.size)
        out.write(buildAacHeaderByte(sampleRate, channels))
        out.write(0x00) // AAC sequence header
        out.write(audioSpecificConfig)
        return out.toByteArray()
    }

    fun buildAacRawTag(
        aacData: ByteArray,
        sampleRate: Int = 44100,
        channels: Int = 2,
    ): ByteArray {
        val raw = stripAdtsIfPresent(aacData)
        val out = ByteArrayOutputStream(2 + raw.size)
        out.write(buildAacHeaderByte(sampleRate, channels))
        out.write(0x01) // AAC raw
        out.write(raw)
        return out.toByteArray()
    }

    /**
     * Returns human-readable H.264 profile/level string from an SPS NAL unit (e.g., "0x42 / L3.1").
     */
    fun describeSpsProfileLevel(sps: ByteArray): String {
        if (sps.size < 4) return "invalid"
        val profile = sps[1].toInt() and 0xFF
        val level = sps[3].toInt() and 0xFF
        val levelStr = "${level / 10}.${level % 10}"
        return "0x${profile.toString(16).uppercase().padStart(2, '0')} / L$levelStr"
    }

    /**
     * Extracts all H.264 NAL unit types present in an Annex-B buffer.
     */
    fun extractNalTypes(annexBData: ByteArray): List<Int> =
        splitAnnexBNalus(annexBData).mapNotNull { nalu ->
            if (nalu.isEmpty()) null else nalu[0].toInt() and 0x1F
        }

    /**
     * Validates an FLV AVC Sequence Header packet against ISO/IEC 14496-15.
     * Returns null when valid, or a descriptive error reason when malformed.
     */
    fun validateAvcSequenceHeader(tag: ByteArray): String? {
        if (tag.size < 16) return "AVC sequence header too short (${tag.size} bytes)"
        if ((tag[0].toInt() and 0xFF) != 0x17) return "Expected frame/codec byte 0x17, got 0x${(tag[0].toInt() and 0xFF).toString(16)}"
        if ((tag[1].toInt() and 0xFF) != 0x00) return "Expected AVCPacketType 0x00 (sequence header), got 0x${(tag[1].toInt() and 0xFF).toString(16)}"
        if ((tag[5].toInt() and 0xFF) != 0x01) return "Expected configurationVersion=1"
        if ((tag[9].toInt() and 0xFF) != 0xFF) return "Expected lengthSizeMinusOne byte 0xFF (4-byte AVCC lengths)"
        val numSps = tag[10].toInt() and 0x1F
        if (numSps < 1) return "Missing SPS count in AVCDecoderConfigurationRecord"
        val spsLen = ((tag[11].toInt() and 0xFF) shl 8) or (tag[12].toInt() and 0xFF)
        if (spsLen < 4 || 13 + spsLen + 3 > tag.size) return "Invalid SPS length ($spsLen) in AVC sequence header"
        val spsType = tag[13].toInt() and 0x1F
        if (spsType != NALU_SPS) return "SPS payload does not start with NAL type 7 (got $spsType)"
        val ppsCountOff = 13 + spsLen
        val numPps = tag[ppsCountOff].toInt() and 0xFF
        if (numPps < 1 || ppsCountOff + 3 > tag.size) return "Missing PPS count in AVCDecoderConfigurationRecord"
        val ppsLen = ((tag[ppsCountOff + 1].toInt() and 0xFF) shl 8) or (tag[ppsCountOff + 2].toInt() and 0xFF)
        if (ppsLen < 1 || ppsCountOff + 3 + ppsLen > tag.size) return "Invalid PPS length ($ppsLen) in AVC sequence header"
        val ppsType = tag[ppsCountOff + 3].toInt() and 0x1F
        if (ppsType != NALU_PPS) return "PPS payload does not start with NAL type 8 (got $ppsType)"
        return null
    }

    /**
     * Validates an FLV AVC NALU video tag: verifies 5-byte header, packet type 0x01,
     * and that every 4-byte length-prefixed AVCC NALU sums exactly to the packet boundary.
     * Returns null when valid, or an error description when malformed.
     */
    fun validateAvcVideoTag(tag: ByteArray, requireKeyframe: Boolean = false): String? {
        if (tag.size <= 9) return "AVC video tag too short (${tag.size} bytes)"
        val frameCodec = tag[0].toInt() and 0xFF
        if (frameCodec != 0x17 && frameCodec != 0x27) {
            return "Invalid FLV video frame/codec byte 0x${frameCodec.toString(16)}"
        }
        if (requireKeyframe && frameCodec != 0x17) {
            return "Expected keyframe byte 0x17, got 0x${frameCodec.toString(16)}"
        }
        if ((tag[1].toInt() and 0xFF) != 0x01) {
            return "Expected AVCPacketType 0x01 (NALU), got 0x${(tag[1].toInt() and 0xFF).toString(16)}"
        }
        var offset = 5
        var naluCount = 0
        var sawIdr = false
        while (offset < tag.size) {
            if (offset + 4 > tag.size) return "Truncated AVCC 4-byte NALU length at offset $offset"
            val len = ((tag[offset].toInt() and 0xFF) shl 24) or
                ((tag[offset + 1].toInt() and 0xFF) shl 16) or
                ((tag[offset + 2].toInt() and 0xFF) shl 8) or
                (tag[offset + 3].toInt() and 0xFF)
            offset += 4
            if (len <= 0 || offset + len > tag.size) {
                return "Invalid AVCC NALU length ($len) at offset ${offset - 4} (tag size=${tag.size})"
            }
            val naluType = tag[offset].toInt() and 0x1F
            if (naluType == NALU_IDR) sawIdr = true
            offset += len
            naluCount++
        }
        if (naluCount == 0) return "AVC video tag contains 0 NALUs"
        if (requireKeyframe && !sawIdr) return "Keyframe tag is missing an IDR slice (NAL type 5)"
        return null
    }

    // ---------------------------------------------------------------------------------------------
    // Enhanced-RTMP H.265 / HEVC ('hvc1') packetization & validation
    // ---------------------------------------------------------------------------------------------

    const val HEVC_NALU_VPS = 32
    const val HEVC_NALU_SPS = 33
    const val HEVC_NALU_PPS = 34
    const val HEVC_NALU_AUD = 35
    const val HEVC_NALU_IDR_W_RADL = 19
    const val HEVC_NALU_IDR_N_LP = 20
    const val HEVC_NALU_CRA = 21

    data class HevcParameterSets(
        val vps: ByteArray?,
        val sps: ByteArray?,
        val pps: ByteArray?,
    )

    fun extractHevcParameterSets(vararg buffers: ByteArray?): HevcParameterSets {
        var vps: ByteArray? = null
        var sps: ByteArray? = null
        var pps: ByteArray? = null
        for (buf in buffers) {
            if (buf == null || buf.isEmpty()) continue
            val nalus = splitAnnexBNalus(buf)
            for (nalu in nalus) {
                val type = (nalu[0].toInt() shr 1) and 0x3F
                when (type) {
                    HEVC_NALU_VPS -> if (vps == null) vps = nalu
                    HEVC_NALU_SPS -> if (sps == null) sps = nalu
                    HEVC_NALU_PPS -> if (pps == null) pps = nalu
                }
            }
        }
        return HevcParameterSets(vps, sps, pps)
    }

    fun isHevcKeyframeNalu(nalu: ByteArray): Boolean {
        if (nalu.isEmpty()) return false
        val type = (nalu[0].toInt() shr 1) and 0x3F
        return type in 16..21 // BLA / IDR / CRA IRAP pictures
    }

    /**
     * Strips H.264/HEVC emulation prevention bytes (0x00 0x00 0x03 -> 0x00 0x00) to obtain raw RBSP.
     */
    private fun unescapeRbsp(nalu: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(nalu.size)
        var zeros = 0
        for (b in nalu) {
            val v = b.toInt() and 0xFF
            if (zeros >= 2 && v == 0x03) {
                zeros = 0
                continue
            }
            out.write(v)
            zeros = if (v == 0) zeros + 1 else 0
        }
        return out.toByteArray()
    }

    /**
     * Builds an Enhanced-RTMP VideoPacket sequence start tag carrying ISO/IEC 14496-15
     * HEVCDecoderConfigurationRecord with FourCC 'hvc1'. Parses real profile/tier/level
     * from the HEVC SPS RBSP when available, falling back to Main/Level 5.1 defaults only
     * for truncated/minimal parameter sets.
     */
    fun buildHevcSequenceHeader(vps: ByteArray, sps: ByteArray, pps: ByteArray): ByteArray {
        require(vps.isNotEmpty() && sps.size >= 4 && pps.isNotEmpty()) {
            "Valid HEVC VPS, SPS, and PPS NALUs are required"
        }
        val rbsp = unescapeRbsp(sps)
        // After 2-byte NAL header + 1 byte (vps_id/max_sub_layers/nesting), profile_tier_level() starts at offset 3 (12 bytes total)
        val hasPtl = rbsp.size >= 15
        val profileSpaceTierIdc = if (hasPtl) rbsp[3].toInt() and 0xFF else 0x01
        val compatFlags = if (hasPtl) rbsp.copyOfRange(4, 8) else byteArrayOf(0x60, 0x00, 0x00, 0x00)
        val constraintFlags = if (hasPtl) rbsp.copyOfRange(8, 14) else byteArrayOf(0x90.toByte(), 0x00, 0x00, 0x00, 0x00, 0x00)
        val levelIdc = if (hasPtl) rbsp[14].toInt() and 0xFF else 0x99

        val out = ByteArrayOutputStream(64 + vps.size + sps.size + pps.size)
        // IsExHeader=1 (0x80) | FrameType=1 Keyframe (0x10) | PacketType=0 SequenceStart (0x00)
        out.write(0x90)
        // FourCC 'hvc1'
        out.write('h'.code); out.write('v'.code); out.write('c'.code); out.write('1'.code)

        // Compliant HEVCDecoderConfigurationRecord (23-byte header + 3 arrays)
        out.write(0x01) // configurationVersion
        out.write(profileSpaceTierIdc)
        out.write(compatFlags)
        out.write(constraintFlags)
        out.write(levelIdc)
        out.write(0xF0); out.write(0x00) // min_spatial_segmentation_idc
        out.write(0xFC) // parallelismType
        out.write(0xFD) // chromaFormat = 4:2:0
        out.write(0xF8) // bitDepthLumaMinus8
        out.write(0xF8) // bitDepthChromaMinus8
        out.write(0x00); out.write(0x00) // avgFrameRate
        out.write(0x0F) // constantFrameRate=0, numTemporalLayers=1, temporalIdNested=1, lengthSizeMinusOne=3 (4 bytes)
        out.write(0x03) // numOfArrays (VPS, SPS, PPS)

        writeHevcArray(out, HEVC_NALU_VPS, vps)
        writeHevcArray(out, HEVC_NALU_SPS, sps)
        writeHevcArray(out, HEVC_NALU_PPS, pps)
        return out.toByteArray()
    }

    private fun writeHevcArray(out: ByteArrayOutputStream, naluType: Int, nalu: ByteArray) {
        out.write(0x80 or (naluType and 0x3F)) // array_completeness=1
        out.write(0x00); out.write(0x01) // numNalus = 1
        out.write((nalu.size shr 8) and 0xFF)
        out.write(nalu.size and 0xFF)
        out.write(nalu)
    }

    /**
     * Converts an HEVC Annex-B frame into an Enhanced-RTMP 'hvc1' CodedFramesX video tag.
     */
    fun buildHevcVideoTag(annexBData: ByteArray, hintKeyframe: Boolean): Pair<ByteArray, Boolean>? {
        val nalus = splitAnnexBNalus(annexBData)
        val filtered = ArrayList<ByteArray>(nalus.size)
        var detectedIrap = false
        for (nalu in nalus) {
            if (nalu.isEmpty()) continue
            val type = (nalu[0].toInt() shr 1) and 0x3F
            when (type) {
                HEVC_NALU_AUD, HEVC_NALU_VPS, HEVC_NALU_SPS, HEVC_NALU_PPS -> continue
                else -> {
                    if (isHevcKeyframeNalu(nalu)) detectedIrap = true
                    filtered += nalu
                }
            }
        }
        if (filtered.isEmpty()) return null
        // Trust actual HEVC IRAP (BLA/IDR/CRA) NAL units — never falsely tag non-IRAP frames as keyframes.
        val isKeyframe = detectedIrap
        val out = ByteArrayOutputStream(annexBData.size + 32)
        // IsExHeader=1 | FrameType (1=key, 2=inter) | PacketType=3 (CodedFramesX, zero CTS)
        out.write(if (isKeyframe) 0x93 else 0xA3)
        out.write('h'.code); out.write('v'.code); out.write('c'.code); out.write('1'.code)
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

    fun validateHevcSequenceHeader(tag: ByteArray): String? {
        if (tag.size < 30) return "HEVC sequence header too short (${tag.size} bytes)"
        if ((tag[0].toInt() and 0xFF) != 0x90) return "Expected Enhanced-RTMP keyframe SequenceStart byte 0x90"
        val fourCc = String(tag, 1, 4, Charsets.US_ASCII)
        if (fourCc != "hvc1") return "Expected FourCC 'hvc1', got '$fourCc'"
        if ((tag[5].toInt() and 0xFF) != 0x01) return "Expected HEVCDecoderConfigurationRecord version 1"
        if ((tag[27].toInt() and 0xFF) < 3) return "Expected at least 3 parameter arrays (VPS/SPS/PPS)"
        return null
    }

    fun validateHevcVideoTag(tag: ByteArray, requireKeyframe: Boolean = false): String? {
        if (tag.size <= 9) return "HEVC video tag too short (${tag.size} bytes)"
        val b0 = tag[0].toInt() and 0xFF
        if (b0 != 0x93 && b0 != 0xA3) return "Invalid Enhanced-RTMP HEVC CodedFramesX byte 0x${b0.toString(16)}"
        if (requireKeyframe && b0 != 0x93) return "Expected HEVC keyframe byte 0x93"
        val fourCc = String(tag, 1, 4, Charsets.US_ASCII)
        if (fourCc != "hvc1") return "Expected FourCC 'hvc1', got '$fourCc'"
        var offset = 5
        var sawIrap = false
        while (offset < tag.size) {
            if (offset + 4 > tag.size) return "Truncated HEVC NALU length at offset $offset"
            val len = ((tag[offset].toInt() and 0xFF) shl 24) or
                ((tag[offset + 1].toInt() and 0xFF) shl 16) or
                ((tag[offset + 2].toInt() and 0xFF) shl 8) or
                (tag[offset + 3].toInt() and 0xFF)
            offset += 4
            if (len <= 0 || offset + len > tag.size) return "Invalid HEVC NALU length ($len)"
            if (isHevcKeyframeNalu(tag.copyOfRange(offset, offset + 1))) sawIrap = true
            offset += len
        }
        if (requireKeyframe && !sawIrap) return "HEVC keyframe tag is missing an IRAP/IDR slice"
        return null
    }
}
