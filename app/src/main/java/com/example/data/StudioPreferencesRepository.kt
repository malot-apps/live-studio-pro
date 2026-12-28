package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppThemeMode
import com.example.model.AudioMixSettings
import com.example.model.EncoderBitrateMode
import com.example.model.ExperienceMode
import com.example.model.LayerAnimation
import com.example.model.LayerType
import com.example.model.OutputFormat
import com.example.model.OutputResolution
import com.example.model.PipLayout
import com.example.model.PlaybackEndMode
import com.example.model.PlaylistVideoItem
import com.example.model.RtmpSettings
import com.example.model.SourceTransform
import com.example.model.StreamSessionRecord
import com.example.model.StudioLayer
import com.example.model.StudioScene
import com.example.model.VideoCodec
import com.example.model.VideoSourceType
import com.example.model.WorkspaceDensity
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
    val hlsUrl: String = "",
    val playbackEndMode: PlaybackEndMode = PlaybackEndMode.STOP_AT_END,
    val playlist: List<PlaylistVideoItem> = emptyList(),
    val scenes: List<StudioScene> = emptyList(),
    val activeSceneId: String = "",
    val audioMix: AudioMixSettings = AudioMixSettings(),
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val experienceMode: ExperienceMode = ExperienceMode.BEGINNER,
    val workspaceDensity: WorkspaceDensity = WorkspaceDensity.BALANCED,
    val showTooltips: Boolean = true,
    val guidedSetupCompleted: Boolean = false,
    val sessionHistory: List<StreamSessionRecord> = emptyList(),
)

class StudioPreferencesRepository(private val context: Context) {

