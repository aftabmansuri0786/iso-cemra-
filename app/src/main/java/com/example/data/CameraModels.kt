package com.example.data

import android.net.Uri
import android.graphics.ColorMatrix
import androidx.annotation.StringRes
import com.example.R

enum class AppScreen {
    CAMERA,
    GALLERY,
    VIEWER,
    EDITOR,
    SETTINGS
}

enum class CameraMode(
    val shortLabel: String,
    @StringRes val labelRes: Int,
    val isVideo: Boolean = false
) {
    CINEMATIC("CINEMATIC", R.string.mode_cinematic, isVideo = true),
    SLOMO("SLO-MO", R.string.mode_slomo, isVideo = true),
    TIMELAPSE("TIME-LAPSE", R.string.mode_timelapse, isVideo = true),
    VIDEO("VIDEO", R.string.mode_video, isVideo = true),
    PHOTO("PHOTO", R.string.mode_photo, isVideo = false),
    PORTRAIT("PORTRAIT", R.string.mode_portrait, isVideo = false),
    NIGHT("NIGHT", R.string.mode_night, isVideo = false),
    PANO("PANO", R.string.mode_pano, isVideo = false),
    MACRO("MACRO", R.string.mode_macro, isVideo = false),
    PRO("PRO", R.string.mode_pro, isVideo = false)
}

enum class FlashMode(val label: String) {
    OFF("Off"),
    AUTO("Auto"),
    ON("On")
}

enum class TimerOption(val seconds: Int, val label: String) {
    OFF(0, "Off"),
    S3(3, "3s"),
    S5(5, "5s"),
    S10(10, "10s")
}

enum class AspectRatioOption(val label: String, val ratio: Float) {
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_1_1("1:1", 1f)
}

enum class PhotoStyle(val displayName: String) {
    STANDARD("Standard"),
    RICH("Rich Contrast"),
    VIBRANT("Vibrant"),
    WARM("Golden Warm"),
    COOL("Nordic Cool"),
    MONO("Silver Mono"),
    VINTAGE("Film 1978"),
    DRAMATIC("Dramatic")
}

fun PhotoStyle.toColorMatrixArray(): FloatArray {
    return when (this) {
        PhotoStyle.STANDARD -> ColorMatrix().array
        PhotoStyle.RICH -> {
            val cm = ColorMatrix()
            cm.setSaturation(1.12f)
            val contrast = 1.18f
            val t = (-0.5f * contrast + 0.5f) * 255f
            cm.postConcat(ColorMatrix(floatArrayOf(
                contrast, 0f, 0f, 0f, t,
                0f, contrast, 0f, 0f, t,
                0f, 0f, contrast, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )))
            cm.array
        }
        PhotoStyle.VIBRANT -> {
            val cm = ColorMatrix()
            cm.setSaturation(1.38f)
            cm.array
        }
        PhotoStyle.WARM -> floatArrayOf(
            1.12f, 0.04f, 0f, 0f, 10f,
            0.02f, 1.04f, 0f, 0f, 4f,
            0f, 0f, 0.86f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f
        )
        PhotoStyle.COOL -> floatArrayOf(
            0.90f, 0f, 0.02f, 0f, -6f,
            0f, 1.00f, 0.04f, 0f, 2f,
            0.04f, 0.06f, 1.16f, 0f, 10f,
            0f, 0f, 0f, 1f, 0f
        )
        PhotoStyle.MONO -> {
            val cm = ColorMatrix()
            cm.setSaturation(0f)
            val contrast = 1.22f
            val t = (-0.5f * contrast + 0.5f) * 255f
            cm.postConcat(ColorMatrix(floatArrayOf(
                contrast, 0f, 0f, 0f, t,
                0f, contrast, 0f, 0f, t,
                0f, 0f, contrast, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )))
            cm.array
        }
        PhotoStyle.VINTAGE -> floatArrayOf(
            1.02f, 0.14f, 0.06f, 0f, 8f,
            0.04f, 0.96f, 0.04f, 0f, 6f,
            0f, 0.06f, 0.78f, 0f, 12f,
            0f, 0f, 0f, 1f, 0f
        )
        PhotoStyle.DRAMATIC -> {
            val cm = ColorMatrix()
            cm.setSaturation(0.72f)
            val contrast = 1.32f
            val t = (-0.5f * contrast + 0.5f) * 255f - 8f
            cm.postConcat(ColorMatrix(floatArrayOf(
                contrast, 0f, 0f, 0f, t,
                0f, contrast, 0f, 0f, t,
                0f, 0f, contrast, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )))
            cm.array
        }
    }
}

