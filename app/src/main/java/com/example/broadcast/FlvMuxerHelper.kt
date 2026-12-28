package com.example.broadcast

import java.io.ByteArrayOutputStream

/**
 * Converts MediaCodec H.264 Annex-B outputs and AAC frames into FLV/RTMP tag payloads.
 */
object FlvMuxerHelper {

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

    fun buildAvcSequenceHeader(spsAnnexB: ByteArray, ppsAnnexB: ByteArray): ByteArray {
        val sps = splitAnnexBNalus(spsAnnexB).firstOrNull() ?: spsAnnexB
        val pps = splitAnnexBNalus(ppsAnnexB).firstOrNull() ?: ppsAnnexB

        val profile = if (sps.size > 1) sps[1].toInt() and 0xFF else 0x42
        val compat = if (sps.size > 2) sps[2].toInt() and 0xFF else 0xC0
        val level = if (sps.size > 3) sps[3].toInt() and 0xFF else 0x1F

        val out = ByteArrayOutputStream(20 + sps.size + pps.size)
        out.write(0x17) // Keyframe (1) + AVC (7)
        out.write(0x00) // AVC sequence header
        out.write(0x00); out.write(0x00); out.write(0x00) // CompositionTime = 0

        // AVCDecoderConfigurationRecord
        out.write(0x01) // configurationVersion
        out.write(profile)
        out.write(compat)
        out.write(level)
        out.write(0xFF) // lengthSizeMinusOne = 3 (4-byte NALU length)
        out.write(0xE1) // numOfSPS = 1
        out.write((sps.size shr 8) and 0xFF)
        out.write(sps.size and 0xFF)
        out.write(sps)
        out.write(0x01) // numOfPPS = 1
        out.write((pps.size shr 8) and 0xFF)
        out.write(pps.size and 0xFF)
        out.write(pps)
        return out.toByteArray()
    }

    fun buildAvcVideoTag(annexBData: ByteArray, isKeyframe: Boolean): ByteArray {
        val nalus = splitAnnexBNalus(annexBData)
        val out = ByteArrayOutputStream(annexBData.size + 32)
        out.write(if (isKeyframe) 0x17 else 0x27)
        out.write(0x01) // AVC NALU
        out.write(0x00); out.write(0x00); out.write(0x00) // CTS = 0
        for (nalu in nalus) {
            val type = nalu[0].toInt() and 0x1F
            // AUD/SPS/PPS handled in sequence header; skip AUD for cleaner ingest
            if (type == 9) continue
            val len = nalu.size
            out.write((len shr 24) and 0xFF)
            out.write((len shr 16) and 0xFF)
            out.write((len shr 8) and 0xFF)
            out.write(len and 0xFF)
            out.write(nalu)
        }
        return out.toByteArray()
    }

    fun buildAacSequenceHeader(audioSpecificConfig: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(2 + audioSpecificConfig.size)
        out.write(0xAF) // SoundFormat=AAC(10), 44kHz(3), 16-bit(1), Stereo(1)
        out.write(0x00) // AAC sequence header
        out.write(audioSpecificConfig)
        return out.toByteArray()
    }

    fun buildAacRawTag(aacData: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(2 + aacData.size)
        out.write(0xAF)
        out.write(0x01) // AAC raw
        out.write(aacData)
        return out.toByteArray()
    }
}
