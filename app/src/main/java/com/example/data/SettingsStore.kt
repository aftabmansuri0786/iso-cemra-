package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cameraSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "camera_pro_settings")

class SettingsStore(private val context: Context) {

    private object Keys {
        val PHOTO_RESOLUTION = stringPreferencesKey("photo_resolution")
        val VIDEO_RESOLUTION = stringPreferencesKey("video_resolution")
        val VIDEO_FPS = stringPreferencesKey("video_fps")
        val VIDEO_CODEC = stringPreferencesKey("video_codec")
        val COLOR_SPACE = stringPreferencesKey("color_space")
        val SHOW_GRID = booleanPreferencesKey("show_grid")
        val SHOW_LEVEL = booleanPreferencesKey("show_level")
        val SHOW_HISTOGRAM = booleanPreferencesKey("show_histogram")
        val VOLUME_SHUTTER = booleanPreferencesKey("volume_shutter")
        val WATERMARK = booleanPreferencesKey("watermark")
        val HAPTIC = booleanPreferencesKey("haptic")
        val MIRROR_FRONT = booleanPreferencesKey("mirror_front")
        val SAVE_RAW = booleanPreferencesKey("save_raw")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val LANGUAGE = stringPreferencesKey("language_code")
        val LMC_PRESETS_JSON = stringPreferencesKey("lmc_presets_json")
        val ACTIVE_LMC_PRESET_ID = stringPreferencesKey("active_lmc_preset_id")
    }

    val lmcPresetsFlow: Flow<List<LmcXmlPreset>> = context.cameraSettingsDataStore.data.map { prefs ->
        LmcXmlPreset.listFromJsonString(prefs[Keys.LMC_PRESETS_JSON])
    }

    val activeLmcPresetIdFlow: Flow<String?> = context.cameraSettingsDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_LMC_PRESET_ID]?.takeIf { it.isNotBlank() }
    }

    suspend fun saveLmcPresets(presets: List<LmcXmlPreset>, activeId: String?) {
        context.cameraSettingsDataStore.edit { prefs ->
            prefs[Keys.LMC_PRESETS_JSON] = LmcXmlPreset.listToJsonString(presets)
            if (activeId.isNullOrBlank()) {
                prefs.remove(Keys.ACTIVE_LMC_PRESET_ID)
            } else {
                prefs[Keys.ACTIVE_LMC_PRESET_ID] = activeId
            }
        }
    }

    val settingsFlow: Flow<CameraSettings> = context.cameraSettingsDataStore.data.map { prefs ->
        CameraSettings(
            photoResolution = prefs[Keys.PHOTO_RESOLUTION] ?: "Max (12MP+)",
            videoResolution = prefs[Keys.VIDEO_RESOLUTION]?.let { name ->
                VideoResolutionOption.entries.firstOrNull { it.name == name }
            } ?: VideoResolutionOption.FHD_1080,
            videoFrameRate = prefs[Keys.VIDEO_FPS]?.let { name ->
                VideoFrameRateOption.entries.firstOrNull { it.name == name }
            } ?: VideoFrameRateOption.FPS_30,
            videoCodec = prefs[Keys.VIDEO_CODEC]?.let { name ->
                VideoCodecOption.entries.firstOrNull { it.name == name }
            } ?: VideoCodecOption.HEVC,
            colorSpace = prefs[Keys.COLOR_SPACE]?.let { name ->
                ColorSpaceOption.entries.firstOrNull { it.name == name }
            } ?: ColorSpaceOption.SDR,
            showGrid = prefs[Keys.SHOW_GRID] ?: true,
            showLevel = prefs[Keys.SHOW_LEVEL] ?: true,
            showHistogram = prefs[Keys.SHOW_HISTOGRAM] ?: true,
            volumeButtonShutter = prefs[Keys.VOLUME_SHUTTER] ?: true,
            watermarkEnabled = prefs[Keys.WATERMARK] ?: false,
            hapticFeedback = prefs[Keys.HAPTIC] ?: true,
            mirrorFrontCamera = prefs[Keys.MIRROR_FRONT] ?: true,
            saveRawWhenSupported = prefs[Keys.SAVE_RAW] ?: false,
            darkMode = prefs[Keys.DARK_MODE] ?: true,
            languageCode = prefs[Keys.LANGUAGE] ?: "en"
        )
    }

    suspend fun update(transform: (CameraSettings) -> CameraSettings) {
        context.cameraSettingsDataStore.edit { prefs ->
            val current = CameraSettings(
                photoResolution = prefs[Keys.PHOTO_RESOLUTION] ?: "Max (12MP+)",
                videoResolution = prefs[Keys.VIDEO_RESOLUTION]?.let { n ->
                    VideoResolutionOption.entries.firstOrNull { it.name == n }
                } ?: VideoResolutionOption.FHD_1080,
                videoFrameRate = prefs[Keys.VIDEO_FPS]?.let { n ->
                    VideoFrameRateOption.entries.firstOrNull { it.name == n }
                } ?: VideoFrameRateOption.FPS_30,
                videoCodec = prefs[Keys.VIDEO_CODEC]?.let { n ->
                    VideoCodecOption.entries.firstOrNull { it.name == n }
                } ?: VideoCodecOption.HEVC,
                colorSpace = prefs[Keys.COLOR_SPACE]?.let { n ->
                    ColorSpaceOption.entries.firstOrNull { it.name == n }
                } ?: ColorSpaceOption.SDR,
                showGrid = prefs[Keys.SHOW_GRID] ?: true,
                showLevel = prefs[Keys.SHOW_LEVEL] ?: true,
                showHistogram = prefs[Keys.SHOW_HISTOGRAM] ?: true,
                volumeButtonShutter = prefs[Keys.VOLUME_SHUTTER] ?: true,
                watermarkEnabled = prefs[Keys.WATERMARK] ?: false,
                hapticFeedback = prefs[Keys.HAPTIC] ?: true,
                mirrorFrontCamera = prefs[Keys.MIRROR_FRONT] ?: true,
                saveRawWhenSupported = prefs[Keys.SAVE_RAW] ?: false,
                darkMode = prefs[Keys.DARK_MODE] ?: true,
                languageCode = prefs[Keys.LANGUAGE] ?: "en"
            )
            val next = transform(current)
            prefs[Keys.PHOTO_RESOLUTION] = next.photoResolution
            prefs[Keys.VIDEO_RESOLUTION] = next.videoResolution.name
            prefs[Keys.VIDEO_FPS] = next.videoFrameRate.name
            prefs[Keys.VIDEO_CODEC] = next.videoCodec.name
            prefs[Keys.COLOR_SPACE] = next.colorSpace.name
            prefs[Keys.SHOW_GRID] = next.showGrid
            prefs[Keys.SHOW_LEVEL] = next.showLevel
            prefs[Keys.SHOW_HISTOGRAM] = next.showHistogram
            prefs[Keys.VOLUME_SHUTTER] = next.volumeButtonShutter
            prefs[Keys.WATERMARK] = next.watermarkEnabled
            prefs[Keys.HAPTIC] = next.hapticFeedback
            prefs[Keys.MIRROR_FRONT] = next.mirrorFrontCamera
            prefs[Keys.SAVE_RAW] = next.saveRawWhenSupported
            prefs[Keys.DARK_MODE] = next.darkMode
            prefs[Keys.LANGUAGE] = next.languageCode
        }
    }
}