enum class WhiteBalancePreset(
    val label: String,
    val kelvin: Int,
    val camera2AwbMode: Int
) {
    AUTO("AWB", 5100, android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_AUTO),
    INCANDESCENT("TUNGSTEN", 3200, android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT),
    FLUORESCENT("FLUOR", 4200, android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT),
    DAYLIGHT("DAYLIGHT", 5600, android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT),
    CLOUDY("CLOUDY", 6500, android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT),
    SHADE("SHADE", 7500, android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_SHADE)
}

enum class ActiveProControl(val title: String) {
    NONE(""),
    APERTURE("LENS APERTURE"),
    SHUTTER("SHUTTER SPEED"),
    WHITE_BALANCE("WHITE BALANCE"),
    ISO("ISO SENSITIVITY"),
    FOCUS("MANUAL FOCUS"),
    EXPOSURE("EXPOSURE"),
    STYLE("PHOTOGRAPHIC STYLE")
}

enum class VideoResolutionOption(val label: String) {
    UHD_4K("4K"),
    FHD_1080("1080p"),
    HD_720("720p")
}

enum class VideoFrameRateOption(val fps: Int, val label: String) {
    FPS_24(24, "24"),
    FPS_30(30, "30"),
    FPS_60(60, "60")
}

enum class VideoCodecOption(val label: String) {
    HEVC("HEVC"),
    H264("H.264")
}

enum class ColorSpaceOption(val label: String) {
    SDR("SDR"),
    HDR("HDR"),
    FLAT_LOG("Log")
}

data class HardwareCapabilities(
    val cameraId: String = "0",
    val sensorName: String = "Primary Lens",
    val minZoom: Float = 1f,
    val maxZoom: Float = 8f,
    val hasUltraWide: Boolean = false,
    val hasTelephoto: Boolean = false,
    val hasFlash: Boolean = false,
    val minIso: Int = 100,
    val maxIso: Int = 3200,
    val minExposureTimeNs: Long = 1_000_000L / 4000,
    val maxExposureTimeNs: Long = 1_000_000_000L / 2,
    val minFocusDistance: Float = 0f, // 0 means fixed focus
    val exposureCompMin: Int = -6,
    val exposureCompMax: Int = 6,
    val exposureCompStep: Float = 1f / 3f,
    val apertureValues: List<Float> = listOf(1.8f),
    val supportsManualSensor: Boolean = false,
    val supportsRawDng: Boolean = false,
    val supports4K: Boolean = false,
    val supports60Fps: Boolean = false,
    val supportsStabilization: Boolean = false,
    val supportsHdrExtension: Boolean = false,
    val supportsNightExtension: Boolean = false,
    val supportsBokehExtension: Boolean = false,
    val supportsAutoMacro: Boolean = false,
    val maxPhotoSizeLabel: String = "12 MP",
    val maxPhotoMegapixels: Int = 12,
    val supportsHighResSensor: Boolean = false,
    val supportedVideoResolutions: List<VideoResolutionOption> = listOf(VideoResolutionOption.FHD_1080),
    val supportedFrameRates: List<VideoFrameRateOption> = listOf(VideoFrameRateOption.FPS_30)
)

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val isVideo: Boolean
)

