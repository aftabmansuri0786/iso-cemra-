package com.example.data

import android.app.ActivityManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class MediaRepository(private val context: Context) {

    companion object {
        const val ALBUM_RELATIVE_PATH = "DCIM/CameraPro"
        private const val TAG = "MediaRepository"
    }

    fun newImageContentValues(extension: String = "jpg", mimeType: String = "image/jpeg"): ContentValues {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        return ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "IMG_PRO_$timestamp.$extension")
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, ALBUM_RELATIVE_PATH)
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
        }
    }

    fun newVideoContentValues(): ContentValues {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "VID_PRO_$timestamp.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, ALBUM_RELATIVE_PATH)
            }
        }
    }

    suspend fun loadCapturedMedia(): List<MediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        val resolver = context.contentResolver

        // Images created in DCIM/CameraPro (or app-owned via Scoped Storage — zero storage permission needed!)
        val imgProjection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT
        )
        val imgSelection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
        } else null
        val imgArgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf("%CameraPro%")
        } else null

        runCatching {
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                imgProjection,
                imgSelection,
                imgArgs,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val mimeIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val dateIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val sizeIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val wIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                while (c.moveToNext()) {
                    val id = c.getLong(idIdx)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    items.add(
                        MediaItem(
                            id = id,
                            uri = uri,
                            displayName = c.getString(nameIdx) ?: "IMG_$id.jpg",
                            mimeType = c.getString(mimeIdx) ?: "image/jpeg",
                            dateAddedSec = c.getLong(dateIdx),
                            sizeBytes = c.getLong(sizeIdx),
                            width = c.getInt(wIdx),
                            height = c.getInt(hIdx),
                            durationMs = 0L,
                            isVideo = false
                        )
                    )
                }
            }
        }.onFailure { Log.w(TAG, "Error querying images", it) }

        val vidProjection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DURATION
        )
        val vidSelection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
        } else null
        val vidArgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf("%CameraPro%")
        } else null

        runCatching {
            resolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                vidProjection,
                vidSelection,
                vidArgs,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val mimeIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val dateIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val sizeIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val wIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val durIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                while (c.moveToNext()) {
                    val id = c.getLong(idIdx)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    items.add(
                        MediaItem(
                            id = id,
                            uri = uri,
                            displayName = c.getString(nameIdx) ?: "VID_$id.mp4",
                            mimeType = c.getString(mimeIdx) ?: "video/mp4",
                            dateAddedSec = c.getLong(dateIdx),
                            sizeBytes = c.getLong(sizeIdx),
                            width = c.getInt(wIdx),
                            height = c.getInt(hIdx),
                            durationMs = c.getLong(durIdx),
                            isVideo = true
                        )
                    )
                }
            }
        }.onFailure { Log.w(TAG, "Error querying videos", it) }

        items.sortByDescending { it.dateAddedSec }
        items
    }

    suspend fun deleteMedia(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.delete(uri, null, null) > 0
        }.getOrElse {
            Log.w(TAG, "Failed to delete $uri", it)
            false
        }
    }

    suspend fun readExifSummary(uri: Uri): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Pair<String, String>>()
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                exif.getAttribute(ExifInterface.TAG_MODEL)?.let { result.add("Device" to it) }
                exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { result.add("Aperture" to "f/$it") }
                exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.let {
                    val secs = it.toDoubleOrNull()
                    val label = if (secs != null && secs > 0 && secs < 1) {
                        "1/${(1.0 / secs).roundToInt()}s"
                    } else "${it}s"
                    result.add("Shutter" to label)
                }
                exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.let { result.add("ISO" to it) }
                exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH)?.let { result.add("Focal Length" to "$it mm") }
                val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
                if (w > 0 && h > 0) result.add("Dimensions" to "${w} x ${h}")
                exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let { result.add("Captured" to it) }
            }
        }
        result
    }

    fun getStorageInfo(videoRes: VideoResolutionOption, fps: VideoFrameRateOption): StorageInfo {
        return runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.totalBytes
            val free = stat.availableBytes
            val used = (total - free).coerceAtLeast(0L)
            // Estimate bitrate in bytes/sec (HEVC realistic rates)
            val bytesPerSec = when (videoRes) {
                VideoResolutionOption.UHD_4K -> if (fps == VideoFrameRateOption.FPS_60) 6_800_000L else 4_200_000L
                VideoResolutionOption.FHD_1080 -> if (fps == VideoFrameRateOption.FPS_60) 2_800_000L else 1_800_000L
                VideoResolutionOption.HD_720 -> 1_100_000L
            }
            val mins = ((free / bytesPerSec) / 60L).toInt().coerceAtLeast(0)
            StorageInfo(usedBytes = used, totalBytes = total, freeBytes = free, estimatedMinutesRemaining = mins)
        }.getOrDefault(StorageInfo())
    }

    private val preservedExifTags = arrayOf(
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_EXPOSURE_BIAS_VALUE
    )

    private fun readExifTags(uri: Uri): Map<String, String> = runCatching {
        val map = mutableMapOf<String, String>()
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            for (tag in preservedExifTags) {
                exif.getAttribute(tag)?.let { map[tag] = it }
            }
        }
        map
    }.getOrDefault(emptyMap())

    private fun writeExifTags(uri: Uri, tags: Map<String, String>, width: Int, height: Int) {
        if (tags.isEmpty() && width <= 0) return
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val exif = ExifInterface(pfd.fileDescriptor)
                for ((k, v) in tags) exif.setAttribute(k, v)
                exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                if (width > 0) exif.setAttribute(ExifInterface.TAG_IMAGE_WIDTH, width.toString())
                if (height > 0) exif.setAttribute(ExifInterface.TAG_IMAGE_LENGTH, height.toString())
                exif.saveAttributes()
            }
        }
    }

    suspend fun applyPostCaptureEffects(
        uri: Uri,
        style: PhotoStyle,
        watermark: Boolean,
        lmcPreset: LmcXmlPreset? = null,
        autoEnhance: Boolean = false,
        enhanceLevel: AutoEnhanceLevel = if (autoEnhance) AutoEnhanceLevel.CLEAN_HD else AutoEnhanceLevel.OFF,
        isPortrait: Boolean = false,
        applyBlurLens: Boolean = isPortrait,
        portraitLighting: PortraitLightingMode = PortraitLightingMode.NATURAL,
        portraitApertureFStop: Float = 2.0f,
        portraitRetouchStrength: Float = 0.35f,
        focusNormalizedX: Float = 0.5f,
        focusNormalizedY: Float = 0.42f
    ): Unit =
        withContext(Dispatchers.Default) {
            val doEnhance = autoEnhance && enhanceLevel != AutoEnhanceLevel.OFF
            val needsProcessing = style != PhotoStyle.STANDARD ||
                watermark ||
                lmcPreset != null ||
                doEnhance ||
                isPortrait ||
                (applyBlurLens && portraitApertureFStop < 15.5f)
            if (!needsProcessing) return@withContext
            runCatching {
                val exifTags = readExifTags(uri)
                val rawBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, rawBounds)
                }
                val rawPixels = rawBounds.outWidth.toLong() * rawBounds.outHeight.toLong()
                val needsForcedReencode = isPortrait ||
                    (applyBlurLens && portraitApertureFStop < 15.5f) ||
                    style != PhotoStyle.STANDARD ||
                    watermark ||
                    lmcPreset != null
                // Preserve true native 50MP / 108MP / 200MP sensor JPEGs at full resolution instead of downscaling
                if (rawPixels >= 40_000_000L && !needsForcedReencode) {
                    return@withContext
                }
                val safeMaxDim = computeSafeWorkingMaxDimension()
                val original = decodeOrientedBitmap(uri, maxDimension = safeMaxDim) ?: return@withContext
                val enhanced = if (doEnhance || isPortrait || (applyBlurLens && portraitApertureFStop < 15.5f)) {
                    com.example.camera.ImageEnhancer.process(
                        source = original,
                        autoEnhance = doEnhance,
                        enhanceLevel = enhanceLevel,
                        isPortrait = isPortrait,
                        applyBlurLens = applyBlurLens,
                        portraitLighting = portraitLighting,
                        apertureFStop = portraitApertureFStop,
                        retouchStrength = portraitRetouchStrength,
                        focusNormalizedX = focusNormalizedX,
                        focusNormalizedY = focusNormalizedY
                    )
                } else {
                    original
                }

                val needsOverlay = style != PhotoStyle.STANDARD || watermark || lmcPreset != null
                val finalBmp = if (needsOverlay) {
                    val adj = (lmcPreset?.toEditAdjustments() ?: EditAdjustments()).copy(style = style)
                    renderAdjustedBitmap(
                        source = enhanced,
                        adjustments = adj,
                        addWatermark = watermark,
                        lmcPreset = lmcPreset
                    )
                } else {
                    enhanced
                }

                val outW = finalBmp.width
                val outH = finalBmp.height
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                        finalBmp.compress(Bitmap.CompressFormat.JPEG, 100, out)
                    }
                    writeExifTags(uri, exifTags, outW, outH)
                }
                if (finalBmp !== enhanced && finalBmp !== original) finalBmp.recycle()
                if (enhanced !== original) enhanced.recycle()
                original.recycle()
            }.onFailure { Log.w(TAG, "Post-capture processing failed", it) }
        }

    suspend fun decodeOrientedBitmap(uri: Uri, maxDimension: Int = 2048): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, boundsOpts)
                }
                var sample = 1
                val longest = max(boundsOpts.outWidth, boundsOpts.outHeight)
                while (longest / sample > maxDimension) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                val raw = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                } ?: return@withContext null

                val orientation = context.contentResolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                } ?: ExifInterface.ORIENTATION_NORMAL

                val matrix = Matrix()
                when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                    ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                    ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                }
                if (matrix.isIdentity) raw else {
                    val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                    if (rotated !== raw) raw.recycle()
                    rotated
                }
            }.getOrNull()
        }

    fun renderAdjustedBitmap(
        source: Bitmap,
        adjustments: EditAdjustments,
        addWatermark: Boolean = false,
        lmcPreset: LmcXmlPreset? = null
    ): Bitmap {
        // 1. Apply crop ratio
        val cropRect = computeCropRect(source.width, source.height, adjustments.cropRatio)
        val cropped = if (
            cropRect.left == 0f && cropRect.top == 0f &&
            cropRect.width().toInt() == source.width && cropRect.height().toInt() == source.height
        ) {
            source
        } else {
            Bitmap.createBitmap(
                source,
                cropRect.left.toInt().coerceIn(0, source.width - 1),
                cropRect.top.toInt().coerceIn(0, source.height - 1),
                cropRect.width().toInt().coerceIn(1, source.width - cropRect.left.toInt()),
                cropRect.height().toInt().coerceIn(1, source.height - cropRect.top.toInt())
            )
        }

        // 2. Apply rotation & flip
        val transformMatrix = Matrix().apply {
            if (adjustments.flipHorizontal) postScale(-1f, 1f)
            if (adjustments.rotationDegrees != 0) postRotate(adjustments.rotationDegrees.toFloat())
        }
        val transformed = if (transformMatrix.isIdentity) {
            cropped
        } else {
            Bitmap.createBitmap(cropped, 0, 0, cropped.width, cropped.height, transformMatrix, true)
        }

        // 3. Apply non-clipping filmic LMC XML preset OR style/manual ColorMatrix on pixel strips
        val output = if (transformed !== source && transformed.isMutable && transformed.config == Bitmap.Config.ARGB_8888) {
            transformed
        } else {
            transformed.copy(Bitmap.Config.ARGB_8888, true)
        }

        if (lmcPreset != null) {
            // Apply optional PhotoStyle tint first, then true non-clipping filmic LMC curve + RGB gains + saturation
            if (adjustments.style != PhotoStyle.STANDARD) {
                applyColorMatrixInPlace(output, adjustments.style.toColorMatrixArray())
            }
            lmcPreset.applyFilmicPresetInPlace(output)
        } else {
            val combined = ColorMatrix(adjustments.style.toColorMatrixArray())
            // Saturation
            if (adjustments.saturation != 0f) {
                val sat = ColorMatrix().apply { setSaturation((1f + adjustments.saturation).coerceIn(0f, 2.2f)) }
                combined.postConcat(sat)
            }

            // Contrast + Highlights + Shadows approximation
            val contrastScale = (1f + adjustments.contrast * 0.65f + adjustments.highlights * 0.15f - adjustments.shadows * 0.12f).coerceIn(0.3f, 2.2f)
            val brightnessOffset = (adjustments.brightness * 90f + adjustments.shadows * 32f + adjustments.highlights * 18f)
            val contrastTranslate = (-0.5f * contrastScale + 0.5f) * 255f + brightnessOffset
            val tempShift = adjustments.temperature * 34f
            val tintShift = adjustments.tint * 28f

            combined.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        contrastScale, 0f, 0f, 0f, contrastTranslate + tempShift,
                        0f, contrastScale, 0f, 0f, contrastTranslate - tintShift * 0.5f,
                        0f, 0f, contrastScale, 0f, contrastTranslate - tempShift + tintShift * 0.6f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            applyColorMatrixInPlace(output, combined.array)
        }
        val canvas = Canvas(output)

        // 4. Optional crisp sharpness boost (supports full 12.5MP–25MP native sensor captures!)
        val effectiveSharp = maxOf(adjustments.sharpness, lmcPreset?.sharpness ?: 0f)
        if (effectiveSharp > 0.04f && output.width * output.height <= 25_000_000) {
            applyFastSharpen(output, effectiveSharp * 0.62f)
        }

        // 5. Real creamy optical background bokeh blur for Depth Blur slider
        val finalOutput = if (adjustments.portraitBlur > 0.05f) {
            val bokeh = com.example.camera.ImageEnhancer.applyQuickBokeh(
                source = output,
                blurStrength = adjustments.portraitBlur.coerceIn(0f, 1f)
            )
            if (bokeh !== output) {
                output.recycle()
            }
            bokeh
        } else {
            output
        }
        val finalCanvas = if (finalOutput !== output) Canvas(finalOutput) else canvas

        // 6. Optional clean Pro Watermark
        if (addWatermark) {
            val textSize = max(24f, finalOutput.width * 0.022f)
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(215, 255, 255, 255)
                this.textSize = textSize
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
                setShadowLayer(6f, 0f, 2f, Color.argb(140, 0, 0, 0))
            }
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FFD60A")
            }
            val pad = textSize * 1.1f
            val label = "iPhone Camera Pro"
            finalCanvas.drawCircle(pad + textSize * 0.25f, finalOutput.height - pad - textSize * 0.34f, textSize * 0.22f, dotPaint)
            finalCanvas.drawText(label, pad + textSize * 0.7f, finalOutput.height - pad, wmPaint)
        }

        if (cropped !== source) cropped.recycle()
        if (transformed !== cropped && transformed !== source) transformed.recycle()
        return finalOutput
    }

    private fun computeCropRect(w: Int, h: Int, ratio: CropRatio): RectF {
        val target = ratio.ratio ?: return RectF(0f, 0f, w.toFloat(), h.toFloat())
        val current = w.toFloat() / h.toFloat()
        return if (abs(current - target) < 0.01f) {
            RectF(0f, 0f, w.toFloat(), h.toFloat())
        } else if (current > target) {
            val newW = h * target
            val left = (w - newW) / 2f
            RectF(left, 0f, left + newW, h.toFloat())
        } else {
            val newH = w / target
            val top = (h - newH) / 2f
            RectF(0f, top, w.toFloat(), top + newH)
        }
    }

    private fun applyFastSharpen(bitmap: Bitmap, amount: Float) {
        val w = bitmap.width
        val h = bitmap.height
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        bitmap.getPixels(src, 0, w, 0, 0, w, h)
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                val c = src[i]
                val l = src[i - 1]
                val r = src[i + 1]
                val u = src[i - w]
                val d = src[i + w]
                val red = (Color.red(c) + amount * (4 * Color.red(c) - Color.red(l) - Color.red(r) - Color.red(u) - Color.red(d)) * 0.25f).roundToInt().coerceIn(0, 255)
                val green = (Color.green(c) + amount * (4 * Color.green(c) - Color.green(l) - Color.green(r) - Color.green(u) - Color.green(d)) * 0.25f).roundToInt().coerceIn(0, 255)
                val blue = (Color.blue(c) + amount * (4 * Color.blue(c) - Color.blue(l) - Color.blue(r) - Color.blue(u) - Color.blue(d)) * 0.25f).roundToInt().coerceIn(0, 255)
                dst[i] = Color.argb(255, red, green, blue)
            }
        }
        // Copy border pixels
        for (x in 0 until w) {
            dst[x] = src[x]
            dst[(h - 1) * w + x] = src[(h - 1) * w + x]
        }
        for (y in 0 until h) {
            dst[y * w] = src[y * w]
            dst[y * w + (w - 1)] = src[y * w + (w - 1)]
        }
        bitmap.setPixels(dst, 0, w, 0, 0, w, h)
    }

    /**
     * Applies a 4x5 Android ColorMatrix row-major transform directly on ARGB_8888 pixel strips.
     * Uses small strips to keep peak memory tiny on 12MP–16MP photos and works identically on every GPU/CPU.
     */
    private fun applyColorMatrixInPlace(bitmap: Bitmap, m: FloatArray) {
        if (m.size < 20) return
        val isIdentity =
            abs(m[0] - 1f) < 0.001f && abs(m[1]) < 0.001f && abs(m[2]) < 0.001f && abs(m[4]) < 0.25f &&
                abs(m[5]) < 0.001f && abs(m[6] - 1f) < 0.001f && abs(m[7]) < 0.001f && abs(m[9]) < 0.25f &&
                abs(m[10]) < 0.001f && abs(m[11]) < 0.001f && abs(m[12] - 1f) < 0.001f && abs(m[14]) < 0.25f
        if (isIdentity) return

        val m0 = m[0]; val m1 = m[1]; val m2 = m[2]; val m3 = m[3]; val m4 = m[4]
        val m5 = m[5]; val m6 = m[6]; val m7 = m[7]; val m8 = m[8]; val m9 = m[9]
        val m10 = m[10]; val m11 = m[11]; val m12 = m[12]; val m13 = m[13]; val m14 = m[14]

        val w = bitmap.width
        val h = bitmap.height
        val stripRows = min(64, h)
        val buffer = IntArray(w * stripRows)

        var y = 0
        while (y < h) {
            val rows = min(stripRows, h - y)
            bitmap.getPixels(buffer, 0, w, 0, y, w, rows)
            val count = w * rows
            for (i in 0 until count) {
                val p = buffer[i]
                val a = (p ushr 24) and 0xFF
                val r = (p ushr 16) and 0xFF
                val g = (p ushr 8) and 0xFF
                val b = p and 0xFF
                val nr = (m0 * r + m1 * g + m2 * b + m3 * a + m4).roundToInt().coerceIn(0, 255)
                val ng = (m5 * r + m6 * g + m7 * b + m8 * a + m9).roundToInt().coerceIn(0, 255)
                val nb = (m10 * r + m11 * g + m12 * b + m13 * a + m14).roundToInt().coerceIn(0, 255)
                buffer[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
            bitmap.setPixels(buffer, 0, w, 0, y, w, rows)
            y += rows
        }
    }

    /**
     * Prevents OutOfMemoryError when decoding 50 MP / 108 MP / 200 MP native sensor JPEGs.
     * Uncompressed ARGB_8888 200 MP bitmaps require ~800 MB RAM, so working bitmap size scales
     * dynamically with the phone's available app heap class while preserving native files on disk.
     */
    private fun computeSafeWorkingMaxDimension(): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memClassMb = am?.memoryClass ?: 256
        return when {
            memClassMb >= 512 -> 8192 // 8GB–16GB+ flagship phones (~50MP working headroom)
            memClassMb >= 384 -> 6144 // 6GB–8GB mid-range phones (~25MP working headroom)
            else -> 4096              // 4GB / budget phones (OOM-safe crisp HD)
        }
    }

    suspend fun saveEditedCopy(
        sourceUri: Uri,
        adjustments: EditAdjustments,
        applyAutoEnhance: Boolean = false,
        enhanceLevel: AutoEnhanceLevel = AutoEnhanceLevel.CLEAN_HD
    ): Uri? =
        withContext(Dispatchers.Default) {
            runCatching {
                val exifTags = readExifTags(sourceUri)
                val safeMaxDim = computeSafeWorkingMaxDimension()
                val src = decodeOrientedBitmap(sourceUri, maxDimension = safeMaxDim) ?: return@withContext null
                val base = if (applyAutoEnhance) {
                    com.example.camera.ImageEnhancer.process(
                        source = src,
                        autoEnhance = true,
                        enhanceLevel = enhanceLevel,
                        isPortrait = false,
                        applyBlurLens = false,
                        portraitLighting = PortraitLightingMode.NATURAL,
                        apertureFStop = 16f
                    )
                } else {
                    src
                }
                val edited = renderAdjustedBitmap(base, adjustments, addWatermark = false)
                val outW = edited.width
                val outH = edited.height
                val outUri = withContext(Dispatchers.IO) {
                    val values = newImageContentValues(extension = "jpg", mimeType = "image/jpeg")
                    val target = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: throw IOException("Failed to create MediaStore output URI")
                    context.contentResolver.openOutputStream(target)?.use { out ->
                        edited.compress(Bitmap.CompressFormat.JPEG, 100, out)
                    }
                    writeExifTags(target, exifTags, outW, outH)
                    target
                }
                if (edited !== base && edited !== src) edited.recycle()
                if (base !== src) base.recycle()
                src.recycle()
                outUri
            }.onFailure { Log.w(TAG, "Error saving edited copy", it) }.getOrNull()
        }
}
