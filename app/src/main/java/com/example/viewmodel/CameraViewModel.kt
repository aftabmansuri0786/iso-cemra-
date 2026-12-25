package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.camera.CameraEngine
import com.example.data.ActiveProControl
import com.example.data.AppScreen
import com.example.data.AspectRatioOption
import com.example.data.AutoEnhanceLevel
import com.example.data.CameraMode
import com.example.data.CameraSettings
import com.example.data.ColorSpaceOption
import com.example.data.EditAdjustments
import com.example.data.FlashMode
import com.example.data.HardwareCapabilities
import com.example.data.HistogramData
import com.example.data.LmcXmlParser
import com.example.data.LmcXmlPreset
import com.example.data.MediaItem
import com.example.data.MediaRepository
import com.example.data.PhotoStyle
import com.example.data.PortraitApertureSteps
import com.example.data.PortraitLightingMode
import com.example.data.SettingsStore
import com.example.data.ShutterSpeedStepsNs
import com.example.data.StorageInfo
import com.example.data.TimerOption
import com.example.data.VideoCodecOption
import com.example.data.VideoFrameRateOption
import com.example.data.VideoResolutionOption
import com.example.data.WhiteBalancePreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FocusPointState(
    val x: Float,
    val y: Float,
    val isLocked: Boolean = false,
    val id: Long = System.currentTimeMillis()
)