data class StorageInfo(
    val usedBytes: Long = 0L,
    val totalBytes: Long = 1L,
    val freeBytes: Long = 0L,
    val estimatedMinutesRemaining: Int = 0
) {
    val usedFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    fun formattedDuration(): String {
        val h = estimatedMinutesRemaining / 60
        val m = estimatedMinutesRemaining % 60
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }

    fun formattedUsage(): String {
        val usedGb = usedBytes / (1024.0 * 1024.0 * 1024.0)
        val totalGb = totalBytes / (1024.0 * 1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.0f GB of %.0f GB used", usedGb, totalGb)
    }
}

enum class PortraitLightingMode(
    val shortLabel: String,
    val displayName: String
) {
    NATURAL("NATURAL", "Natural Light"),
    STUDIO("STUDIO", "Studio Light"),
    CONTOUR("CONTOUR", "Contour Light"),
    STAGE("STAGE", "Stage Light"),
    STAGE_MONO("MONO", "Stage Mono"),
    HIGH_KEY_MONO("HI-KEY", "High-Key Mono")
}

enum class AutoEnhanceLevel(
    val shortLabel: String,
    val displayName: String
) {
    OFF("Off", "Off"),
    CLEAN_HD("Clean HD", "Clean HD"),
    ULTRA("Ultra AI", "Ultra AI Clean")
}

val PortraitApertureSteps: List<Float> = listOf(1.4f, 1.8f, 2.0f, 2.8f, 4.0f, 5.6f, 8.0f, 11.0f, 16.0f)

enum class PhotoResolutionMode(
    val shortLabel: String,
    val maxMegapixels: Int
) {
    AUTO("Auto", 16),
    MP_50("50 MP", 52),
    MP_108("108 MP", 112),
    MP_200("200 MP", 210)
}

data class CameraSettings(
    val photoResolution: String = "Max (200MP)",
    val photoResolutionMode: PhotoResolutionMode = PhotoResolutionMode.MP_200,
    val videoResolution: VideoResolutionOption = VideoResolutionOption.FHD_1080,
    val videoFrameRate: VideoFrameRateOption = VideoFrameRateOption.FPS_30,
    val videoCodec: VideoCodecOption = VideoCodecOption.HEVC,
    val colorSpace: ColorSpaceOption = ColorSpaceOption.SDR,
    val showGrid: Boolean = true,
    val showLevel: Boolean = true,
    val showHistogram: Boolean = true,
    val volumeButtonShutter: Boolean = true,
    val watermarkEnabled: Boolean = false,
    val hapticFeedback: Boolean = true,
    val mirrorFrontCamera: Boolean = true,
    val saveRawWhenSupported: Boolean = false,
    val autoEnhanceEnabled: Boolean = true,
    val autoEnhanceLevel: AutoEnhanceLevel = AutoEnhanceLevel.CLEAN_HD,
    val portraitRetouchStrength: Float = 0.35f,
    val darkMode: Boolean = true,
    val languageCode: String = "en",
    val saveLocationLabel: String = "DCIM/CameraPro"
)

data class HistogramData(
    val red: FloatArray = FloatArray(32),
    val green: FloatArray = FloatArray(32),
    val blue: FloatArray = FloatArray(32),
    val luma: FloatArray = FloatArray(32)
) {
    override fun equals(other: Any?): Boolean = other is HistogramData &&
        red.contentEquals(other.red) &&
        green.contentEquals(other.green) &&
        blue.contentEquals(other.blue) &&
        luma.contentEquals(other.luma)

    override fun hashCode(): Int {
        var r = red.contentHashCode()
        r = 31 * r + green.contentHashCode()
        r = 31 * r + blue.contentHashCode()
        r = 31 * r + luma.contentHashCode()
        return r
    }
}

enum class CropRatio(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    PORTRAIT_4_5("4:5", 4f / 5f),
    CLASSIC_4_3("4:3", 4f / 3f),
    WIDE_16_9("16:9", 16f / 9f)
}

data class EditAdjustments(
    val brightness: Float = 0f,     // -1f..1f
    val contrast: Float = 0f,       // -1f..1f
    val saturation: Float = 0f,     // -1f..1f
    val sharpness: Float = 0f,      // 0f..1f
    val highlights: Float = 0f,     // -1f..1f
    val shadows: Float = 0f,        // -1f..1f
    val temperature: Float = 0f,    // -1f..1f
    val tint: Float = 0f,           // -1f..1f
    val portraitBlur: Float = 0f,   // 0f..1f
    val style: PhotoStyle = PhotoStyle.STANDARD,
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val cropRatio: CropRatio = CropRatio.FREE
) {
    val isDefault: Boolean
        get() = brightness == 0f && contrast == 0f && saturation == 0f &&
            sharpness == 0f && highlights == 0f && shadows == 0f &&
            temperature == 0f && tint == 0f && portraitBlur == 0f &&
            style == PhotoStyle.STANDARD && rotationDegrees == 0 &&
            !flipHorizontal && cropRatio == CropRatio.FREE
}

val ShutterSpeedStepsNs: List<Pair<String, Long>> = listOf(
    "1/4000" to 250_000L,
    "1/2000" to 500_000L,
    "1/1000" to 1_000_000L,
    "1/500" to 2_000_000L,
    "1/250" to 4_000_000L,
    "1/125" to 8_000_000L,
    "1/95" to 10_526_000L,
    "1/60" to 16_666_667L,
    "1/30" to 33_333_333L,
    "1/15" to 66_666_667L,
    "1/8" to 125_000_000L,
    "1/4" to 250_000_000L,
    "1/2" to 500_000_000L,
    "1s" to 1_000_000_000L
)

val IsoSteps: List<Int> = listOf(50, 100, 160, 200, 320, 400, 640, 800, 1250, 1600, 2500, 3200, 6400)
