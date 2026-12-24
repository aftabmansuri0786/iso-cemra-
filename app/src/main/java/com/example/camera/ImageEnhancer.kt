package com.example.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.example.data.PortraitLightingMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Real Kotlin high-quality image enhancement & Portrait Mode processor:
 * - Adaptive histogram auto-levels & shadow/highlight recovery
 * - Fast edge-preserving noise reduction (cleans ISO grain while preserving crisp edges)
 * - Gentle Gray-World auto white balance cast neutralization
 * - Smart vibrance (skin-friendly) & unsharp mask micro-detail sharpening
 * - Full Portrait Mode optical depth-blur (f/1.4..f/16) centered on the subject focus point
 * - All 6 Portrait Lighting styles (Natural, Studio, Contour, Stage, Stage Mono, High-Key Mono)
 */
object ImageEnhancer {

    /**
     * Converts simulated f-stop aperture (1.4..16.0) into a normalized bokeh blur strength (0f..1f).
     */
    fun apertureToBlurStrength(fStop: Float): Float {
        return when {
            fStop <= 1.4f -> 1.0f
            fStop >= 16f -> 0.0f
            else -> {
                // Smooth logarithmic falloff like real lens depth-of-field
                val t = (kotlin.math.ln(fStop.toDouble()) - kotlin.math.ln(1.4)) /
                    (kotlin.math.ln(16.0) - kotlin.math.ln(1.4))
                (1.0 - t).toFloat().coerceIn(0f, 1f)
            }
        }
    }

    /**
     * Runs the complete high-quality enhancement pipeline on a bitmap and returns a new clean Bitmap.
     */
    fun process(
        source: Bitmap,
        autoEnhance: Boolean,
        isPortrait: Boolean,
        portraitLighting: PortraitLightingMode,
        apertureFStop: Float,
        retouchStrength: Float = 0.35f,
        focusNormalizedX: Float = 0.5f,
        focusNormalizedY: Float = 0.42f
    ): Bitmap {
        val work = source.copy(Bitmap.Config.ARGB_8888, true) ?: return source
        val w = work.width
        val h = work.height
        val pixels = IntArray(w * h)
        work.getPixels(pixels, 0, w, 0, 0, w, h)

        // 1. Auto Enhance: Real Histogram Stretch + Shadow/Highlight LUT + Auto WB + Vibrance + Clean Denoise
        if (autoEnhance) {
            applyAutoEnhanceInPlace(pixels, w, h)
        }

        // 2. Subtle Edge-Preserving Clean Denoise / Skin Retouch for super crisp portraits
        val cleanStrength = when {
            isPortrait && autoEnhance -> max(0.32f, retouchStrength)
            isPortrait -> retouchStrength
            autoEnhance -> 0.24f
            else -> 0f
        }
        if (cleanStrength > 0.05f && w * h <= 8_500_000) {
            applyEdgePreservingDenoiseInPlace(pixels, w, h, cleanStrength)
        }

        // 3. Smart Unsharp Detail Sharpening (keeps eyes, hair, and texture razor sharp)
        val sharpAmount = if (autoEnhance) 0.42f else if (isPortrait) 0.28f else 0f
        if (sharpAmount > 0.05f && w * h <= 8_500_000) {
            applyUnsharpMaskInPlace(pixels, w, h, sharpAmount)
        }

        work.setPixels(pixels, 0, w, 0, 0, w, h)

        // 4. Portrait Depth Blur (Bokeh) centered on focus point (with smooth natural falloff)
        val out = if (isPortrait) {
            val blurStrength = apertureToBlurStrength(apertureFStop)
            val withBokeh = if (blurStrength > 0.04f) {
                applyPortraitBokeh(
                    sharp = work,
                    blurStrength = blurStrength,
                    focusXNorm = focusNormalizedX,
                    focusYNorm = focusNormalizedY
                )
            } else {
                work
            }
            applyPortraitLighting(
                bitmap = withBokeh,
                lighting = portraitLighting,
                focusXNorm = focusNormalizedX,
                focusYNorm = focusNormalizedY
            ).also { result ->
                if (withBokeh !== work && withBokeh !== result) withBokeh.recycle()
            }
        } else {
            work
        }

        if (out !== work) work.recycle()
        return out
    }

