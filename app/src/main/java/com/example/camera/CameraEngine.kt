package com.example.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Display
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.data.AspectRatioOption
import com.example.data.CameraMode
import com.example.data.FlashMode
import com.example.data.HardwareCapabilities
import com.example.data.PhotoResolutionMode
import com.example.data.HistogramData
import com.example.data.MediaRepository
import com.example.data.VideoFrameRateOption
import com.example.data.VideoResolutionOption
import com.example.data.WhiteBalancePreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

class CameraEngine(
    private val context: Context,
    private val mediaRepository: MediaRepository
) : SensorEventListener {

    companion object {
        private const val TAG = "CameraEngine"
    }

    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val sensorManager: SensorManager? =
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val displayManager: DisplayManager? =
        context.getSystemService(DisplayManager::class.java)

    private var cameraProvider: ProcessCameraProvider? = null
    private var extensionsManager: ExtensionsManager? = null
    private var activeCamera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var activeRecording: Recording? = null
    private var lastHistogramMs = 0L

    private val _capabilities = MutableStateFlow(HardwareCapabilities())
    val capabilities: StateFlow<HardwareCapabilities> = _capabilities.asStateFlow()

    private val _zoomRatio = MutableStateFlow(1f)
    val zoomRatio: StateFlow<Float> = _zoomRatio.asStateFlow()

    private val _histogram = MutableStateFlow(HistogramData())
    val histogram: StateFlow<HistogramData> = _histogram.asStateFlow()

    private val _levelDegrees = MutableStateFlow(0f)
    val levelDegrees: StateFlow<Float> = _levelDegrees.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordingDurationSec = MutableStateFlow(0L)
    val recordingDurationSec: StateFlow<Long> = _recordingDurationSec.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private var isSensorListening = false

    fun startHorizonSensor() {
        if (isSensorListening) return
        val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sensorManager.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
        isSensorListening = true
    }

    fun stopHorizonSensor() {
        if (!isSensorListening) return
        sensorManager?.unregisterListener(this)
        isSensorListening = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        val rawX = event.values[0]
        val rawY = event.values[1]
        val rawZ = event.values[2]
        val mag = sqrt(rawX * rawX + rawY * rawY + rawZ * rawZ)
        if (mag < 1f) return
        // Ignore when phone is flat on a table
        if (kotlin.math.abs(rawZ) > mag * 0.88f) return

        val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        val (rx, ry) = when (rotation) {
            Surface.ROTATION_90 -> -rawY to rawX
            Surface.ROTATION_180 -> -rawX to -rawY
            Surface.ROTATION_270 -> rawY to -rawX
            else -> rawX to rawY
        }
        val angle = (atan2(rx.toDouble(), ry.toDouble()) * (180.0 / PI)).toFloat()
        val snapped = if (angle in -180f..180f) angle else 0f
        _levelDegrees.value = snapped
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun initProvider(onReady: () -> Unit, onError: (String) -> Unit) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                cameraProvider = future.get()
                val extFuture = ExtensionsManager.getInstanceAsync(context, cameraProvider!!)
                extFuture.addListener({
                    runCatching { extensionsManager = extFuture.get() }
                    onReady()
                }, ContextCompat.getMainExecutor(context))
            }.onFailure {
                Log.e(TAG, "Failed to initialize ProcessCameraProvider", it)
                onError(it.localizedMessage ?: "Camera unavailable")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int,
        mode: CameraMode,
        aspectRatioOption: AspectRatioOption,
        flashMode: FlashMode,
        videoResolution: VideoResolutionOption,
        videoFrameRate: VideoFrameRateOption,
        enableHistogram: Boolean,
        enableHdrExtension: Boolean,
        photoResolutionMode: PhotoResolutionMode = PhotoResolutionMode.MP_200,
        onBound: (HardwareCapabilities) -> Unit,
        onError: (String) -> Unit
    ) {
        val provider = cameraProvider ?: return
        runCatching {
            val baseSelector = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            // Use real CameraX Vendor Extensions when available for Night / Portrait / HDR
            val selector = resolveExtensionSelector(
                baseSelector = baseSelector,
                mode = mode,
                enableHdr = enableHdrExtension
            )

            val aspectInt = when (aspectRatioOption) {
                AspectRatioOption.RATIO_16_9 -> AspectRatio.RATIO_16_9
                else -> AspectRatio.RATIO_4_3
            }
            val targetAspectFloat = if (aspectInt == AspectRatio.RATIO_16_9) 16f / 9f else 4f / 3f

            val previewResolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(
                    AspectRatioStrategy(aspectInt, AspectRatioStrategy.FALLBACK_RULE_AUTO)
                )
                .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                .build()

            // Query true maximum native sensor JPEG size (supports 12.5MP, 50MP, 108MP & 200MP via High-Res / Max-Res maps!)
            val maxNativeJpegSize = findMaxNativeJpegSize(
                lensFacing = lensFacing,
                targetAspect = targetAspectFloat,
                maxPixelsCap = photoResolutionMode.maxMegapixels.toLong() * 1_000_000L,
                preferUltraHighRes = photoResolutionMode != PhotoResolutionMode.AUTO
            )
            val captureResolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(
                    AspectRatioStrategy(aspectInt, AspectRatioStrategy.FALLBACK_RULE_AUTO)
                )
                .setResolutionStrategy(
                    if (maxNativeJpegSize != null) {
                        ResolutionStrategy(
                            maxNativeJpegSize,
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                        )
                    } else {
                        ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY
                    }
                )
                .build()

            val preview = Preview.Builder()
                .setResolutionSelector(previewResolutionSelector)
                .build()
                .also { it.surfaceProvider = previewView.surfaceProvider }

            provider.unbindAll()

            if (mode.isVideo) {
                val recorderQuality = when (videoResolution) {
                    VideoResolutionOption.UHD_4K -> Quality.UHD
                    VideoResolutionOption.FHD_1080 -> Quality.FHD
                    VideoResolutionOption.HD_720 -> Quality.HD
                }
                val qualitySelector = QualitySelector.fromOrderedList(
                    listOf(recorderQuality, Quality.FHD, Quality.HD, Quality.SD)
                )
                val recorder = Recorder.Builder()
                    .setQualitySelector(qualitySelector)
                    .build()

                val videoBuilder = VideoCapture.Builder(recorder)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    videoBuilder.setVideoStabilizationEnabled(true)
                }
                // Apply target FPS via Camera2Interop when supported
                val fpsTarget = when (mode) {
                    CameraMode.SLOMO -> max(videoFrameRate.fps, 60)
                    CameraMode.TIMELAPSE -> 24
                    else -> videoFrameRate.fps
                }
                runCatching {
                    val cam2 = androidx.camera.camera2.interop.Camera2Interop.Extender(videoBuilder)
                    cam2.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                        Range(minOf(fpsTarget, 30), fpsTarget)
                    )
                }
                videoCapture = videoBuilder.build()
                imageCapture = null

                activeCamera = provider.bindToLifecycle(
                    lifecycleOwner,
                    baseSelector,
                    preview,
                    videoCapture
                )
            } else {
                val imgCapBuilder = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setJpegQuality(100)
                    .setResolutionSelector(captureResolutionSelector)
                    .setFlashMode(toCameraXFlash(flashMode))
                // Request highest-quality hardware ISP noise reduction, edge sharpness, aberration correction
                // & full unbinned sensor pixel mode (50MP–200MP) when hardware advertises ultra-high-res support.
                val hasUltraHighResCap = supportsUltraHighResCapability(lensFacing)
                runCatching {
                    val cam2Img = androidx.camera.camera2.interop.Camera2Interop.Extender(imgCapBuilder)
                    cam2Img.setCaptureRequestOption(
                        CaptureRequest.NOISE_REDUCTION_MODE,
                        CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
                    )
                    cam2Img.setCaptureRequestOption(
                        CaptureRequest.EDGE_MODE,
                        CaptureRequest.EDGE_MODE_HIGH_QUALITY
                    )
                    cam2Img.setCaptureRequestOption(
                        CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE,
                        CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        photoResolutionMode != PhotoResolutionMode.AUTO &&
                        hasUltraHighResCap
                    ) {
                        cam2Img.setCaptureRequestOption(
                            CaptureRequest.SENSOR_PIXEL_MODE,
                            CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION
                        )
                    }
                }
                imageCapture = imgCapBuilder.build()
                videoCapture = null

                val isExtensionActive = selector !== baseSelector
                val useCases = mutableListOf<androidx.camera.core.UseCase>(preview, imageCapture!!)
                if (enableHistogram && !isExtensionActive) {
                    val analysis = ImageAnalysis.Builder()
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .apply {
                            setAnalyzer(cameraExecutor) { proxy ->
                                analyzeHistogram(proxy)
                            }
                        }
                    imageAnalysis = analysis
                    useCases.add(analysis)
                } else {
                    imageAnalysis = null
                }

                activeCamera = if (isExtensionActive) {
                    runCatching {
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            *useCases.toTypedArray()
                        )
                    }.getOrElse { extErr ->
                        Log.w(TAG, "Extension bind failed for $mode, falling back to base camera", extErr)
                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            baseSelector,
                            preview,
                            imageCapture!!
                        )
                    }
                } else {
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        baseSelector,
                        *useCases.toTypedArray()
                    )
                }
            }

            val camera = activeCamera ?: return@runCatching
            runCatching {
                camera.cameraInfo.zoomState.observe(lifecycleOwner) { state ->
                    if (state != null) {
                        _zoomRatio.value = state.zoomRatio
                    }
                }
            }

            val caps = inspectCapabilities(camera, baseSelector)
            _capabilities.value = caps
            onBound(caps)
        }.onFailure { err ->
            Log.e(TAG, "bindCamera failed", err)
            onError(err.localizedMessage ?: "Failed to bind camera")
        }
    }

    private fun resolveExtensionSelector(
        baseSelector: CameraSelector,
        mode: CameraMode,
        enableHdr: Boolean
    ): CameraSelector {
        val ext = extensionsManager ?: return baseSelector
        val targetMode = when {
            mode == CameraMode.NIGHT -> ExtensionMode.NIGHT
            mode == CameraMode.PORTRAIT -> ExtensionMode.BOKEH
            enableHdr && mode == CameraMode.PHOTO -> ExtensionMode.HDR
            else -> return baseSelector
        }
        return runCatching {
            if (ext.isExtensionAvailable(baseSelector, targetMode)) {
                ext.getExtensionEnabledCameraSelector(baseSelector, targetMode)
            } else {
                baseSelector
            }
        }.getOrDefault(baseSelector)
    }

    /**
     * Collects ALL real hardware JPEG output sizes from standard, high-resolution, and Android 12+
     * maximum-resolution stream configuration maps (unlocking genuine 50 MP / 108 MP / 200 MP modes!).
     */
    private fun collectAllNativeJpegSizes(chars: CameraCharacteristics): List<Size> {
        val all = mutableListOf<Size>()
        chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)?.let { map ->
            map.getOutputSizes(android.graphics.ImageFormat.JPEG)?.let { all.addAll(it) }
            map.getHighResolutionOutputSizes(android.graphics.ImageFormat.JPEG)?.let { all.addAll(it) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION)?.let { maxMap ->
                maxMap.getOutputSizes(android.graphics.ImageFormat.JPEG)?.let { all.addAll(it) }
                maxMap.getHighResolutionOutputSizes(android.graphics.ImageFormat.JPEG)?.let { all.addAll(it) }
            }
        }
        return all.distinctBy { it.width to it.height }
    }

    private fun supportsUltraHighResCapability(lensFacing: Int): Boolean = runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
        val wantFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
            CameraCharacteristics.LENS_FACING_FRONT
        } else {
            CameraCharacteristics.LENS_FACING_BACK
        }
        val camId = cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == wantFacing
        } ?: return false
        val caps = cm.getCameraCharacteristics(camId)
            .get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: return false
        caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR)
    }.getOrDefault(false)

    /**
     * Queries hardware CameraCharacteristics across standard, high-res, and max-res JPEG maps
     * up to the user's selected ceiling (50 MP / 108 MP / 200 MP), auto-capping to the real sensor.
     */
    private fun findMaxNativeJpegSize(
        lensFacing: Int,
        targetAspect: Float,
        maxPixelsCap: Long = 210_000_000L,
        preferUltraHighRes: Boolean = true
    ): Size? = runCatching {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null
        val wantFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
            CameraCharacteristics.LENS_FACING_FRONT
        } else {
            CameraCharacteristics.LENS_FACING_BACK
        }
        val camId = cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == wantFacing
        } ?: return null
        val chars = cm.getCameraCharacteristics(camId)
        val jpegSizes = if (preferUltraHighRes) {
            collectAllNativeJpegSizes(chars)
        } else {
            chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(android.graphics.ImageFormat.JPEG)?.toList().orEmpty()
        }
        if (jpegSizes.isEmpty()) return null
        val matchingAspect = jpegSizes.filter { sz ->
            val longSide = max(sz.width, sz.height).toFloat()
            val shortSide = minOf(sz.width, sz.height).coerceAtLeast(1).toFloat()
            kotlin.math.abs((longSide / shortSide) - targetAspect) < 0.08f
        }
        val pool = matchingAspect.ifEmpty { jpegSizes }
        // Select largest real sensor output up to requested cap (50MP / 108MP / 200MP)
        pool.filter { it.width.toLong() * it.height.toLong() <= maxPixelsCap }
            .maxByOrNull { it.width.toLong() * it.height.toLong() }
            ?: pool.maxByOrNull { it.width.toLong() * it.height.toLong() }
    }.getOrNull()

    @OptIn(ExperimentalCamera2Interop::class)
    private fun inspectCapabilities(camera: Camera, baseSelector: CameraSelector): HardwareCapabilities {
        val zoom = camera.cameraInfo.zoomState.value
        val minZoom = zoom?.minZoomRatio ?: 1f
        val maxZoom = zoom?.maxZoomRatio ?: 8f
        val evRange = camera.cameraInfo.exposureState.exposureCompensationRange
        val evStep = camera.cameraInfo.exposureState.exposureCompensationStep.toFloat()

        val cam2Info = runCatching { Camera2CameraInfo.from(camera.cameraInfo) }.getOrNull()
        val cameraId = cam2Info?.cameraId ?: "0"
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        val chars = runCatching { cm?.getCameraCharacteristics(cameraId) }.getOrNull()

        val capabilitiesList = chars?.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
        val supportsManual = capabilitiesList.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
        val supportsRaw = capabilitiesList.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)

        val isoRange = chars?.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val expRange = chars?.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val minFocus = chars?.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
        val apertures = chars?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.toList()
            ?.takeIf { it.isNotEmpty() } ?: listOf(1.8f)

        val fpsRanges = chars?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) ?: emptyArray()
        val supports60 = fpsRanges.any { it.upper >= 60 }

        val stabModes = chars?.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: IntArray(0)
        val supportsStab = stabModes.any { it != CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF }

        val map = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val videoSizes = map?.getOutputSizes(android.media.MediaRecorder::class.java)?.toList() ?: emptyList()
        val supports4K = videoSizes.any { it.width >= 3840 || it.height >= 3840 }
        val allPhotoSizes = chars?.let { collectAllNativeJpegSizes(it) }.orEmpty()
        val maxPhoto: Size? = allPhotoSizes.maxByOrNull { it.width.toLong() * it.height.toLong() }
        val maxMp = maxPhoto?.let {
            ((it.width.toLong() * it.height.toLong()) / 1_000_000.0).roundToInt().coerceAtLeast(1)
        } ?: 12
        val hasHighResSensor = maxMp >= 48 || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            capabilitiesList.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR))
        val mpLabel = maxPhoto?.let {
            "${maxMp} MP (${it.width}×${it.height})"
        } ?: "12 MP"

        val ext = extensionsManager
        val hasHdr = ext?.let { runCatching { it.isExtensionAvailable(baseSelector, ExtensionMode.HDR) }.getOrDefault(false) } ?: false
        val hasNight = ext?.let { runCatching { it.isExtensionAvailable(baseSelector, ExtensionMode.NIGHT) }.getOrDefault(false) } ?: false
        val hasBokeh = ext?.let { runCatching { it.isExtensionAvailable(baseSelector, ExtensionMode.BOKEH) }.getOrDefault(false) } ?: false

        val supportedRes = buildList {
            if (supports4K) add(VideoResolutionOption.UHD_4K)
            add(VideoResolutionOption.FHD_1080)
            add(VideoResolutionOption.HD_720)
        }
        val supportedFps = buildList {
            add(VideoFrameRateOption.FPS_24)
            add(VideoFrameRateOption.FPS_30)
            if (supports60) add(VideoFrameRateOption.FPS_60)
        }

        return HardwareCapabilities(
            cameraId = cameraId,
            sensorName = if (camera.cameraInfo.lensFacing == CameraSelector.LENS_FACING_FRONT) "Front True Lens" else "Rear Main Camera",
            minZoom = minZoom,
            maxZoom = maxZoom,
            hasUltraWide = minZoom < 0.9f,
            hasTelephoto = maxZoom >= 4f,
            hasFlash = camera.cameraInfo.hasFlashUnit(),
            minIso = isoRange?.lower ?: 100,
            maxIso = isoRange?.upper ?: 3200,
            minExposureTimeNs = expRange?.lower ?: 250_000L,
            maxExposureTimeNs = expRange?.upper ?: 500_000_000L,
            minFocusDistance = minFocus,
            exposureCompMin = evRange.lower,
            exposureCompMax = evRange.upper,
            exposureCompStep = if (evStep > 0f) evStep else 1f / 3f,
            apertureValues = apertures,
            supportsManualSensor = supportsManual,
            supportsRawDng = supportsRaw,
            supports4K = supports4K,
            supports60Fps = supports60,
            supportsStabilization = supportsStab,
            supportsHdrExtension = hasHdr,
            supportsNightExtension = hasNight,
            supportsBokehExtension = hasBokeh,
            supportsAutoMacro = minFocus >= 8f,
            maxPhotoSizeLabel = mpLabel,
            maxPhotoMegapixels = maxMp,
            supportsHighResSensor = hasHighResSensor,
            supportedVideoResolutions = supportedRes,
            supportedFrameRates = supportedFps
        )
    }

    private fun toCameraXFlash(mode: FlashMode): Int = when (mode) {
        FlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
        FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
        FlashMode.ON -> ImageCapture.FLASH_MODE_ON
    }

    fun setFlashMode(mode: FlashMode) {
        imageCapture?.flashMode = toCameraXFlash(mode)
        if (_isRecording.value) {
            activeCamera?.cameraControl?.enableTorch(mode == FlashMode.ON)
        }
    }

    fun setZoomRatio(targetRatio: Float) {
        val state = activeCamera?.cameraInfo?.zoomState?.value ?: return
        val clamped = targetRatio.coerceIn(state.minZoomRatio, state.maxZoomRatio)
        activeCamera?.cameraControl?.setZoomRatio(clamped)
    }

    fun focusAt(previewView: PreviewView, x: Float, y: Float, lockFocus: Boolean = false) {
        val camera = activeCamera ?: return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val flags = FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
        val actionBuilder = FocusMeteringAction.Builder(point, flags)
        if (lockFocus) {
            actionBuilder.disableAutoCancel()
        } else {
            actionBuilder.setAutoCancelDuration(4, TimeUnit.SECONDS)
        }
        camera.cameraControl.startFocusAndMetering(actionBuilder.build())
    }

    fun setExposureCompensation(index: Int) {
        val camera = activeCamera ?: return
        val range = camera.cameraInfo.exposureState.exposureCompensationRange
        val clamped = index.coerceIn(range.lower, range.upper)
        camera.cameraControl.setExposureCompensationIndex(clamped)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun applyProControls(
        manualIso: Int?,
        manualShutterNs: Long?,
        manualFocusDistance: Float?,
        wbPreset: WhiteBalancePreset
    ) {
        val camera = activeCamera ?: return
        val cam2Control = runCatching { Camera2CameraControl.from(camera.cameraControl) }.getOrNull() ?: return
        val caps = _capabilities.value

        val optionsBuilder = CaptureRequestOptions.Builder()
            .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, wbPreset.camera2AwbMode)

        if (caps.supportsManualSensor && (manualIso != null || manualShutterNs != null)) {
            optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            val iso = (manualIso ?: caps.minIso.coerceAtLeast(100)).coerceIn(caps.minIso, caps.maxIso)
            val exp = (manualShutterNs ?: 10_526_000L).coerceIn(caps.minExposureTimeNs, caps.maxExposureTimeNs)
            optionsBuilder.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, iso)
            optionsBuilder.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, exp)
        } else {
            optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
        }

        if (caps.minFocusDistance > 0f && manualFocusDistance != null) {
            optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            optionsBuilder.setCaptureRequestOption(
                CaptureRequest.LENS_FOCUS_DISTANCE,
                manualFocusDistance.coerceIn(0f, caps.minFocusDistance)
            )
        } else {
            optionsBuilder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AF_MODE,
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            )
        }

        runCatching {
            cam2Control.setCaptureRequestOptions(optionsBuilder.build())
        }.onFailure {
            Log.w(TAG, "Unable to apply Camera2 manual options", it)
        }
    }

    fun takePhoto(
        mirrorFront: Boolean,
        isFront: Boolean,
        onSuccess: (Uri) -> Unit,
        onError: (String) -> Unit
    ) {
        val capture = imageCapture ?: run {
            onError("Photo capture unavailable in this mode")
            return
        }
        val contentValues = mediaRepository.newImageContentValues()
        val metadata = ImageCapture.Metadata().apply {
            isReversedHorizontal = isFront && mirrorFront
        }
        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            contentValues
        ).setMetadata(metadata).build()

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    val uri = outputFileResults.savedUri
                    if (uri != null) {
                        onSuccess(uri)
                    } else {
                        onError("Photo saved without URI")
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e(TAG, "Photo capture failed", exception)
                    onError(exception.localizedMessage ?: "Capture failed")
                }
            }
        )
    }

    @SuppressLint("MissingPermission")
    fun toggleVideoRecording(
        onSaved: (Uri) -> Unit,
        onError: (String) -> Unit
    ) {
        val current = activeRecording
        if (current != null) {
            current.stop()
            activeRecording = null
            activeCamera?.cameraControl?.enableTorch(false)
            return
        }
        val capture = videoCapture ?: run {
            onError("Video capture unavailable")
            return
        }
        val contentValues = mediaRepository.newVideoContentValues()
        val outputOptions = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(contentValues).build()

        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        var pending = capture.output.prepareRecording(context, outputOptions)
        if (hasAudioPermission) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    _isRecording.value = true
                    _recordingDurationSec.value = 0L
                }
                is VideoRecordEvent.Status -> {
                    _recordingDurationSec.value = event.recordingStats.recordedDurationNanos / 1_000_000_000L
                    val amp = event.recordingStats.audioStats.audioAmplitude
                    // Normalize dB amplitude to 0..1 bar meter
                    val normalized = ((amp + 55.0) / 55.0).toFloat().coerceIn(0f, 1f)
                    _audioLevel.value = if (amp <= 0.0 && amp >= -0.001) 0.08f else normalized
                }
                is VideoRecordEvent.Finalize -> {
                    _isRecording.value = false
                    _recordingDurationSec.value = 0L
                    _audioLevel.value = 0f
                    activeRecording = null
                    if (!event.hasError()) {
                        event.outputResults.outputUri.takeIf { it != Uri.EMPTY }?.let(onSaved)
                    } else {
                        Log.e(TAG, "Video recording finalize error: ${event.error}")
                        onError("Video recording failed (${event.error})")
                    }
                }
            }
        }
    }

    private fun analyzeHistogram(image: ImageProxy) {
        try {
            val now = System.currentTimeMillis()
            if (now - lastHistogramMs < 260L) return
            lastHistogramMs = now

            val yPlane = image.planes.getOrNull(0) ?: return
            val uPlane = image.planes.getOrNull(1)
            val vPlane = image.planes.getOrNull(2)

            val yBuf = yPlane.buffer
            val yRowStride = yPlane.rowStride
            val width = image.width
            val height = image.height

            val bins = 32
            val rBins = FloatArray(bins)
            val gBins = FloatArray(bins)
            val bBins = FloatArray(bins)
            val lBins = FloatArray(bins)

            val step = max(6, minOf(width, height) / 28)
            var count = 0
            val uBuf = uPlane?.buffer
            val vBuf = vPlane?.buffer
            val uvRowStride = uPlane?.rowStride ?: 0
            val uvPixelStride = uPlane?.pixelStride ?: 1

            for (row in 0 until height step step) {
                for (col in 0 until width step step) {
                    val yIdx = row * yRowStride + col
                    if (yIdx >= yBuf.limit()) continue
                    val y = yBuf.get(yIdx).toInt() and 0xFF

                    val uvIdx = (row / 2) * uvRowStride + (col / 2) * uvPixelStride
                    val u = if (uBuf != null && uvIdx < uBuf.limit()) (uBuf.get(uvIdx).toInt() and 0xFF) - 128 else 0
                    val v = if (vBuf != null && uvIdx < vBuf.limit()) (vBuf.get(uvIdx).toInt() and 0xFF) - 128 else 0

                    val r = (y + 1.402f * v).toInt().coerceIn(0, 255)
                    val g = (y - 0.344f * u - 0.714f * v).toInt().coerceIn(0, 255)
                    val b = (y + 1.772f * u).toInt().coerceIn(0, 255)

                    rBins[(r * bins) / 256] += 1f
                    gBins[(g * bins) / 256] += 1f
                    bBins[(b * bins) / 256] += 1f
                    lBins[(y * bins) / 256] += 1f
                    count++
                }
            }
            if (count > 0) {
                val maxVal = max(
                    max(rBins.maxOrNull() ?: 1f, gBins.maxOrNull() ?: 1f),
                    max(bBins.maxOrNull() ?: 1f, lBins.maxOrNull() ?: 1f)
                ).coerceAtLeast(1f)
                for (i in 0 until bins) {
                    rBins[i] = (rBins[i] / maxVal).coerceIn(0f, 1f)
                    gBins[i] = (gBins[i] / maxVal).coerceIn(0f, 1f)
                    bBins[i] = (bBins[i] / maxVal).coerceIn(0f, 1f)
                    lBins[i] = (lBins[i] / maxVal).coerceIn(0f, 1f)
                }
                _histogram.value = HistogramData(rBins, gBins, bBins, lBins)
            }
        } catch (_: Throwable) {
            // Safely drop malformed frame
        } finally {
            image.close()
        }
    }

    fun release() {
        stopHorizonSensor()
        activeRecording?.stop()
        activeRecording = null
        runCatching { cameraProvider?.unbindAll() }
        cameraExecutor.shutdown()
    }
}