    private object Keys {
        val RTMP_URL = stringPreferencesKey("rtmp_server_url")
        val STREAM_KEY_ENC = stringPreferencesKey("rtmp_stream_key_enc")
        val LEGACY_STREAM_KEY = stringPreferencesKey("rtmp_stream_key")
        val VIDEO_BITRATE = intPreferencesKey("video_bitrate_kbps")
        val FPS = intPreferencesKey("fps")
        val AUDIO_BITRATE = intPreferencesKey("audio_bitrate_kbps")
        val KEYFRAME_INTERVAL = intPreferencesKey("keyframe_interval_sec")
        val AUDIO_ENABLED = booleanPreferencesKey("audio_enabled")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val OUTPUT_FORMAT = stringPreferencesKey("output_format")
        val FACEBOOK_INPUT = stringPreferencesKey("facebook_input")
        val LAYERS_JSON = stringPreferencesKey("layers_json")
        val HLS_URL = stringPreferencesKey("hls_url")
        val PLAYBACK_END_MODE = stringPreferencesKey("playback_end_mode")
        val PLAYLIST_JSON = stringPreferencesKey("playlist_json")
        val SCENES_JSON = stringPreferencesKey("scenes_json")
        val ACTIVE_SCENE_ID = stringPreferencesKey("active_scene_id")
        val AUDIO_MIX_JSON = stringPreferencesKey("audio_mix_json")
        val OUTPUT_RESOLUTION = stringPreferencesKey("output_resolution")
        val VIDEO_CODEC = stringPreferencesKey("video_codec")
        val BITRATE_MODE = stringPreferencesKey("bitrate_mode")
        val PREFER_HW_ENCODER = booleanPreferencesKey("prefer_hw_encoder")
        val ABR_ENABLED = booleanPreferencesKey("abr_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val EXPERIENCE_MODE = stringPreferencesKey("experience_mode")
        val WORKSPACE_DENSITY = stringPreferencesKey("workspace_density")
        val SHOW_TOOLTIPS = booleanPreferencesKey("show_tooltips")
        val GUIDED_SETUP_DONE = booleanPreferencesKey("guided_setup_done")
        val SESSION_HISTORY_JSON = stringPreferencesKey("session_history_json")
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
            keyframeIntervalSec = (prefs[Keys.KEYFRAME_INTERVAL] ?: 2).coerceIn(1, 4),
            audioEnabled = prefs[Keys.AUDIO_ENABLED] ?: true,
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            outputResolution = OutputResolution.fromId(prefs[Keys.OUTPUT_RESOLUTION]),
            videoCodec = VideoCodec.fromId(prefs[Keys.VIDEO_CODEC]),
            bitrateMode = EncoderBitrateMode.fromId(prefs[Keys.BITRATE_MODE]),
            preferHardwareEncoder = prefs[Keys.PREFER_HW_ENCODER] ?: true,
            adaptiveBitrateEnabled = prefs[Keys.ABR_ENABLED] ?: true,
        )
        val format = OutputFormat.fromId(prefs[Keys.OUTPUT_FORMAT])
        val fbInput = prefs[Keys.FACEBOOK_INPUT].orEmpty()
        val layersJson = prefs[Keys.LAYERS_JSON]
        val layers = if (layersJson.isNullOrBlank()) {
            defaultLayers()
        } else {
            decodeLayers(layersJson)
        }
        val hlsUrl = prefs[Keys.HLS_URL].orEmpty()
        val endMode = PlaybackEndMode.fromId(prefs[Keys.PLAYBACK_END_MODE])
        val playlistJson = prefs[Keys.PLAYLIST_JSON]
        val playlist = if (playlistJson.isNullOrBlank()) emptyList() else decodePlaylist(playlistJson)
        val scenesJson = prefs[Keys.SCENES_JSON]
        val scenes = if (scenesJson.isNullOrBlank()) defaultScenes(layers) else decodeScenes(scenesJson, layers)
        val activeSceneId = prefs[Keys.ACTIVE_SCENE_ID]?.takeIf { id -> scenes.any { it.id == id } }
            ?: scenes.firstOrNull()?.id.orEmpty()
        val audioMix = prefs[Keys.AUDIO_MIX_JSON]?.let { decodeAudioMix(it) } ?: AudioMixSettings()
        val themeMode = AppThemeMode.fromId(prefs[Keys.THEME_MODE])
        val experienceMode = ExperienceMode.fromId(prefs[Keys.EXPERIENCE_MODE])
        val workspaceDensity = WorkspaceDensity.fromId(prefs[Keys.WORKSPACE_DENSITY])
        val showTooltips = prefs[Keys.SHOW_TOOLTIPS] ?: true
        val guidedSetupDone = prefs[Keys.GUIDED_SETUP_DONE] ?: false
        val sessionHistory = prefs[Keys.SESSION_HISTORY_JSON]?.let { decodeSessionHistory(it) } ?: emptyList()
        PersistedStudioConfig(
            rtmpSettings = rtmp,
            outputFormat = format,
            facebookInput = fbInput,
            layers = layers,
            hlsUrl = hlsUrl,
            playbackEndMode = endMode,
            playlist = playlist,
            scenes = scenes,
            activeSceneId = activeSceneId,
            audioMix = audioMix,
            themeMode = themeMode,
            experienceMode = experienceMode,
            workspaceDensity = workspaceDensity,
            showTooltips = showTooltips,
            guidedSetupCompleted = guidedSetupDone,
            sessionHistory = sessionHistory,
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
            prefs[Keys.KEYFRAME_INTERVAL] = settings.safeKeyframeIntervalSec()
            prefs[Keys.AUDIO_ENABLED] = settings.audioEnabled
            prefs[Keys.AUTO_RECONNECT] = settings.autoReconnect
            prefs[Keys.OUTPUT_RESOLUTION] = settings.outputResolution.id
            prefs[Keys.VIDEO_CODEC] = settings.videoCodec.id
            prefs[Keys.BITRATE_MODE] = settings.bitrateMode.id
            prefs[Keys.PREFER_HW_ENCODER] = settings.preferHardwareEncoder
            prefs[Keys.ABR_ENABLED] = settings.adaptiveBitrateEnabled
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

    suspend fun saveHlsUrl(url: String) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.HLS_URL] = url
        }
    }

    suspend fun savePlaybackEndMode(mode: PlaybackEndMode) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.PLAYBACK_END_MODE] = mode.id
        }
    }

    suspend fun savePlaylist(items: List<PlaylistVideoItem>) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.PLAYLIST_JSON] = encodePlaylist(items)
        }
    }

    suspend fun saveScenes(scenes: List<StudioScene>, activeSceneId: String) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.SCENES_JSON] = encodeScenes(scenes)
            prefs[Keys.ACTIVE_SCENE_ID] = activeSceneId
        }
    }

    suspend fun saveAudioMix(mix: AudioMixSettings) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.AUDIO_MIX_JSON] = encodeAudioMix(mix)
        }
    }

    suspend fun saveThemeMode(mode: AppThemeMode) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.id
        }
    }

    suspend fun saveExperienceMode(mode: ExperienceMode) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.EXPERIENCE_MODE] = mode.id
        }
    }

    suspend fun saveWorkspaceDensity(density: WorkspaceDensity) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.WORKSPACE_DENSITY] = density.id
        }
    }

    suspend fun saveShowTooltips(show: Boolean) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.SHOW_TOOLTIPS] = show
        }
    }

    suspend fun saveGuidedSetupCompleted(completed: Boolean) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.GUIDED_SETUP_DONE] = completed
        }
    }

    suspend fun saveSessionHistory(sessions: List<StreamSessionRecord>) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.SESSION_HISTORY_JSON] = encodeSessionHistory(sessions.take(50))
        }
    }

    internal fun encodeSessionHistory(sessions: List<StreamSessionRecord>): String {
        val arr = JSONArray()
        for (s in sessions) {
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("startedAtMs", s.startedAtMs)
                    put("durationSec", s.durationSec)
                    put("endpointHost", s.endpointHost)
                    put("resolutionLabel", s.resolutionLabel)
                    put("fps", s.fps)
                    put("codecLabel", s.codecLabel)
                    put("avgBitrateKbps", s.avgBitrateKbps)
                    put("totalBytesSent", s.totalBytesSent)
                    put("droppedFrames", s.droppedFrames)
                    put("status", s.status)
                    put("errorSummary", s.errorSummary)
                },
            )
        }
        return arr.toString()
    }

    internal fun decodeSessionHistory(json: String): List<StreamSessionRecord> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    StreamSessionRecord(
                        id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                        startedAtMs = o.optLong("startedAtMs", 0L),
                        durationSec = o.optLong("durationSec", 0L),
                        endpointHost = o.optString("endpointHost", "custom-rtmp"),
                        resolutionLabel = o.optString("resolutionLabel", "720p"),
                        fps = o.optInt("fps", 30),
                        codecLabel = o.optString("codecLabel", "H.264"),
                        avgBitrateKbps = o.optInt("avgBitrateKbps", 0),
                        totalBytesSent = o.optLong("totalBytesSent", 0L),
                        droppedFrames = o.optLong("droppedFrames", 0L),
                        status = o.optString("status", "Completed"),
                        errorSummary = o.optString("errorSummary", ""),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun encodeAudioMix(mix: AudioMixSettings): String = JSONObject().apply {
        put("micVolume", mix.micVolume.toDouble())
        put("mediaVolume", mix.mediaVolume.toDouble())
        put("bgmVolume", mix.bgmVolume.toDouble())
        put("masterMuted", mix.masterMuted)
        if (mix.bgmUriString != null) put("bgmUriString", mix.bgmUriString)
        put("bgmTitle", mix.bgmTitle)
        put("bgmLoop", mix.bgmLoop)
    }.toString()

    private fun decodeAudioMix(json: String): AudioMixSettings = runCatching {
        val obj = JSONObject(json)
        AudioMixSettings(
            micVolume = obj.optDouble("micVolume", 1.0).toFloat().coerceIn(0f, 1.5f),
            mediaVolume = obj.optDouble("mediaVolume", 1.0).toFloat().coerceIn(0f, 1.5f),
            bgmVolume = obj.optDouble("bgmVolume", 0.35).toFloat().coerceIn(0f, 1.5f),
            masterMuted = obj.optBoolean("masterMuted", false),
            bgmUriString = obj.optString("bgmUriString").takeIf { it.isNotBlank() },
            bgmTitle = obj.optString("bgmTitle"),
            bgmLoop = obj.optBoolean("bgmLoop", true),
            bgmPlaying = false,
        )
    }.getOrDefault(AudioMixSettings())

    internal fun encodeScenes(scenes: List<StudioScene>): String {
        val arr = JSONArray()
        for (s in scenes) {
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("sourceType", s.sourceType.id)
                    put("pipLayout", s.pipLayout.id)
                    put("pipScale", s.pipScale.toDouble())
                    put("outputFormat", s.outputFormat.id)
                    put("zoom", s.sourceTransform.zoom.toDouble())
                    put("panX", s.sourceTransform.panX.toDouble())
                    put("panY", s.sourceTransform.panY.toDouble())
                    put("rotationDeg", s.sourceTransform.rotationDeg.toDouble())
                    put("flipHorizontal", s.sourceTransform.flipHorizontal)
                    put("playbackEndMode", s.playbackEndMode.id)
                    if (s.linkedPlaylistItemId != null) put("linkedPlaylistItemId", s.linkedPlaylistItemId)
                    put("layers", encodeLayers(s.layers))
                },
            )
        }
        return arr.toString()
    }

    internal fun decodeScenes(json: String, fallbackLayers: List<StudioLayer>): List<StudioScene> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    StudioScene(
                        id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                        name = o.optString("name", "Scene ${i + 1}"),
                        sourceType = VideoSourceType.fromId(o.optString("sourceType")),
                        pipLayout = PipLayout.fromId(o.optString("pipLayout")),
                        pipScale = o.optDouble("pipScale", 0.28).toFloat().coerceIn(0.18f, 0.45f),
                        outputFormat = OutputFormat.fromId(o.optString("outputFormat")),
                        sourceTransform = SourceTransform(
                            zoom = o.optDouble("zoom", 1.0).toFloat(),
                            panX = o.optDouble("panX", 0.0).toFloat(),
                            panY = o.optDouble("panY", 0.0).toFloat(),
                            rotationDeg = o.optDouble("rotationDeg", 0.0).toFloat(),
                            flipHorizontal = o.optBoolean("flipHorizontal", false),
                        ),
                        playbackEndMode = PlaybackEndMode.fromId(o.optString("playbackEndMode")),
                        linkedPlaylistItemId = o.optString("linkedPlaylistItemId").takeIf { it.isNotBlank() },
                        layers = o.optString("layers").takeIf { it.isNotBlank() }?.let { decodeLayers(it) } ?: fallbackLayers,
                    ),
                )
            }
        }
    }.getOrDefault(defaultScenes(fallbackLayers)).ifEmpty { defaultScenes(fallbackLayers) }

    internal fun encodePlaylist(items: List<PlaylistVideoItem>): String {
        val array = JSONArray()
        for (item in items) {
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("uriString", item.uriString)
                    put("title", item.title)
                    put("durationMs", item.durationMs)
                    put("width", item.width)
                    put("height", item.height)
                    put("rotationDeg", item.rotationDeg)
                    put("sizeBytes", item.sizeBytes)
                    if (item.thumbnailPath != null) put("thumbnailPath", item.thumbnailPath)
                },
            )
        }
        return array.toString()
    }

    internal fun decodePlaylist(json: String): List<PlaylistVideoItem> = runCatching {
        val array = JSONArray(json)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val uri = obj.optString("uriString")
                if (uri.isNotBlank()) {
                    add(
                        PlaylistVideoItem(
                            id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            uriString = uri,
                            title = obj.optString("title", "Video ${i + 1}"),
                            durationMs = obj.optLong("durationMs", 0L),
                            width = obj.optInt("width", 0),
                            height = obj.optInt("height", 0),
                            rotationDeg = obj.optInt("rotationDeg", 0),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            thumbnailPath = obj.optString("thumbnailPath").takeIf { it.isNotBlank() },
                        ),
                    )
                }
            }
        }
    }.getOrDefault(emptyList())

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
                    put("animation", layer.animation.id)
                    put("animationSpeed", layer.animationSpeed.toDouble())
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
                        animation = LayerAnimation.fromId(obj.optString("animation")),
                        animationSpeed = obj.optDouble("animationSpeed", 1.0).toFloat().coerceIn(0.4f, 3f),
                    ),
                )
            }
        }
    }.getOrDefault(defaultLayers())

    companion object {
        fun defaultScenes(baseLayers: List<StudioLayer> = defaultLayers()): List<StudioScene> = listOf(
            StudioScene(
                id = "scene_main",
                name = "Main Live",
                sourceType = VideoSourceType.CAMERA_BACK,
                pipLayout = PipLayout.NONE,
                layers = baseLayers,
            ),
            StudioScene(
                id = "scene_pip",
                name = "Screen + PiP",
                sourceType = VideoSourceType.SCREEN_CAPTURE,
                pipLayout = PipLayout.CAM_BOTTOM_RIGHT,
                pipScale = 0.28f,
                layers = baseLayers,
            ),
            StudioScene(
                id = "scene_brb",
                name = "Intermission",
                sourceType = VideoSourceType.NONE,
                pipLayout = PipLayout.NONE,
                layers = listOf(
                    StudioLayer(
                        id = "brb_banner",
                        name = "Break Banner",
                        type = LayerType.TEXT,
                        text = "STARTING SOON • STAY TUNED",
                        fontSizeSp = 22f,
                        bgColorArgb = 0xE60A3040L,
                        textColorArgb = 0xFF00D4FFL,
                        animation = LayerAnimation.FADE_CYCLE,
                        offsetY = -0.05f,
                    ),
                    StudioLayer(
                        id = "brb_ticker",
                        name = "Info Ticker",
                        type = LayerType.TICKER,
                        text = "Live Studio Pro  •  Direct Mobile RTMP Broadcast  •  We will be live shortly!",
                        subtitle = "UP NEXT",
                        fontSizeSp = 12f,
                        offsetY = 0.43f,
                        animation = LayerAnimation.SCROLL,
                    ),
                ),
            ),
        )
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