    /**
     * Multi-step adaptive auto enhance:
     * - Gray-World Auto White Balance (gentle 38% strength to remove harsh casts safely)
     * - 2nd..98th percentile luminance auto-levels stretch
     * - Adaptive shadow lift + highlight recovery tone curve LUT
     * - Skin-safe smart vibrance boost
     */
    private fun applyAutoEnhanceInPlace(pixels: IntArray, w: Int, h: Int) {
        val total = w * h
        val step = max(1, total / 24_000)
        val lumaHist = IntArray(256)
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var samples = 0

        var i = 0
        while (i < total) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val y = ((77 * r + 150 * g + 29 * b) shr 8).coerceIn(0, 255)
            lumaHist[y]++
            sumR += r
            sumG += g
            sumB += b
            samples++
            i += step
        }

        if (samples < 16) return

        // Find 2% low and 98% high percentiles for clean dynamic range stretch
        val lowTarget = (samples * 0.015f).toInt()
        val highTarget = (samples * 0.985f).toInt()
        var acc = 0
        var low = 0
        var high = 255
        for (v in 0..255) {
            acc += lumaHist[v]
            if (acc >= lowTarget) {
                low = v
                break
            }
        }
        acc = 0
        for (v in 0..255) {
            acc += lumaHist[v]
            if (acc >= highTarget) {
                high = v
                break
            }
        }

        // Prevent extreme clipping on dark night scenes
        val safeLow = low.coerceIn(0, 46)
        val safeHigh = high.coerceIn(195, 255)
        val span = (safeHigh - safeLow).coerceAtLeast(120).toFloat()

        // Measure average brightness to adapt shadow lift
        val avgLuma = ((sumR * 0.299 + sumG * 0.587 + sumB * 0.114) / samples).toFloat()
        val shadowLift = ((128f - avgLuma) / 280f).coerceIn(-0.08f, 0.26f)

        // Precompute crisp tone curve LUT (auto-levels + soft S-contrast + shadow lift + highlight roll-off)
        val lut = IntArray(256)
        for (v in 0..255) {
            var n = ((v - safeLow) / span).coerceIn(0f, 1f)
            // Lift dark shadows smoothly
            if (shadowLift > 0f) {
                n = n.pow(1f - shadowLift * 0.75f)
            }
            // Gentle filmic S-curve for pop and clean blacks
            val s = n * n * (3f - 2f * n)
            n = (n * 0.72f + s * 0.28f).coerceIn(0f, 1f)
            lut[v] = (n * 255f).roundToInt().coerceIn(0, 255)
        }

        // Gentle Gray-World AWB correction (clamped strictly to prevent weird tint shifts)
        val avgR = (sumR / samples).coerceAtLeast(1.0)
        val avgG = (sumG / samples).coerceAtLeast(1.0)
        val avgB = (sumB / samples).coerceAtLeast(1.0)
        val gray = (avgR + avgG + avgB) / 3.0
        val gainR = (1.0 + ((gray / avgR) - 1.0) * 0.35).toFloat().coerceIn(0.90f, 1.12f)
        val gainG = (1.0 + ((gray / avgG) - 1.0) * 0.35).toFloat().coerceIn(0.92f, 1.08f)
        val gainB = (1.0 + ((gray / avgB) - 1.0) * 0.35).toFloat().coerceIn(0.90f, 1.14f)

