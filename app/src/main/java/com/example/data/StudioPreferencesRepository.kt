package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.LayerType
import com.example.model.OutputFormat
import com.example.model.RtmpSettings
import com.example.model.StudioLayer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.studioDataStore by preferencesDataStore(name = "live_studio_prefs")

data class PersistedStudioConfig(
    val rtmpSettings: RtmpSettings,
    val outputFormat: OutputFormat,
    val facebookInput: String,
    val layers: List<StudioLayer>,
)

class StudioPreferencesRepository(private val context: Context) {

    private object Keys {
        val RTMP_URL = stringPreferencesKey("rtmp_server_url")
        val STREAM_KEY_ENC = stringPreferencesKey("rtmp_stream_key_enc")
        val LEGACY_STREAM_KEY = stringPreferencesKey("rtmp_stream_key")
        val VIDEO_BITRATE = intPreferencesKey("video_bitrate_kbps")
        val FPS = intPreferencesKey("fps")
        val AUDIO_BITRATE = intPreferencesKey("audio_bitrate_kbps")
        val AUDIO_ENABLED = booleanPreferencesKey("audio_enabled")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val OUTPUT_FORMAT = stringPreferencesKey("output_format")
        val FACEBOOK_INPUT = stringPreferencesKey("facebook_input")
        val LAYERS_JSON = stringPreferencesKey("layers_json")
    }

    val configFlow: Flow<PersistedStudioConfig> = context.studioDataStore.data.map { prefs ->
        val encrypted = prefs[Keys.STREAM_KEY_ENC].orEmpty()
        val decryptedKey = if (encrypted.isNotEmpty()) {
            SecureKeyStore.decrypt(encrypted)
        } else {
            prefs[Keys.LEGACY_STREAM_KEY].orEmpty()
        }
        val rtmp = RtmpSettings(
            serverUrl = prefs[Keys.RTMP_URL] ?: RtmpSettings.DEFAULT_FACEBOOK_RTMP_URL,
            streamKey = decryptedKey,
            videoBitrateKbps = prefs[Keys.VIDEO_BITRATE] ?: 2500,
            fps = prefs[Keys.FPS] ?: 30,
            audioBitrateKbps = prefs[Keys.AUDIO_BITRATE] ?: 128,
            audioEnabled = prefs[Keys.AUDIO_ENABLED] ?: true,
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
        )
        val format = OutputFormat.fromId(prefs[Keys.OUTPUT_FORMAT])
        val fbInput = prefs[Keys.FACEBOOK_INPUT].orEmpty()
        val layersJson = prefs[Keys.LAYERS_JSON]
        val layers = if (layersJson.isNullOrBlank()) {
            defaultLayers()
        } else {
            decodeLayers(layersJson)
        }
        PersistedStudioConfig(
            rtmpSettings = rtmp,
            outputFormat = format,
            facebookInput = fbInput,
            layers = layers,
        )
    }

    suspend fun saveRtmpSettings(settings: RtmpSettings) {
        val encryptedKey = if (settings.streamKey.isNotEmpty()) {
            SecureKeyStore.encrypt(settings.streamKey)
        } else {
            ""
        }
        context.studioDataStore.edit { prefs ->
            prefs[Keys.RTMP_URL] = settings.serverUrl
            prefs[Keys.STREAM_KEY_ENC] = encryptedKey
            prefs.remove(Keys.LEGACY_STREAM_KEY)
            prefs[Keys.VIDEO_BITRATE] = settings.videoBitrateKbps
            prefs[Keys.FPS] = settings.fps
            prefs[Keys.AUDIO_BITRATE] = settings.audioBitrateKbps
            prefs[Keys.AUDIO_ENABLED] = settings.audioEnabled
            prefs[Keys.AUTO_RECONNECT] = settings.autoReconnect
        }
    }

