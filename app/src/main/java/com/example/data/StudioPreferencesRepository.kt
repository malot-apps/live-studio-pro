package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.AudioDspSettings
import com.example.model.AudioMixSettings
import com.example.model.DeveloperProfile
import com.example.model.EncoderBitrateMode
import com.example.model.PaymentMethodConfig
import com.example.model.PaymentMethodType
import com.example.model.PaymentMethodsBundle
import com.example.model.PremiumPackage
import com.example.model.RemoteAdsConfig
import com.example.model.RemoteAnnouncement
import com.example.model.RemoteBrandingConfig
import com.example.model.RemoteConfigBundle
import com.example.model.RemoteFeatureFlags
import com.example.model.RemoteMaintenanceConfig
import com.example.model.RemoteUpdateConfig
import com.example.model.RtmpDestination
import com.example.model.ScenePresetItem
import com.example.model.SocialJoinPromptConfig
import com.example.model.SocialLinks
import com.example.model.SocialPromptState
import com.example.model.StudioAccentPreset
import com.example.model.UserEntitlement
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
    val appLanguage: AppLanguage = AppLanguage.EN,
    val accentPreset: StudioAccentPreset = StudioAccentPreset.OBSIDIAN_CYAN,
    val audioDsp: AudioDspSettings = AudioDspSettings(),
    val multiDestinations: List<RtmpDestination> = emptyList(),
    val scenePresets: List<ScenePresetItem> = emptyList(),
    val installId: String = "",
    val skippedUpdateVersionCode: Int = 0,
    val cachedRemoteConfig: RemoteConfigBundle = RemoteConfigBundle(),
    val rewardedPassUntilMs: Long = 0L,
    val cachedEntitlement: UserEntitlement = UserEntitlement(),
    val socialPromptState: SocialPromptState = SocialPromptState(),
    val lastAnnouncementKey: String = "",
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
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val AUDIO_DSP_JSON = stringPreferencesKey("audio_dsp_json")
        val MULTI_DEST_JSON = stringPreferencesKey("multi_dest_json")
        val SCENE_PRESETS_JSON = stringPreferencesKey("scene_presets_json")
        val INSTALL_ID = stringPreferencesKey("anonymous_install_id")
        val SKIPPED_UPDATE_CODE = intPreferencesKey("skipped_update_version_code")
        val CACHED_REMOTE_CONFIG = stringPreferencesKey("cached_remote_config_json")
        val REWARDED_PASS_UNTIL_MS = longPreferencesKey("rewarded_pass_until_ms")
        val CACHED_ENTITLEMENT = stringPreferencesKey("cached_entitlement_json")
        val SOCIAL_PROMPT_STATE = stringPreferencesKey("social_prompt_state_json")
        val LAST_ANNOUNCEMENT_KEY = stringPreferencesKey("last_announcement_key")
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
        val appLanguage = AppLanguage.fromCode(prefs[Keys.APP_LANGUAGE])
        val accentPreset = StudioAccentPreset.fromId(prefs[Keys.ACCENT_PRESET])
        val audioDsp = prefs[Keys.AUDIO_DSP_JSON]?.let { decodeAudioDsp(it) } ?: AudioDspSettings()
        val multiDest = prefs[Keys.MULTI_DEST_JSON]?.let { decodeMultiDestinations(it) } ?: emptyList()
        val scenePresets = prefs[Keys.SCENE_PRESETS_JSON]?.let { decodeScenePresets(it) } ?: emptyList()
        val installId = prefs[Keys.INSTALL_ID].orEmpty()
        val skippedUpdate = prefs[Keys.SKIPPED_UPDATE_CODE] ?: 0
        val cachedRemote = prefs[Keys.CACHED_REMOTE_CONFIG]?.let { decodeRemoteConfig(it) } ?: RemoteConfigBundle()
        val rewardedPassUntilMs = prefs[Keys.REWARDED_PASS_UNTIL_MS] ?: 0L
        val cachedEntitlement = prefs[Keys.CACHED_ENTITLEMENT]?.let { decodeEntitlement(it) } ?: UserEntitlement()
        val socialPromptState = prefs[Keys.SOCIAL_PROMPT_STATE]?.let { decodeSocialPromptState(it) } ?: SocialPromptState()
        val lastAnnouncementKey = prefs[Keys.LAST_ANNOUNCEMENT_KEY].orEmpty()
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
            appLanguage = appLanguage,
            accentPreset = accentPreset,
            audioDsp = audioDsp,
            multiDestinations = multiDest,
            scenePresets = scenePresets,
            installId = installId,
            skippedUpdateVersionCode = skippedUpdate,
            cachedRemoteConfig = cachedRemote,
            rewardedPassUntilMs = rewardedPassUntilMs,
            cachedEntitlement = cachedEntitlement,
            socialPromptState = socialPromptState,
            lastAnnouncementKey = lastAnnouncementKey,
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

    suspend fun saveAppLanguage(language: AppLanguage) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = language.code
        }
    }

    suspend fun saveAccentPreset(preset: StudioAccentPreset) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.ACCENT_PRESET] = preset.id
        }
    }

    suspend fun saveAudioDsp(dsp: AudioDspSettings) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.AUDIO_DSP_JSON] = encodeAudioDsp(dsp)
        }
    }

    suspend fun saveMultiDestinations(destinations: List<RtmpDestination>) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.MULTI_DEST_JSON] = encodeMultiDestinations(destinations)
        }
    }

    suspend fun saveScenePresets(presets: List<ScenePresetItem>) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.SCENE_PRESETS_JSON] = encodeScenePresets(presets)
        }
    }

    suspend fun ensureInstallId(existing: String): String {
        if (existing.isNotBlank()) return existing
        val generated = "lsp_${java.util.UUID.randomUUID().toString().replace("-", "").take(20)}"
        context.studioDataStore.edit { prefs ->
            if (prefs[Keys.INSTALL_ID].isNullOrBlank()) {
                prefs[Keys.INSTALL_ID] = generated
            }
        }
        return generated
    }

    suspend fun saveSkippedUpdateVersionCode(code: Int) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.SKIPPED_UPDATE_CODE] = code
        }
    }

    suspend fun saveCachedRemoteConfig(bundle: RemoteConfigBundle) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.CACHED_REMOTE_CONFIG] = encodeRemoteConfig(bundle)
        }
    }

    suspend fun saveRewardedPassUntilMs(untilMs: Long) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.REWARDED_PASS_UNTIL_MS] = untilMs.coerceAtLeast(0L)
        }
    }

    suspend fun saveCachedEntitlement(entitlement: UserEntitlement) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.CACHED_ENTITLEMENT] = encodeEntitlement(entitlement)
        }
    }

    suspend fun saveSocialPromptState(state: SocialPromptState) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.SOCIAL_PROMPT_STATE] = encodeSocialPromptState(state)
        }
    }

    suspend fun saveLastAnnouncementKey(key: String) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.LAST_ANNOUNCEMENT_KEY] = key.take(200)
        }
    }

    internal fun encodeEntitlement(e: UserEntitlement): String = JSONObject().apply {
        put("active", e.active)
        put("packageId", e.packageId)
        put("packageName", e.packageName)
        put("removeAds", e.removeAds)
        put("unlockMultiDest", e.unlockMultiDest)
        put("unlockProThemes", e.unlockProThemes)
        put("prioritySupport", e.prioritySupport)
        put("durationDays", e.durationDays)
        put("startedAtMs", e.startedAtMs)
        put("expiresAtMs", e.expiresAtMs)
        put("serverVerifiedAtMs", e.serverVerifiedAtMs)
    }.toString()

    internal fun decodeEntitlement(json: String): UserEntitlement = runCatching {
        val o = JSONObject(json)
        UserEntitlement(
            active = o.optBoolean("active", false),
            packageId = o.optString("packageId"),
            packageName = o.optString("packageName"),
            removeAds = o.optBoolean("removeAds", false),
            unlockMultiDest = o.optBoolean("unlockMultiDest", false),
            unlockProThemes = o.optBoolean("unlockProThemes", false),
            prioritySupport = o.optBoolean("prioritySupport", false),
            durationDays = o.optInt("durationDays", 0),
            startedAtMs = o.optLong("startedAtMs", 0L),
            expiresAtMs = o.optLong("expiresAtMs", 0L),
            serverVerifiedAtMs = o.optLong("serverVerifiedAtMs", 0L),
            fromCache = true,
        )
    }.getOrDefault(UserEntitlement())

    internal fun encodeSocialPromptState(s: SocialPromptState): String = JSONObject().apply {
        put("lastShownMs", s.lastShownMs)
        put("shownCount", s.shownCount)
        put("dismissedForever", s.dismissedForever)
    }.toString()

    internal fun decodeSocialPromptState(json: String): SocialPromptState = runCatching {
        val o = JSONObject(json)
        SocialPromptState(
            lastShownMs = o.optLong("lastShownMs", 0L),
            shownCount = o.optInt("shownCount", 0),
            dismissedForever = o.optBoolean("dismissedForever", false),
        )
    }.getOrDefault(SocialPromptState())

    internal fun encodeAudioDsp(dsp: AudioDspSettings): String = JSONObject().apply {
        put("noiseGateEnabled", dsp.noiseGateEnabled)
        put("noiseGateThresholdDb", dsp.noiseGateThresholdDb.toDouble())
        put("highPassEnabled", dsp.highPassEnabled)
        put("highPassCutoffHz", dsp.highPassCutoffHz)
        put("compressorEnabled", dsp.compressorEnabled)
        put("autoDuckingEnabled", dsp.autoDuckingEnabled)
        put("duckingAmount", dsp.duckingAmount.toDouble())
    }.toString()

    internal fun decodeAudioDsp(json: String): AudioDspSettings = runCatching {
        val o = JSONObject(json)
        AudioDspSettings(
            noiseGateEnabled = o.optBoolean("noiseGateEnabled", false),
            noiseGateThresholdDb = o.optDouble("noiseGateThresholdDb", -42.0).toFloat().coerceIn(-65f, -12f),
            highPassEnabled = o.optBoolean("highPassEnabled", true),
            highPassCutoffHz = o.optInt("highPassCutoffHz", 100).coerceIn(60, 200),
            compressorEnabled = o.optBoolean("compressorEnabled", true),
            autoDuckingEnabled = o.optBoolean("autoDuckingEnabled", false),
            duckingAmount = o.optDouble("duckingAmount", 0.55).toFloat().coerceIn(0.15f, 0.88f),
        )
    }.getOrDefault(AudioDspSettings())

    private fun encodeMultiDestinations(list: List<RtmpDestination>): String {
        val arr = JSONArray()
        for (d in list) {
            val encKey = if (d.streamKey.isNotEmpty()) SecureKeyStore.encrypt(d.streamKey) else ""
            arr.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("name", d.name)
                    put("serverUrl", d.serverUrl)
                    put("streamKeyEnc", encKey)
                    put("enabled", d.enabled)
                    put("platform", d.platform)
                },
            )
        }
        return arr.toString()
    }

    private fun decodeMultiDestinations(json: String): List<RtmpDestination> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val enc = o.optString("streamKeyEnc")
                add(
                    RtmpDestination(
                        id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                        name = o.optString("name", "Destination ${i + 1}"),
                        serverUrl = o.optString("serverUrl"),
                        streamKey = if (enc.isNotEmpty()) SecureKeyStore.decrypt(enc) else "",
                        enabled = o.optBoolean("enabled", true),
                        platform = o.optString("platform", "Custom"),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun encodeScenePresets(list: List<ScenePresetItem>): String {
        val arr = JSONArray()
        for (p in list.take(25)) {
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("description", p.description)
                    put("sceneCount", p.sceneCount)
                    put("scenesJson", p.scenesJson)
                    put("createdAtMs", p.createdAtMs)
                },
            )
        }
        return arr.toString()
    }

    private fun decodeScenePresets(json: String): List<ScenePresetItem> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    ScenePresetItem(
                        id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                        name = o.optString("name", "Preset ${i + 1}"),
                        description = o.optString("description"),
                        sceneCount = o.optInt("sceneCount", 0),
                        scenesJson = o.optString("scenesJson"),
                        createdAtMs = o.optLong("createdAtMs", 0L),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    internal fun encodeRemoteConfig(b: RemoteConfigBundle): String = JSONObject().apply {
        put("lastSyncedMs", b.lastSyncedMs)
        put("branding", JSONObject().apply {
            put("appName", b.branding.appName)
            put("tagline", b.branding.tagline)
            put("logoUrl", b.branding.logoUrl)
            put("accentTheme", b.branding.accentTheme)
        })
        put("updates", JSONObject().apply {
            put("latestVersionCode", b.updates.latestVersionCode)
            put("latestVersionName", b.updates.latestVersionName)
            put("changelog", b.updates.changelog)
            put("apkUrl", b.updates.apkUrl)
            put("sha256", b.updates.sha256)
            put("forceUpdate", b.updates.forceUpdate)
            put("minSupportedVersionCode", b.updates.minSupportedVersionCode)
        })
        put("ads", JSONObject().apply {
            put("enabled", b.ads.enabled)
            put("bannerEnabled", b.ads.bannerEnabled)
            put("nativeEnabled", b.ads.nativeEnabled)
            put("interstitialEnabled", b.ads.interstitialEnabled)
            put("rewardedEnabled", b.ads.rewardedEnabled)
            put("testMode", b.ads.testMode)
            put("interstitialMinIntervalSec", b.ads.interstitialMinIntervalSec)
            put("rewardedAdFreeMinutes", b.ads.rewardedAdFreeMinutes)
            put("primaryNetwork", b.ads.primaryNetwork)
            put("fallbackEnabled", b.ads.fallbackEnabled)
            put("unityGameId", b.ads.unityGameId)
            put("unityBannerUnitId", b.ads.unityBannerUnitId)
            put("unityInterstitialUnitId", b.ads.unityInterstitialUnitId)
            put("unityRewardedUnitId", b.ads.unityRewardedUnitId)
            put("startIoAppId", b.ads.startIoAppId)
        })
        put("maintenance", JSONObject().apply {
            put("enabled", b.maintenance.enabled)
            put("title", b.maintenance.title)
            put("message", b.maintenance.message)
            put("eta", b.maintenance.eta)
        })
        put("features", JSONObject().apply {
            put("multiDestinationEnabled", b.features.multiDestinationEnabled)
            put("autoUpdaterEnabled", b.features.autoUpdaterEnabled)
            put("cloudSyncEnabled", b.features.cloudSyncEnabled)
            put("audioDspEnabled", b.features.audioDspEnabled)
            put("bengaliEnabled", b.features.bengaliEnabled)
            put("supportCenterEnabled", b.features.supportCenterEnabled)
        })
        put("developer", JSONObject().apply {
            put("name", b.developer.name)
            put("role", b.developer.role)
            put("photoUrl", b.developer.photoUrl)
            put("bio", b.developer.bio)
            put("email", b.developer.email)
            put("phone", b.developer.phone)
        })
        put("social", JSONObject().apply {
            put("facebook", b.social.facebook)
            put("youtube", b.social.youtube)
            put("telegram", b.social.telegram)
            put("whatsapp", b.social.whatsapp)
            put("website", b.social.website)
            put("github", b.social.github)
        })
        put("announcement", JSONObject().apply {
            put("enabled", b.announcement.enabled)
            put("title", b.announcement.title)
            put("body", b.announcement.body)
            put("actionLabel", b.announcement.actionLabel)
            put("actionUrl", b.announcement.actionUrl)
            put("level", b.announcement.level)
        })
        put("packages", JSONArray().apply {
            b.packages.forEach { pkg ->
                put(JSONObject().apply {
                    put("id", pkg.id)
                    put("name", pkg.name)
                    put("tagline", pkg.tagline)
                    put("priceBdt", pkg.priceBdt)
                    put("priceUsd", pkg.priceUsd)
                    put("durationDays", pkg.durationDays)
                    put("features", JSONArray(pkg.features))
                    put("removeAds", pkg.removeAds)
                    put("unlockMultiDest", pkg.unlockMultiDest)
                    put("unlockProThemes", pkg.unlockProThemes)
                    put("prioritySupport", pkg.prioritySupport)
                    put("popular", pkg.popular)
                    put("enabled", pkg.enabled)
                })
            }
        })
        put("paymentMethods", JSONObject().apply {
            fun encodeMethod(m: PaymentMethodConfig) = JSONObject().apply {
                put("enabled", m.enabled)
                put("number", m.number)
                put("accountType", m.accountType)
                put("instructions", m.instructions)
            }
            put("bkash", encodeMethod(b.paymentMethods.bkash))
            put("nagad", encodeMethod(b.paymentMethods.nagad))
            put("rocket", encodeMethod(b.paymentMethods.rocket))
            put("generalNote", b.paymentMethods.generalNote)
        })
        put("joinPrompt", JSONObject().apply {
            put("enabled", b.joinPrompt.enabled)
            put("title", b.joinPrompt.title)
            put("body", b.joinPrompt.body)
            put("ctaLabel", b.joinPrompt.ctaLabel)
            put("platform", b.joinPrompt.platform)
            put("intervalHours", b.joinPrompt.intervalHours)
            put("maxShows", b.joinPrompt.maxShows)
        })
    }.toString()

    internal fun decodeRemoteConfig(json: String): RemoteConfigBundle = runCatching {
        val o = JSONObject(json)
        val br = o.optJSONObject("branding")
        val up = o.optJSONObject("updates")
        val ad = o.optJSONObject("ads")
        val mn = o.optJSONObject("maintenance")
        val ft = o.optJSONObject("features")
        val dv = o.optJSONObject("developer")
        val sc = o.optJSONObject("social")
        val an = o.optJSONObject("announcement")
        RemoteConfigBundle(
            branding = RemoteBrandingConfig(
                appName = br?.optString("appName").orEmpty().ifBlank { "Live Studio Pro" },
                tagline = br?.optString("tagline").orEmpty().ifBlank { "Pro Mobile Broadcast Platform" },
                logoUrl = br?.optString("logoUrl").orEmpty(),
                accentTheme = br?.optString("accentTheme").orEmpty().ifBlank { "obsidian_cyan" },
            ),
            updates = RemoteUpdateConfig(
                latestVersionCode = up?.optInt("latestVersionCode", 300) ?: 300,
                latestVersionName = up?.optString("latestVersionName").orEmpty().ifBlank { "3.0.0" },
                changelog = up?.optString("changelog").orEmpty(),
                apkUrl = up?.optString("apkUrl").orEmpty().ifBlank { RemoteUpdateConfig.DEFAULT_PERMANENT_APK_URL },
                sha256 = up?.optString("sha256").orEmpty(),
                forceUpdate = up?.optBoolean("forceUpdate", false) ?: false,
                minSupportedVersionCode = up?.optInt("minSupportedVersionCode", 1) ?: 1,
            ),
            ads = RemoteAdsConfig(
                enabled = ad?.optBoolean("enabled", false) ?: false,
                bannerEnabled = ad?.optBoolean("bannerEnabled", true) ?: true,
                nativeEnabled = ad?.optBoolean("nativeEnabled", true) ?: true,
                interstitialEnabled = ad?.optBoolean("interstitialEnabled", false) ?: false,
                rewardedEnabled = ad?.optBoolean("rewardedEnabled", true) ?: true,
                testMode = ad?.optBoolean("testMode", true) ?: true,
                interstitialMinIntervalSec = (ad?.optInt("interstitialMinIntervalSec", 180) ?: 180).coerceIn(30, 86400),
                rewardedAdFreeMinutes = (ad?.optInt("rewardedAdFreeMinutes", 60) ?: 60).coerceIn(5, 1440),
                primaryNetwork = ad?.optString("primaryNetwork").orEmpty().ifBlank { "unity_ads" },
                fallbackEnabled = ad?.optBoolean("fallbackEnabled", true) ?: true,
                unityGameId = ad?.optString("unityGameId").orEmpty(),
                unityBannerUnitId = ad?.optString("unityBannerUnitId").orEmpty().ifBlank { "Banner_Android" },
                unityInterstitialUnitId = ad?.optString("unityInterstitialUnitId").orEmpty().ifBlank { "Interstitial_Android" },
                unityRewardedUnitId = ad?.optString("unityRewardedUnitId").orEmpty().ifBlank { "Rewarded_Android" },
                startIoAppId = ad?.optString("startIoAppId").orEmpty(),
            ),
            maintenance = RemoteMaintenanceConfig(
                enabled = mn?.optBoolean("enabled", false) ?: false,
                title = mn?.optString("title").orEmpty().ifBlank { "Scheduled Maintenance" },
                message = mn?.optString("message").orEmpty(),
                eta = mn?.optString("eta").orEmpty(),
            ),
            features = RemoteFeatureFlags(
                multiDestinationEnabled = ft?.optBoolean("multiDestinationEnabled", true) ?: true,
                autoUpdaterEnabled = ft?.optBoolean("autoUpdaterEnabled", true) ?: true,
                cloudSyncEnabled = ft?.optBoolean("cloudSyncEnabled", true) ?: true,
                audioDspEnabled = ft?.optBoolean("audioDspEnabled", true) ?: true,
                bengaliEnabled = ft?.optBoolean("bengaliEnabled", true) ?: true,
                supportCenterEnabled = ft?.optBoolean("supportCenterEnabled", true) ?: true,
            ),
            developer = DeveloperProfile(
                name = dv?.optString("name").orEmpty().ifBlank { "Malot Apps" },
                role = dv?.optString("role").orEmpty().ifBlank { "Lead Android & Broadcast Engineer" },
                photoUrl = dv?.optString("photoUrl").orEmpty(),
                bio = dv?.optString("bio").orEmpty(),
                email = dv?.optString("email").orEmpty().ifBlank { "tonmoymirmoloy@gmail.com" },
                phone = dv?.optString("phone").orEmpty(),
            ),
            social = SocialLinks(
                facebook = sc?.optString("facebook").orEmpty(),
                youtube = sc?.optString("youtube").orEmpty(),
                telegram = sc?.optString("telegram").orEmpty(),
                whatsapp = sc?.optString("whatsapp").orEmpty(),
                website = sc?.optString("website").orEmpty().ifBlank { "https://github.com/malot-apps/live-studio-pro" },
                github = sc?.optString("github").orEmpty().ifBlank { "https://github.com/malot-apps/live-studio-pro" },
            ),
            announcement = RemoteAnnouncement(
                enabled = an?.optBoolean("enabled", false) ?: false,
                title = an?.optString("title").orEmpty(),
                body = an?.optString("body").orEmpty(),
                actionLabel = an?.optString("actionLabel").orEmpty(),
                actionUrl = an?.optString("actionUrl").orEmpty(),
                level = an?.optString("level").orEmpty().ifBlank { "info" },
            ),
            packages = run {
                val arr = o.optJSONArray("packages") ?: return@run PremiumPackage.defaults()
                buildList {
                    for (i in 0 until arr.length()) {
                        val p = arr.optJSONObject(i) ?: continue
                        val id = p.optString("id")
                        val name = p.optString("name")
                        val priceBdt = p.optInt("priceBdt", 0)
                        val days = p.optInt("durationDays", 0)
                        if (id.isBlank() || name.isBlank() || priceBdt <= 0 || days <= 0) continue
                        val fArr = p.optJSONArray("features")
                        val feats = if (fArr != null) List(fArr.length()) { idx -> fArr.optString(idx) }.filter { it.isNotBlank() } else emptyList()
                        add(
                            PremiumPackage(
                                id = id,
                                name = name,
                                tagline = p.optString("tagline"),
                                priceBdt = priceBdt,
                                priceUsd = p.optDouble("priceUsd", 0.0),
                                durationDays = days,
                                features = feats,
                                removeAds = p.optBoolean("removeAds", true),
                                unlockMultiDest = p.optBoolean("unlockMultiDest", false),
                                unlockProThemes = p.optBoolean("unlockProThemes", true),
                                prioritySupport = p.optBoolean("prioritySupport", false),
                                popular = p.optBoolean("popular", false),
                                enabled = p.optBoolean("enabled", true),
                            ),
                        )
                    }
                }.ifEmpty { PremiumPackage.defaults() }
            },
            paymentMethods = run {
                val pm = o.optJSONObject("paymentMethods") ?: return@run PaymentMethodsBundle()
                val def = PaymentMethodsBundle()
                fun decodeM(key: String, type: PaymentMethodType, fb: PaymentMethodConfig): PaymentMethodConfig {
                    val m = pm.optJSONObject(key) ?: return fb
                    return PaymentMethodConfig(
                        type = type,
                        enabled = m.optBoolean("enabled", fb.enabled),
                        number = m.optString("number"),
                        accountType = m.optString("accountType").ifBlank { fb.accountType },
                        instructions = m.optString("instructions").ifBlank { fb.instructions },
                    )
                }
                PaymentMethodsBundle(
                    bkash = decodeM("bkash", PaymentMethodType.BKASH, def.bkash),
                    nagad = decodeM("nagad", PaymentMethodType.NAGAD, def.nagad),
                    rocket = decodeM("rocket", PaymentMethodType.ROCKET, def.rocket),
                    generalNote = pm.optString("generalNote").ifBlank { def.generalNote },
                )
            },
            joinPrompt = run {
                val jp = o.optJSONObject("joinPrompt") ?: return@run SocialJoinPromptConfig()
                val def = SocialJoinPromptConfig()
                SocialJoinPromptConfig(
                    enabled = jp.optBoolean("enabled", false),
                    title = jp.optString("title").ifBlank { def.title },
                    body = jp.optString("body").ifBlank { def.body },
                    ctaLabel = jp.optString("ctaLabel").ifBlank { def.ctaLabel },
                    platform = jp.optString("platform").ifBlank { def.platform },
                    intervalHours = jp.optInt("intervalHours", 72).coerceIn(1, 720),
                    maxShows = jp.optInt("maxShows", 3).coerceIn(1, 50),
                )
            },
            lastSyncedMs = o.optLong("lastSyncedMs", 0L),
            fromCache = true,
        )
    }.getOrDefault(RemoteConfigBundle())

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