data class CameraUiState(
    val screen: AppScreen = AppScreen.CAMERA,
    val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    val mode: CameraMode = CameraMode.PHOTO,
    val flashMode: FlashMode = FlashMode.OFF,
    val timerOption: TimerOption = TimerOption.OFF,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val selectedStyle: PhotoStyle = PhotoStyle.STANDARD,
    val activeProControl: ActiveProControl = ActiveProControl.NONE,
    val showQuickControlsOverlay: Boolean = false,
    val showVideoSpecSheet: Boolean = false,
    val isHdrEnabled: Boolean = true,
    val isProModeActive: Boolean = false,
    // Portrait Mode & Optical Blur Lens Suite (Lighting + f/1.4..f/16 Depth Blur + Skin Cleanup)
    val lensBlurEnabled: Boolean = false,
    val portraitLighting: PortraitLightingMode = PortraitLightingMode.NATURAL,
    val portraitApertureFStop: Float = 2.0f,
    val isEnhancingPhoto: Boolean = false,
    val lastFocusNormX: Float = 0.5f,
    val lastFocusNormY: Float = 0.42f,
    // Manual Pro parameters (null = Auto)
    val manualIso: Int? = null,
    val manualShutterNs: Long? = null,
    val manualFocusNormalized: Float? = null, // 0f = near, 1f = infinity
    val wbPreset: WhiteBalancePreset = WhiteBalancePreset.AUTO,
    val exposureCompIndex: Int = 0,
    val selectedApertureIndex: Int = 0,
    // Transient capture feedback
    val countdownRemaining: Int = 0,
    val shutterFlashTrigger: Long = 0L,
    val focusPoint: FocusPointState? = null,
    val statusBanner: String? = null,
    val isCameraReady: Boolean = false,
    // Gallery / Viewer / Editor
    val mediaItems: List<MediaItem> = emptyList(),
    val selectedMediaUri: Uri? = null,
    val selectedExif: List<Pair<String, String>> = emptyList(),
    val editAdjustments: EditAdjustments = EditAdjustments(),
    val isSavingEdit: Boolean = false,
    // Storage & Settings
    val storageInfo: StorageInfo = StorageInfo(),
    val settings: CameraSettings = CameraSettings(),
    val capabilities: HardwareCapabilities = HardwareCapabilities(),
    // LMC / GCam XML Config Presets
    val lmcPresets: List<LmcXmlPreset> = emptyList(),
    val activeLmcPresetId: String? = null
) {
    val activeLmcPreset: LmcXmlPreset?
        get() = activeLmcPresetId?.let { id -> lmcPresets.firstOrNull { it.id == id } }
}

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsStore = SettingsStore(application)
    val mediaRepository = MediaRepository(application)
    val cameraEngine = CameraEngine(application, mediaRepository)

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    val zoomRatio: StateFlow<Float> = cameraEngine.zoomRatio
    val histogram: StateFlow<HistogramData> = cameraEngine.histogram
    val levelDegrees: StateFlow<Float> = cameraEngine.levelDegrees
    val isRecording: StateFlow<Boolean> = cameraEngine.isRecording
    val recordingDurationSec: StateFlow<Long> = cameraEngine.recordingDurationSec
    val audioLevel: StateFlow<Float> = cameraEngine.audioLevel

    private var timerJob: Job? = null
    private var bannerJob: Job? = null
    private var focusClearJob: Job? = null

    init {
        viewModelScope.launch {
            settingsStore.settingsFlow.collect { saved ->
                _uiState.update { state ->
                    state.copy(
                        settings = saved,
                        storageInfo = mediaRepository.getStorageInfo(saved.videoResolution, saved.videoFrameRate)
                    )
                }
            }
        }
        viewModelScope.launch {
            cameraEngine.capabilities.collect { caps ->
                _uiState.update { it.copy(capabilities = caps) }
            }
        }
        viewModelScope.launch {
            settingsStore.lmcPresetsFlow.collect { presets ->
                _uiState.update { it.copy(lmcPresets = presets) }
            }
        }
        viewModelScope.launch {
            settingsStore.activeLmcPresetIdFlow.collect { id ->
                _uiState.update { it.copy(activeLmcPresetId = id) }
            }
        }
        refreshMedia()
    }

    fun initCamera(onReady: () -> Unit) {
        cameraEngine.initProvider(
            onReady = {
                _uiState.update { it.copy(isCameraReady = true) }
                onReady()
            },
            onError = { msg -> showBanner(msg) }
        )
    }

    fun bindCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        val state = _uiState.value
        cameraEngine.bindCamera(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            lensFacing = state.lensFacing,
            mode = state.mode,
            aspectRatioOption = state.aspectRatio,
            flashMode = state.flashMode,
            videoResolution = state.settings.videoResolution,
            videoFrameRate = state.settings.videoFrameRate,
            enableHistogram = state.settings.showHistogram,
            enableHdrExtension = state.isHdrEnabled,
            photoResolutionMode = state.settings.photoResolutionMode,
            onBound = { caps ->
                _uiState.update { it.copy(capabilities = caps) }
                syncProControlsToCamera()
            },
            onError = { msg -> showBanner(msg) }
        )
    }

    fun startHorizonSensor() = cameraEngine.startHorizonSensor()
    fun stopHorizonSensor() = cameraEngine.stopHorizonSensor()

    fun navigateTo(screen: AppScreen) {
        if (screen == AppScreen.GALLERY) refreshMedia()
        _uiState.update {
            it.copy(
                screen = screen,
                showQuickControlsOverlay = false,
                showVideoSpecSheet = false
            )
        }
    }

    fun navigateBack() {
        _uiState.update { state ->
            when (state.screen) {
                AppScreen.EDITOR -> state.copy(screen = AppScreen.VIEWER, editAdjustments = EditAdjustments())
                AppScreen.VIEWER -> state.copy(screen = AppScreen.GALLERY)
                AppScreen.GALLERY, AppScreen.SETTINGS -> state.copy(screen = AppScreen.CAMERA)
                AppScreen.CAMERA -> state
            }
        }
    }

    fun refreshMedia() {
        viewModelScope.launch {
            val items = mediaRepository.loadCapturedMedia()
            _uiState.update { state ->
                state.copy(
                    mediaItems = items,
                    storageInfo = mediaRepository.getStorageInfo(
                        state.settings.videoResolution,
                        state.settings.videoFrameRate
                    )
                )
            }
        }
    }

    fun selectMode(mode: CameraMode) {
        if (cameraEngine.isRecording.value) return
        performHaptic()
        _uiState.update {
            it.copy(
                mode = mode,
                isProModeActive = mode == CameraMode.PRO,
                activeProControl = if (mode == CameraMode.PRO) ActiveProControl.WHITE_BALANCE else ActiveProControl.NONE,
                showVideoSpecSheet = false
            )
        }
        if (mode == CameraMode.MACRO && !_uiState.value.capabilities.supportsAutoMacro) {
            showBanner("Macro focus uses closest hardware focus distance")
        } else if (mode == CameraMode.PANO) {
            showBanner("Pan slowly horizontally while capturing frames")
        }
    }

    fun toggleLensFacing() {
        if (cameraEngine.isRecording.value) return
        performHaptic()
        _uiState.update {
            val next = if (it.lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            it.copy(lensFacing = next, activeProControl = ActiveProControl.NONE)
        }
    }

    fun cycleFlash() {
        performHaptic()
        _uiState.update {
            val next = when (it.flashMode) {
                FlashMode.OFF -> FlashMode.AUTO
                FlashMode.AUTO -> FlashMode.ON
                FlashMode.ON -> FlashMode.OFF
            }
            cameraEngine.setFlashMode(next)
            it.copy(flashMode = next)
        }
    }

    fun cycleTimer() {
        performHaptic()
        _uiState.update {
            val opts = TimerOption.entries
            val next = opts[(opts.indexOf(it.timerOption) + 1) % opts.size]
            it.copy(timerOption = next)
        }
    }

    fun cycleAspectRatio() {
        performHaptic()
        _uiState.update {
            val opts = AspectRatioOption.entries
            val next = opts[(opts.indexOf(it.aspectRatio) + 1) % opts.size]
            it.copy(aspectRatio = next)
        }
    }

    fun toggleHdr() {
        performHaptic()
        _uiState.update {
            val next = !it.isHdrEnabled
            showBanner(if (next) "HDR Enhanced" else "HDR Off")
            it.copy(isHdrEnabled = next)
        }
    }

    fun toggleAutoEnhance() {
        performHaptic()
        val current = _uiState.value.settings.autoEnhanceLevel
        val next = when (current) {
            AutoEnhanceLevel.OFF -> AutoEnhanceLevel.CLEAN_HD
            AutoEnhanceLevel.CLEAN_HD -> AutoEnhanceLevel.ULTRA
            AutoEnhanceLevel.ULTRA -> AutoEnhanceLevel.OFF
        }
        updateSettings {
            it.copy(
                autoEnhanceEnabled = next != AutoEnhanceLevel.OFF,
                autoEnhanceLevel = next
            )
        }
        val msg = when (next) {
            AutoEnhanceLevel.OFF -> "Auto Enhance Off"
            AutoEnhanceLevel.CLEAN_HD -> "✨ Auto Enhance · Clean HD"
            AutoEnhanceLevel.ULTRA -> "⚡ Auto AI Enhance · Ultra Clean"
        }
        showBanner(msg)
    }

    fun setAutoEnhanceLevel(level: AutoEnhanceLevel) {
        performHaptic()
        updateSettings {
            it.copy(
                autoEnhanceEnabled = level != AutoEnhanceLevel.OFF,
                autoEnhanceLevel = level
            )
        }
    }

    fun selectPortraitLighting(mode: PortraitLightingMode) {
        performHaptic()
        _uiState.update { it.copy(portraitLighting = mode) }
        showBanner("Portrait · ${mode.displayName}")
    }

    fun setPortraitAperture(fStop: Float) {
        performHaptic()
        val clamped = PortraitApertureSteps.minByOrNull { kotlin.math.abs(it - fStop) } ?: 2.0f
        _uiState.update {
            it.copy(
                portraitApertureFStop = clamped,
                lensBlurEnabled = clamped < 15.5f
            )
        }
    }

    fun toggleLensBlur() {
        performHaptic()
        _uiState.update { state ->
            val next = !state.lensBlurEnabled
            val nextF = if (next && state.portraitApertureFStop >= 15.5f) 2.0f else state.portraitApertureFStop
            showBanner(
                if (next) String.format(java.util.Locale.US, "Blur Lens ON · ƒ/%.1f", nextF)
                else "Blur Lens Off"
            )
            state.copy(lensBlurEnabled = next, portraitApertureFStop = nextF)
        }
    }

    fun setPortraitRetouchStrength(strength: Float) {
        updateSettings { it.copy(portraitRetouchStrength = strength.coerceIn(0f, 1f)) }
    }

    fun toggleQuickControlsOverlay() {
        performHaptic()
        _uiState.update {
            it.copy(
                showQuickControlsOverlay = !it.showQuickControlsOverlay,
                showVideoSpecSheet = false
            )
        }
    }

    fun toggleVideoSpecSheet() {
        performHaptic()
        _uiState.update {
            it.copy(
                showVideoSpecSheet = !it.showVideoSpecSheet,
                showQuickControlsOverlay = false
            )
        }
    }

    fun selectProControl(control: ActiveProControl) {
        performHaptic()
        _uiState.update {
            val next = if (it.activeProControl == control) ActiveProControl.NONE else control
            it.copy(
                activeProControl = next,
                isProModeActive = next != ActiveProControl.NONE || it.mode == CameraMode.PRO,
                showQuickControlsOverlay = false
            )
        }
    }

    fun setZoomPreset(ratio: Float) {
        performHaptic()
        cameraEngine.setZoomRatio(ratio)
    }

    fun onTapToFocus(previewView: PreviewView, x: Float, y: Float, lock: Boolean = false) {
        cameraEngine.focusAt(previewView, x, y, lockFocus = lock)
        val normX = if (previewView.width > 0) (x / previewView.width).coerceIn(0.15f, 0.85f) else 0.5f
        val normY = if (previewView.height > 0) (y / previewView.height).coerceIn(0.15f, 0.78f) else 0.42f
        _uiState.update {
            it.copy(
                focusPoint = FocusPointState(x, y, isLocked = lock),
                lastFocusNormX = normX,
                lastFocusNormY = normY
            )
        }
        focusClearJob?.cancel()
        if (!lock) {
            focusClearJob = viewModelScope.launch {
                delay(3200L)
                _uiState.update { it.copy(focusPoint = null) }
            }
        }
        if (lock) {
            performHaptic()
            showBanner("AE/AF LOCK")
        }
    }

    fun setWhiteBalance(preset: WhiteBalancePreset) {
        performHaptic()
        _uiState.update { it.copy(wbPreset = preset) }
        syncProControlsToCamera()
    }

    fun setManualIso(iso: Int?) {
        _uiState.update { it.copy(manualIso = iso) }
        syncProControlsToCamera()
    }

    fun setManualShutter(exposureNs: Long?) {
        _uiState.update { it.copy(manualShutterNs = exposureNs) }
        syncProControlsToCamera()
    }

    fun setManualFocus(normalized: Float?) {
        _uiState.update { it.copy(manualFocusNormalized = normalized) }
        syncProControlsToCamera()
    }

    fun setExposureComp(index: Int) {
        val caps = _uiState.value.capabilities
        val clamped = index.coerceIn(caps.exposureCompMin, caps.exposureCompMax)
        _uiState.update { it.copy(exposureCompIndex = clamped) }
        cameraEngine.setExposureCompensation(clamped)
    }

    fun selectApertureIndex(idx: Int) {
        performHaptic()
        _uiState.update { it.copy(selectedApertureIndex = idx) }
    }

    fun selectPhotoStyle(style: PhotoStyle) {
        performHaptic()
        _uiState.update { it.copy(selectedStyle = style) }
    }

    fun importLmcXml(uri: Uri) {
        viewModelScope.launch {
            val result = LmcXmlParser.parseFromUri(getApplication(), uri)
            result.onSuccess { preset ->
                val updatedList = (_uiState.value.lmcPresets.filterNot {
                    it.sourceFilename.equals(preset.sourceFilename, ignoreCase = true)
                } + preset).sortedByDescending { it.importedAtMs }

                settingsStore.saveLmcPresets(updatedList, preset.id)
                _uiState.update {
                    it.copy(
                        lmcPresets = updatedList,
                        activeLmcPresetId = preset.id,
                        wbPreset = preset.wbPreset ?: it.wbPreset,
                        exposureCompIndex = preset.exposureCompIndex ?: it.exposureCompIndex,
                        isHdrEnabled = preset.preferHdr ?: it.isHdrEnabled
                    )
                }
                preset.exposureCompIndex?.let { cameraEngine.setExposureCompensation(it) }
                preset.showGrid?.let { g -> updateSettings { it.copy(showGrid = g) } }
                syncProControlsToCamera()
                performHaptic()
                if (preset.hasVisualChange) {
                    val topSummary = preset.mappedSummary.take(2).joinToString(" · ")
                    showBanner("XML Applied · ${preset.name} ($topSummary)")
                } else {
                    showBanner("XML Loaded (${preset.mappedKeysCount}/${preset.totalKeysCount}) · Mostly hardware-only keys")
                }
            }.onFailure { err ->
                showBanner("XML Import Error: ${err.localizedMessage ?: "Invalid XML"}")
            }
        }
    }

    fun selectLmcPreset(presetId: String?) {
        performHaptic()
        val preset = presetId?.let { id -> _uiState.value.lmcPresets.firstOrNull { it.id == id } }
        viewModelScope.launch {
            settingsStore.saveLmcPresets(_uiState.value.lmcPresets, preset?.id)
        }
        _uiState.update {
            it.copy(
                activeLmcPresetId = preset?.id,
                wbPreset = preset?.wbPreset ?: it.wbPreset,
                exposureCompIndex = preset?.exposureCompIndex ?: it.exposureCompIndex,
                isHdrEnabled = preset?.preferHdr ?: it.isHdrEnabled
            )
        }
        preset?.exposureCompIndex?.let { cameraEngine.setExposureCompensation(it) }
        syncProControlsToCamera()
        showBanner(if (preset != null) "LMC Preset · ${preset.name}" else "LMC Preset Off")
    }

    fun deleteLmcPreset(presetId: String) {
        performHaptic()
        val remaining = _uiState.value.lmcPresets.filterNot { it.id == presetId }
        val nextActive = if (_uiState.value.activeLmcPresetId == presetId) null else _uiState.value.activeLmcPresetId
        viewModelScope.launch {
            settingsStore.saveLmcPresets(remaining, nextActive)
        }
        _uiState.update { it.copy(lmcPresets = remaining, activeLmcPresetId = nextActive) }
        showBanner("Preset removed")
    }

    fun resetActiveProControl() {
        performHaptic()
        val active = _uiState.value.activeProControl
        _uiState.update {
            when (active) {
                ActiveProControl.WHITE_BALANCE -> it.copy(wbPreset = WhiteBalancePreset.AUTO)
                ActiveProControl.ISO -> it.copy(manualIso = null)
                ActiveProControl.SHUTTER -> it.copy(manualShutterNs = null)
                ActiveProControl.FOCUS -> it.copy(manualFocusNormalized = null)
                ActiveProControl.EXPOSURE -> {
                    cameraEngine.setExposureCompensation(0)
                    it.copy(exposureCompIndex = 0)
                }
                ActiveProControl.STYLE -> it.copy(selectedStyle = PhotoStyle.STANDARD)
                ActiveProControl.APERTURE -> it.copy(
                    selectedApertureIndex = 0,
                    lensBlurEnabled = false,
                    portraitApertureFStop = 16.0f
                )
                ActiveProControl.NONE -> it
            }
        }
        syncProControlsToCamera()
    }

    private fun syncProControlsToCamera() {
        val state = _uiState.value
        val caps = state.capabilities
        val focusDist = state.manualFocusNormalized?.let { norm ->
            // 0 = closest macro, 1 = infinity (0 diopters)
            (1f - norm.coerceIn(0f, 1f)) * caps.minFocusDistance
        }
        cameraEngine.applyProControls(
            manualIso = state.manualIso,
            manualShutterNs = state.manualShutterNs,
            manualFocusDistance = focusDist,
            wbPreset = state.wbPreset
        )
    }

    fun onShutterPressed() {
        val state = _uiState.value
        if (state.mode.isVideo) {
            performHaptic()
            cameraEngine.toggleVideoRecording(
                onSaved = {
                    performHaptic()
                    showBanner("Video saved to CameraPro")
                    refreshMedia()
                },
                onError = { msg -> showBanner(msg) }
            )
            return
        }

        // Cancel active countdown if tapped again
        if (timerJob?.isActive == true) {
            timerJob?.cancel()
            _uiState.update { it.copy(countdownRemaining = 0) }
            return
        }

        val delaySec = state.timerOption.seconds
        if (delaySec > 0) {
            timerJob = viewModelScope.launch {
                for (sec in delaySec downTo 1) {
                    _uiState.update { it.copy(countdownRemaining = sec) }
                    performHaptic()
                    delay(1000L)
                }
                _uiState.update { it.copy(countdownRemaining = 0) }
                capturePhotoNow()
            }
        } else {
            capturePhotoNow()
        }
    }

    private fun capturePhotoNow() {
        val state = _uiState.value
        performHaptic()
        _uiState.update { it.copy(shutterFlashTrigger = System.currentTimeMillis()) }
        cameraEngine.takePhoto(
            mirrorFront = state.settings.mirrorFrontCamera,
            isFront = state.lensFacing == CameraSelector.LENS_FACING_FRONT,
            onSuccess = { uri ->
                val isPortrait = state.mode == CameraMode.PORTRAIT
                val applyBlur = isPortrait || (state.lensBlurEnabled && state.portraitApertureFStop < 15.5f)
                val enhanceLevel = if (state.settings.autoEnhanceEnabled) {
                    state.settings.autoEnhanceLevel
                } else {
                    AutoEnhanceLevel.OFF
                }
                val autoEnh = enhanceLevel != AutoEnhanceLevel.OFF
                val shouldProcess = autoEnh || applyBlur ||
                    state.selectedStyle != PhotoStyle.STANDARD ||
                    state.settings.watermarkEnabled ||
                    state.activeLmcPreset != null

                if (shouldProcess) {
                    _uiState.update { it.copy(isEnhancingPhoto = true) }
                }
                viewModelScope.launch {
                    mediaRepository.applyPostCaptureEffects(
                        uri = uri,
                        style = state.selectedStyle,
                        watermark = state.settings.watermarkEnabled,
                        lmcPreset = state.activeLmcPreset,
                        autoEnhance = autoEnh,
                        enhanceLevel = enhanceLevel,
                        isPortrait = isPortrait,
                        applyBlurLens = applyBlur,
                        portraitLighting = state.portraitLighting,
                        portraitApertureFStop = state.portraitApertureFStop,
                        portraitRetouchStrength = state.settings.portraitRetouchStrength,
                        focusNormalizedX = state.lastFocusNormX,
                        focusNormalizedY = state.lastFocusNormY
                    )
                    _uiState.update { it.copy(isEnhancingPhoto = false) }
                    refreshMedia()
                    val activeXml = state.activeLmcPreset
                    val fLabel = String.format(java.util.Locale.US, "ƒ/%.1f", state.portraitApertureFStop)
                    val msg = buildString {
                        when {
                            isPortrait && autoEnh -> append("✨ ${enhanceLevel.shortLabel} Portrait · ${state.portraitLighting.displayName}")
                            isPortrait -> append("Portrait $fLabel · ${state.portraitLighting.displayName}")
                            applyBlur && autoEnh -> append("✨ ${enhanceLevel.shortLabel} · Blur Lens $fLabel")
                            applyBlur -> append("Blur Lens Saved · $fLabel")
                            autoEnh -> append("✨ ${enhanceLevel.displayName} Saved")
                            activeXml != null -> append("Captured · ${activeXml.name}")
                            state.selectedStyle != PhotoStyle.STANDARD -> append("Captured · ${state.selectedStyle.displayName}")
                        }
                        if (activeXml != null && (isPortrait || applyBlur || autoEnh)) {
                            append(" · ${activeXml.name}")
                        }
                    }
                    if (msg.isNotBlank()) showBanner(msg)
                }
            },
            onError = { msg -> showBanner(msg) }
        )
    }

    fun openMediaViewer(uri: Uri) {
        _uiState.update { it.copy(selectedMediaUri = uri, screen = AppScreen.VIEWER, selectedExif = emptyList()) }
        viewModelScope.launch {
            val exif = mediaRepository.readExifSummary(uri)
            _uiState.update { it.copy(selectedExif = exif) }
        }
    }

    fun deleteMedia(uri: Uri) {
        viewModelScope.launch {
            val ok = mediaRepository.deleteMedia(uri)
            if (ok) {
                refreshMedia()
                showBanner("Deleted")
                if (_uiState.value.selectedMediaUri == uri) {
                    _uiState.update { it.copy(selectedMediaUri = null, screen = AppScreen.GALLERY) }
                }
            } else {
                showBanner("Unable to delete item")
            }
        }
    }

    fun openEditor(uri: Uri) {
        _uiState.update {
            it.copy(
                selectedMediaUri = uri,
                editAdjustments = EditAdjustments(),
                screen = AppScreen.EDITOR
            )
        }
    }

    fun updateEditAdjustments(transform: (EditAdjustments) -> EditAdjustments) {
        _uiState.update { it.copy(editAdjustments = transform(it.editAdjustments)) }
    }

    fun saveEditedPhoto(applyAutoEnhance: Boolean = false) {
        val uri = _uiState.value.selectedMediaUri ?: return
        val adj = _uiState.value.editAdjustments
        val level = _uiState.value.settings.autoEnhanceLevel.takeIf { it != AutoEnhanceLevel.OFF }
            ?: AutoEnhanceLevel.CLEAN_HD
        _uiState.update { it.copy(isSavingEdit = true) }
        viewModelScope.launch {
            val saved = mediaRepository.saveEditedCopy(
                sourceUri = uri,
                adjustments = adj,
                applyAutoEnhance = applyAutoEnhance,
                enhanceLevel = level
            )
            _uiState.update { it.copy(isSavingEdit = false) }
            if (saved != null) {
                refreshMedia()
                _uiState.update { it.copy(selectedMediaUri = saved, screen = AppScreen.VIEWER, editAdjustments = EditAdjustments()) }
                showBanner(if (applyAutoEnhance) "✨ ${level.displayName} copy saved (HQ)" else "Edited copy saved in original quality")
            } else {
                showBanner("Failed to save edited copy")
            }
        }
    }

    fun updateSettings(transform: (CameraSettings) -> CameraSettings) {
        viewModelScope.launch {
            settingsStore.update(transform)
        }
    }

    fun setVideoResolution(res: VideoResolutionOption) = updateSettings { it.copy(videoResolution = res) }
    fun setVideoFps(fps: VideoFrameRateOption) = updateSettings { it.copy(videoFrameRate = fps) }
    fun setVideoCodec(codec: VideoCodecOption) = updateSettings { it.copy(videoCodec = codec) }
    fun setColorSpace(cs: ColorSpaceOption) = updateSettings { it.copy(colorSpace = cs) }

    fun currentShutterLabel(): String {
        val ns = _uiState.value.manualShutterNs ?: return "1/95"
        return ShutterSpeedStepsNs.minByOrNull { kotlin.math.abs(it.second - ns) }?.first ?: "1/60"
    }

    fun currentEvLabel(): String {
        val state = _uiState.value
        val ev = state.exposureCompIndex * state.capabilities.exposureCompStep
        return String.format(java.util.Locale.US, "%+.1f", ev)
    }

    fun showBanner(message: String) {
        bannerJob?.cancel()
        _uiState.update { it.copy(statusBanner = message) }
        bannerJob = viewModelScope.launch {
            delay(2200L)
            _uiState.update { it.copy(statusBanner = null) }
        }
    }

    private fun performHaptic() {
        if (!_uiState.value.settings.hapticFeedback) return
        val ctx = getApplication<Application>()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                )
            } else {
                @Suppress("DEPRECATION")
                val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        cameraEngine.release()
    }
}