    suspend fun saveOutputFormat(format: OutputFormat) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.OUTPUT_FORMAT] = format.id
        }
    }

    suspend fun saveFacebookInput(input: String) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.FACEBOOK_INPUT] = input
        }
    }

    suspend fun saveLayers(layers: List<StudioLayer>) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.LAYERS_JSON] = encodeLayers(layers)
        }
    }

    private fun encodeLayers(layers: List<StudioLayer>): String {
        val array = JSONArray()
        for (layer in layers) {
            array.put(
                JSONObject().apply {
                    put("id", layer.id)
                    put("name", layer.name)
                    put("type", layer.type.id)
                    put("visible", layer.visible)
                    put("locked", layer.locked)
                    put("text", layer.text)
                    put("subtitle", layer.subtitle)
                    put("textColorArgb", layer.textColorArgb)
                    put("bgColorArgb", layer.bgColorArgb)
                    put("accentColorArgb", layer.accentColorArgb)
                    put("showBackground", layer.showBackground)
                    put("fontSizeSp", layer.fontSizeSp.toDouble())
                    put("opacity", layer.opacity.toDouble())
                    if (layer.imageUriString != null) put("imageUriString", layer.imageUriString)
                    put("offsetX", layer.offsetX.toDouble())
                    put("offsetY", layer.offsetY.toDouble())
                    put("scale", layer.scale.toDouble())
                    put("rotationDeg", layer.rotationDeg.toDouble())
                    put("cropLeft", layer.cropLeft.toDouble())
                    put("cropTop", layer.cropTop.toDouble())
                    put("cropRight", layer.cropRight.toDouble())
                    put("cropBottom", layer.cropBottom.toDouble())
                },
            )
        }
        return array.toString()
    }

    private fun decodeLayers(json: String): List<StudioLayer> = runCatching {
        val array = JSONArray(json)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                add(
                    StudioLayer(
                        id = obj.optString("id"),
                        name = obj.optString("name", "Layer ${i + 1}"),
                        type = LayerType.fromId(obj.optString("type")),
                        visible = obj.optBoolean("visible", true),
                        locked = obj.optBoolean("locked", false),
                        text = obj.optString("text"),
                        subtitle = obj.optString("subtitle"),
                        textColorArgb = obj.optLong("textColorArgb", 0xFFFFFFFFL),
                        bgColorArgb = obj.optLong("bgColorArgb", 0xCC0A0D12L),
                        accentColorArgb = obj.optLong("accentColorArgb", 0xFF00D4FFL),
                        showBackground = obj.optBoolean("showBackground", true),
                        fontSizeSp = obj.optDouble("fontSizeSp", 20.0).toFloat(),
                        opacity = obj.optDouble("opacity", 1.0).toFloat(),
                        imageUriString = obj.optString("imageUriString").takeIf { it.isNotBlank() },
                        offsetX = obj.optDouble("offsetX", 0.0).toFloat(),
                        offsetY = obj.optDouble("offsetY", 0.0).toFloat(),
                        scale = obj.optDouble("scale", 1.0).toFloat(),
                        rotationDeg = obj.optDouble("rotationDeg", 0.0).toFloat(),
                        cropLeft = obj.optDouble("cropLeft", 0.0).toFloat(),
                        cropTop = obj.optDouble("cropTop", 0.0).toFloat(),
                        cropRight = obj.optDouble("cropRight", 0.0).toFloat(),
                        cropBottom = obj.optDouble("cropBottom", 0.0).toFloat(),
                    ),
                )
            }
        }
    }.getOrDefault(defaultLayers())

    companion object {
        fun defaultLayers(): List<StudioLayer> = listOf(
            StudioLayer(
                id = "default_watermark",
                name = "Brand Watermark",
                type = LayerType.WATERMARK,
                text = "LIVE STUDIO PRO",
                fontSizeSp = 12f,
                opacity = 0.72f,
                bgColorArgb = 0x990A0D12L,
                textColorArgb = 0xFFF0F4F8L,
                offsetX = 0.30f,
                offsetY = -0.36f,
                scale = 0.9f,
            ),
            StudioLayer(
                id = "default_lower_third",
                name = "Lower Third",
                type = LayerType.LOWER_THIRD,
                visible = false,
                text = "Live Broadcast",
                subtitle = "Streaming directly from Android",
                fontSizeSp = 16f,
                bgColorArgb = 0xD90A0D12L,
                accentColorArgb = 0xFF00D4FFL,
                offsetX = -0.14f,
                offsetY = 0.30f,
                scale = 1f,
            ),
        )
    }
}
