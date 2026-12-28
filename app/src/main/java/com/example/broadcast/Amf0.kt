package com.example.broadcast

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets

/**
 * Minimal, spec-compliant AMF0 encoder/decoder for RTMP command and metadata payloads.
 */
object Amf0 {
    private const val TYPE_NUMBER = 0x00
    private const val TYPE_BOOLEAN = 0x01
    private const val TYPE_STRING = 0x02
    private const val TYPE_OBJECT = 0x03
    private const val TYPE_NULL = 0x05
    private const val TYPE_UNDEFINED = 0x06
    private const val TYPE_ECMA_ARRAY = 0x08
    private const val TYPE_OBJECT_END = 0x09
    private const val TYPE_STRICT_ARRAY = 0x0A
    private const val TYPE_DATE = 0x0B
    private const val TYPE_LONG_STRING = 0x0C

    fun writeString(out: ByteArrayOutputStream, value: String) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        out.write(TYPE_STRING)
        out.write((bytes.size shr 8) and 0xFF)
        out.write(bytes.size and 0xFF)
        out.write(bytes)
    }

    private fun writeRawKey(out: ByteArrayOutputStream, key: String) {
        val bytes = key.toByteArray(StandardCharsets.UTF_8)
        out.write((bytes.size shr 8) and 0xFF)
        out.write(bytes.size and 0xFF)
        out.write(bytes)
    }

    fun writeNumber(out: ByteArrayOutputStream, value: Double) {
        out.write(TYPE_NUMBER)
        val buf = ByteBuffer.allocate(8)
        buf.putDouble(value)
        out.write(buf.array())
    }

    fun writeBoolean(out: ByteArrayOutputStream, value: Boolean) {
        out.write(TYPE_BOOLEAN)
        out.write(if (value) 1 else 0)
    }

    fun writeNull(out: ByteArrayOutputStream) {
        out.write(TYPE_NULL)
    }

    fun writeObject(out: ByteArrayOutputStream, entries: Map<String, Any?>) {
        out.write(TYPE_OBJECT)
        for ((k, v) in entries) {
            writeRawKey(out, k)
            writeValue(out, v)
        }
        out.write(0x00)
        out.write(0x00)
        out.write(TYPE_OBJECT_END)
    }

    fun writeEcmaArray(out: ByteArrayOutputStream, entries: Map<String, Any?>) {
        out.write(TYPE_ECMA_ARRAY)
        val count = entries.size
        out.write((count shr 24) and 0xFF)
        out.write((count shr 16) and 0xFF)
        out.write((count shr 8) and 0xFF)
        out.write(count and 0xFF)
        for ((k, v) in entries) {
            writeRawKey(out, k)
            writeValue(out, v)
        }
        out.write(0x00)
        out.write(0x00)
        out.write(TYPE_OBJECT_END)
    }

    fun writeStrictArray(out: ByteArrayOutputStream, values: List<*>) {
        out.write(TYPE_STRICT_ARRAY)
        val count = values.size
        out.write((count shr 24) and 0xFF)
        out.write((count shr 16) and 0xFF)
        out.write((count shr 8) and 0xFF)
        out.write(count and 0xFF)
        for (item in values) {
            writeValue(out, item)
        }
    }

    private fun writeValue(out: ByteArrayOutputStream, value: Any?) {
        when (value) {
            null -> writeNull(out)
            is String -> writeString(out, value)
            is Boolean -> writeBoolean(out, value)
            is Number -> writeNumber(out, value.toDouble())
            is List<*> -> writeStrictArray(out, value)
            is Map<*, *> -> {
                @Suppress("UNCHECKED_CAST")
                writeObject(out, value as Map<String, Any?>)
            }
            else -> writeNull(out)
        }
    }

    fun decodeAll(data: ByteArray): List<Any?> {
        val result = mutableListOf<Any?>()
        val buf = ByteBuffer.wrap(data)
        while (buf.hasRemaining()) {
            val marker = buf.get().toInt() and 0xFF
            result += readByMarker(buf, marker)
        }
        return result
    }

    private fun readByMarker(buf: ByteBuffer, marker: Int): Any? = when (marker) {
        TYPE_NUMBER -> if (buf.remaining() >= 8) buf.double else null
        TYPE_BOOLEAN -> if (buf.hasRemaining()) buf.get().toInt() != 0 else null
        TYPE_STRING -> readShortString(buf)
        TYPE_OBJECT -> readObject(buf)
        TYPE_NULL, TYPE_UNDEFINED -> null
        TYPE_ECMA_ARRAY -> {
            if (buf.remaining() >= 4) buf.int // array length hint
            readObject(buf)
        }
        TYPE_STRICT_ARRAY -> {
            if (buf.remaining() < 4) return emptyList<Any?>()
            val count = buf.int.coerceAtLeast(0)
            buildList {
                repeat(count) {
                    if (!buf.hasRemaining()) return@repeat
                    val m = buf.get().toInt() and 0xFF
                    add(readByMarker(buf, m))
                }
            }
        }
        TYPE_DATE -> {
            val ms = if (buf.remaining() >= 8) buf.double else 0.0
            if (buf.remaining() >= 2) buf.short // timezone offset (reserved)
            ms
        }
        TYPE_LONG_STRING -> {
            if (buf.remaining() < 4) return ""
            val len = buf.int
            if (len <= 0 || buf.remaining() < len) return ""
            val bytes = ByteArray(len)
            buf.get(bytes)
            String(bytes, StandardCharsets.UTF_8)
        }
        TYPE_OBJECT_END -> null
        else -> {
            // Skip remaining bytes if an unsupported AMF0 marker appears
            buf.position(buf.limit())
            null
        }
    }

    private fun readShortString(buf: ByteBuffer): String {
        if (buf.remaining() < 2) return ""
        val len = ((buf.get().toInt() and 0xFF) shl 8) or (buf.get().toInt() and 0xFF)
        if (len <= 0 || buf.remaining() < len) return ""
        val bytes = ByteArray(len)
        buf.get(bytes)
        return String(bytes, StandardCharsets.UTF_8)
    }

    private fun readObject(buf: ByteBuffer): Map<String, Any?> {
        val map = LinkedHashMap<String, Any?>()
        while (buf.remaining() >= 3) {
            val keyLen = ((buf.get().toInt() and 0xFF) shl 8) or (buf.get().toInt() and 0xFF)
            if (keyLen == 0) {
                if (buf.hasRemaining() && (buf.get().toInt() and 0xFF) == TYPE_OBJECT_END) {
                    break
                }
                break
            }
            if (buf.remaining() < keyLen) break
            val keyBytes = ByteArray(keyLen)
            buf.get(keyBytes)
            val key = String(keyBytes, StandardCharsets.UTF_8)
            if (!buf.hasRemaining()) break
            val marker = buf.get().toInt() and 0xFF
            map[key] = readByMarker(buf, marker)
        }
        return map
    }
}