        for (idx in 0 until total) {
            val c = pixels[idx]
            val r0 = ((c shr 16) and 0xFF) * gainR
            val g0 = ((c shr 8) and 0xFF) * gainG
            val b0 = (c and 0xFF) * gainB

            val r = lut[r0.roundToInt().coerceIn(0, 255)].toFloat()
            val g = lut[g0.roundToInt().coerceIn(0, 255)].toFloat()
            val b = lut[b0.roundToInt().coerceIn(0, 255)].toFloat()

            // Smart vibrance: boosts muted pixels more than already vivid ones
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val sat = if (maxC > 1f) (maxC - minC) / maxC else 0f
            val vibAmt = (1f - sat) * 0.22f
            val avg = (r + g + b) / 3f

            val rf = (r + (r - avg) * vibAmt).roundToInt().coerceIn(0, 255)
            val gf = (g + (g - avg) * vibAmt).roundToInt().coerceIn(0, 255)
            val bf = (b + (b - avg) * vibAmt).roundToInt().coerceIn(0, 255)

            pixels[idx] = (0xFF shl 24) or (rf shl 16) or (gf shl 8) or bf
        }
    }

    /**
     * Fast edge-preserving bilateral-lite smoothing: removes sensor noise/grain in flat areas
     * (skin, skies, walls) while locking sharp edges (eyes, hair, clothes).
     */
    private fun applyEdgePreservingDenoiseInPlace(pixels: IntArray, w: Int, h: Int, strength: Float) {
        val threshold = (18f + strength * 26f).roundToInt()
        val copy = pixels.copyOf()
        val blend = (strength * 0.72f).coerceIn(0f, 0.7f)

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                val c = copy[i]
                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF

                var sumR = cr
                var sumG = cg
                var sumB = cb
                var weightSum = 1

                val nOffsets = intArrayOf(i - 1, i + 1, i - w, i + w)
                for (ni in nOffsets) {
                    val nc = copy[ni]
                    val nr = (nc shr 16) and 0xFF
                    val ng = (nc shr 8) and 0xFF
                    val nb = nc and 0xFF
                    val diff = abs(nr - cr) + abs(ng - cg) + abs(nb - cb)
                    if (diff < threshold) {
                        sumR += nr
                        sumG += ng
                        sumB += nb
                        weightSum++
                    }
                }
                if (weightSum > 1) {
                    val smoothR = sumR / weightSum
                    val smoothG = sumG / weightSum
                    val smoothB = sumB / weightSum
                    val outR = (cr + (smoothR - cr) * blend).roundToInt().coerceIn(0, 255)
                    val outG = (cg + (smoothG - cg) * blend).roundToInt().coerceIn(0, 255)
                    val outB = (cb + (smoothB - cb) * blend).roundToInt().coerceIn(0, 255)
                    pixels[i] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
                }
            }
        }
    }

    /**
     * Gentle luminance-weighted unsharp mask for crisp high-resolution clarity without halos.
     */
    private fun applyUnsharpMaskInPlace(pixels: IntArray, w: Int, h: Int, amount: Float) {
        val copy = pixels.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                val c = copy[i]
                val l = copy[i - 1]
                val r = copy[i + 1]
                val u = copy[i - w]
                val d = copy[i + w]

                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF

                val avgR = (((l shr 16) and 0xFF) + ((r shr 16) and 0xFF) + ((u shr 16) and 0xFF) + ((d shr 16) and 0xFF)) shr 2
                val avgG = (((l shr 8) and 0xFF) + ((r shr 8) and 0xFF) + ((u shr 8) and 0xFF) + ((d shr 8) and 0xFF)) shr 2
                val avgB = ((l and 0xFF) + (r and 0xFF) + (u and 0xFF) + (d and 0xFF)) shr 2

                val dr = cr - avgR
                val dg = cg - avgG
                val db = cb - avgB

                // Coring threshold ignores tiny flat noise while sharpening real detail
                if (abs(dr) + abs(dg) + abs(db) > 10) {
                    val outR = (cr + dr * amount).roundToInt().coerceIn(0, 255)
                    val outG = (cg + dg * amount).roundToInt().coerceIn(0, 255)
                    val outB = (cb + db * amount).roundToInt().coerceIn(0, 255)
                    pixels[i] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
                }
            }
        }
    }

    /**
     * Smooth optical bokeh depth blur centered at the user's focus subject.
     * Uses fast multi-pass downsampled blur blended with an elliptical soft mask.
     */
    private fun applyPortraitBokeh(
        sharp: Bitmap,
        blurStrength: Float,
        focusXNorm: Float,
        focusYNorm: Float
    ): Bitmap {
        val w = sharp.width
        val h = sharp.height
        val scaleDiv = (4 + (blurStrength * 10f).roundToInt()).coerceIn(4, 14)
        val bw = max(32, w / scaleDiv)
        val bh = max(32, h / scaleDiv)

        val tiny = Bitmap.createScaledBitmap(sharp, bw, bh, true)
        val blurredSmall = fastStackBlur(tiny, radius = (3 + (blurStrength * 6f).roundToInt()).coerceIn(2, 10))
        val blurredFull = Bitmap.createScaledBitmap(blurredSmall, w, h, true)
        if (tiny !== blurredSmall) tiny.recycle()
        if (blurredSmall !== blurredFull) blurredSmall.recycle()

        // Blend sharp subject oval over creamy blurred background
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val sharpPx = IntArray(w * h)
        val blurPx = IntArray(w * h)
        sharp.getPixels(sharpPx, 0, w, 0, 0, w, h)
        blurredFull.getPixels(blurPx, 0, w, 0, 0, w, h)
        blurredFull.recycle()

        val cx = w * focusXNorm.coerceIn(0.2f, 0.8f)
        val cy = h * focusYNorm.coerceIn(0.2f, 0.72f)
        // Subject portrait ellipse slightly taller for head & shoulders
        val rx = min(w, h) * (0.28f + (1f - blurStrength) * 0.14f)
        val ry = rx * 1.48f
        val inner = 0.62f
        val outer = 1.42f

        for (y in 0 until h) {
            val dy = (y - cy) / ry
            val dy2 = dy * dy
            val row = y * w
            for (x in 0 until w) {
                val dx = (x - cx) / rx
                val dist = sqrt(dx * dx + dy2)
                val mask = when {
                    dist <= inner -> 0f
                    dist >= outer -> blurStrength.coerceIn(0f, 0.94f)
                    else -> {
                        val t = (dist - inner) / (outer - inner)
                        // Smooth cubic falloff
                        (t * t * (3f - 2f * t)) * blurStrength
                    }
                }
                val i = row + x
                if (mask >= 0.98f) {
                    sharpPx[i] = blurPx[i]
                } else if (mask > 0.01f) {
                    val s = sharpPx[i]
                    val b = blurPx[i]
                    val inv = 1f - mask
                    val rr = (((s shr 16) and 0xFF) * inv + ((b shr 16) and 0xFF) * mask).roundToInt()
                    val gg = (((s shr 8) and 0xFF) * inv + ((b shr 8) and 0xFF) * mask).roundToInt()
                    val bb = ((s and 0xFF) * inv + (b and 0xFF) * mask).roundToInt()
                    sharpPx[i] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
                }
            }
        }
        out.setPixels(sharpPx, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Applies iPhone-style Portrait Lighting modes:
     * Natural, Studio, Contour, Stage, Stage Mono, High-Key Mono.
     */
    private fun applyPortraitLighting(
        bitmap: Bitmap,
        lighting: PortraitLightingMode,
        focusXNorm: Float,
        focusYNorm: Float
    ): Bitmap {
        if (lighting == PortraitLightingMode.NATURAL) return bitmap
        val w = bitmap.width
        val h = bitmap.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val cm = ColorMatrix()
        when (lighting) {
            PortraitLightingMode.NATURAL -> Unit
            PortraitLightingMode.STUDIO -> {
                // Bright clean studio fill light + slight warm flattering skin tone
                cm.set(floatArrayOf(
                    1.08f, 0f, 0f, 0f, 10f,
                    0f, 1.05f, 0f, 0f, 8f,
                    0f, 0f, 1.03f, 0f, 6f,
                    0f, 0f, 0f, 1f, 0f
                ))
            }
            PortraitLightingMode.CONTOUR -> {
                // Sculpted dramatic contrast
                val c = 1.24f
                val t = (-0.5f * c + 0.5f) * 255f - 6f
                cm.set(floatArrayOf(
                    c, 0f, 0f, 0f, t + 4f,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t - 4f,
                    0f, 0f, 0f, 1f, 0f
                ))
            }
            PortraitLightingMode.STAGE -> {
                val c = 1.18f
                val t = (-0.5f * c + 0.5f) * 255f + 4f
                cm.set(floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                ))
            }
            PortraitLightingMode.STAGE_MONO -> {
                cm.setSaturation(0f)
                val c = 1.32f
                val t = (-0.5f * c + 0.5f) * 255f + 2f
                cm.postConcat(ColorMatrix(floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )))
            }
            PortraitLightingMode.HIGH_KEY_MONO -> {
                cm.setSaturation(0f)
                val c = 1.18f
                val t = (-0.5f * c + 0.5f) * 255f + 26f
                cm.postConcat(ColorMatrix(floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )))
            }
        }

        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(bitmap, 0f, 0f, paint)

        val cx = w * focusXNorm.coerceIn(0.25f, 0.75f)
        val cy = h * focusYNorm.coerceIn(0.22f, 0.65f)
        val radius = min(w, h) * 0.78f

        when (lighting) {
            PortraitLightingMode.STUDIO -> {
                // Soft key-light glow on subject
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx, cy, radius * 0.85f,
                        intArrayOf(Color.argb(36, 255, 248, 236), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            }
            PortraitLightingMode.CONTOUR -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx, cy, radius * 1.15f,
                        intArrayOf(Color.TRANSPARENT, Color.argb(128, 0, 0, 0)),
                        floatArrayOf(0.38f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            }
            PortraitLightingMode.STAGE, PortraitLightingMode.STAGE_MONO -> {
                // Dramatic studio black spotlight background
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx, cy, radius * 0.78f,
                        intArrayOf(Color.TRANSPARENT, Color.argb(235, 0, 0, 0), Color.rgb(0, 0, 0)),
                        floatArrayOf(0.45f, 0.82f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            }
            PortraitLightingMode.HIGH_KEY_MONO -> {
                // Clean airy white studio backdrop fade
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx, cy, radius * 0.85f,
                        intArrayOf(Color.TRANSPARENT, Color.argb(210, 245, 245, 247), Color.rgb(250, 250, 252)),
                        floatArrayOf(0.45f, 0.86f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            }
            PortraitLightingMode.NATURAL -> Unit
        }
        return out
    }

    /**
     * Fast two-pass separable box blur approximation for silky creamy bokeh.
     */
    private fun fastStackBlur(src: Bitmap, radius: Int): Bitmap {
        val w = src.width
        val h = src.height
        val pix = IntArray(w * h)
        val tmp = IntArray(w * h)
        src.getPixels(pix, 0, w, 0, 0, w, h)
        val r = radius.coerceIn(1, 16)
        val div = r * 2 + 1

        repeat(2) {
            // Horizontal pass
            for (y in 0 until h) {
                var sumR = 0
                var sumG = 0
                var sumB = 0
                val row = y * w
                for (dx in -r..r) {
                    val c = pix[row + dx.coerceIn(0, w - 1)]
                    sumR += (c shr 16) and 0xFF
                    sumG += (c shr 8) and 0xFF
                    sumB += c and 0xFF
                }
                for (x in 0 until w) {
                    tmp[row + x] = (0xFF shl 24) or ((sumR / div) shl 16) or ((sumG / div) shl 8) or (sumB / div)
                    val outIdx = (x - r).coerceIn(0, w - 1)
                    val inIdx = (x + r + 1).coerceIn(0, w - 1)
                    val cOut = pix[row + outIdx]
                    val cIn = pix[row + inIdx]
                    sumR += ((cIn shr 16) and 0xFF) - ((cOut shr 16) and 0xFF)
                    sumG += ((cIn shr 8) and 0xFF) - ((cOut shr 8) and 0xFF)
                    sumB += (cIn and 0xFF) - (cOut and 0xFF)
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                var sumR = 0
                var sumG = 0
                var sumB = 0
                for (dy in -r..r) {
                    val c = tmp[dy.coerceIn(0, h - 1) * w + x]
                    sumR += (c shr 16) and 0xFF
                    sumG += (c shr 8) and 0xFF
                    sumB += c and 0xFF
                }
                for (y in 0 until h) {
                    pix[y * w + x] = (0xFF shl 24) or ((sumR / div) shl 16) or ((sumG / div) shl 8) or (sumB / div)
                    val outY = (y - r).coerceIn(0, h - 1)
                    val inY = (y + r + 1).coerceIn(0, h - 1)
                    val cOut = tmp[outY * w + x]
                    val cIn = tmp[inY * w + x]
                    sumR += ((cIn shr 16) and 0xFF) - ((cOut shr 16) and 0xFF)
                    sumG += ((cIn shr 8) and 0xFF) - ((cOut shr 8) and 0xFF)
                    sumB += (cIn and 0xFF) - (cOut and 0xFF)
                }
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pix, 0, w, 0, 0, w, h)
        return out
    }
}
