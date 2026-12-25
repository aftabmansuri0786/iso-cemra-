package com.example.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.example.data.AutoEnhanceLevel
import com.example.data.PortraitLightingMode
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * High-quality on-device Kotlin image enhancement & Optical Blur Lens processor:
 * - YCbCr Chroma Noise Reduction (eliminates color speckles in shadows & skin)
 * - Adaptive 1st..99th percentile auto-levels + shadow lift + highlight roll-off + S-curve
 * - Gentle Gray-World auto white balance cast correction
 * - Smart skin-safe vibrance & anti-halo micro-detail unsharp mask
 * - Silky 3-pass separable optical bokeh depth-blur (f/1.4..f/16) with specular highlight pop
 * - Live lightweight viewfinder blur frame generator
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
                val t = (ln(fStop.toDouble()) - ln(1.4)) / (ln(16.0) - ln(1.4))
                (1.0 - t).toFloat().coerceIn(0f, 1f)
            }
        }
    }

    /**
     * Generates a silky, tiny blurred bitmap for live real-time viewfinder bokeh overlay.
     * Caller can mask out the sharp center subject so the camera preview runs at full frame rate.
     */
    fun createLiveBlurPreview(source: Bitmap, blurStrength: Float): Bitmap {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return source
        val safeSrc = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            source.config == Bitmap.Config.HARDWARE
        ) {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: return source
        } else {
            source
        }
        val clamped = blurStrength.coerceIn(0.15f, 1f)
        val radius = (3 + (clamped * 7f).roundToInt()).coerceIn(3, 10)
        val blurred = fastGaussianApproxBlur(safeSrc, radius = radius, passes = 2)
        if (safeSrc !== source && safeSrc !== blurred && !safeSrc.isRecycled) {
            safeSrc.recycle()
        }
        return blurred
    }

    /**
     * Applies real optical background bokeh directly to a Bitmap (used by Photo Editor Depth Blur slider).
     */
    fun applyQuickBokeh(
        source: Bitmap,
        blurStrength: Float,
        focusNormalizedX: Float = 0.5f,
        focusNormalizedY: Float = 0.45f
    ): Bitmap {
        val strength = blurStrength.coerceIn(0f, 1f)
        if (strength <= 0.04f) return source
        return applyPortraitBokeh(
            sharp = source,
            blurStrength = strength,
            focusXNorm = focusNormalizedX,
            focusYNorm = focusNormalizedY
        )
    }

    /**
     * Runs the complete high-quality enhancement + blur lens + Portrait Lighting pipeline.
     */
    fun process(
        source: Bitmap,
        autoEnhance: Boolean,
        enhanceLevel: AutoEnhanceLevel = if (autoEnhance) AutoEnhanceLevel.CLEAN_HD else AutoEnhanceLevel.OFF,
        isPortrait: Boolean = false,
        applyBlurLens: Boolean = isPortrait,
        portraitLighting: PortraitLightingMode = PortraitLightingMode.NATURAL,
        apertureFStop: Float = 2.0f,
        retouchStrength: Float = 0.35f,
        focusNormalizedX: Float = 0.5f,
        focusNormalizedY: Float = 0.42f
    ): Bitmap {
        val effectiveEnhance = if (!autoEnhance) AutoEnhanceLevel.OFF else enhanceLevel
        val work = source.copy(Bitmap.Config.ARGB_8888, true)
        val w = work.width
        val h = work.height
        val total = w * h
        val pixels = IntArray(total)
        work.getPixels(pixels, 0, w, 0, 0, w, h)

        val isUltra = effectiveEnhance == AutoEnhanceLevel.ULTRA
        val doEnhance = effectiveEnhance != AutoEnhanceLevel.OFF

        // 1. Chroma noise reduction FIRST so color blotches don't get amplified by contrast or sharpening
        if ((doEnhance || isPortrait) && total <= 25_000_000) {
            val chromaStrength = when {
                isUltra -> 0.80f
                doEnhance && isPortrait -> 0.68f
                doEnhance -> 0.52f
                else -> (retouchStrength * 0.6f).coerceIn(0f, 0.5f)
            }
            if (chromaStrength > 0.05f) {
                applyChromaDenoiseInPlace(pixels, w, h, chromaStrength)
            }
        }

        // 2. HDR+ Adaptive Dynamic Range (masked shadow-only lift + highlight recovery + sky-blue preservation)
        if (doEnhance) {
            applyAutoEnhanceInPlace(pixels, w, h, ultra = isUltra)
        }

        // 3. Edge-preserving bilateral-lite luma denoise (clean flat areas & skin, razor sharp edges)
        val cleanStrength = when {
            isUltra && isPortrait -> max(0.42f, retouchStrength)
            isUltra -> 0.30f
            isPortrait && doEnhance -> max(0.30f, retouchStrength)
            isPortrait -> retouchStrength
            doEnhance -> 0.20f
            else -> 0f
        }
        if (cleanStrength > 0.05f && total <= 25_000_000) {
            applyEdgePreservingDenoiseInPlace(pixels, w, h, cleanStrength)
        }

        // 4. Multi-scale Clarity (local micro-contrast) for true 3D concrete/foliage/sand depth like LMC iPhone Effect
        if ((doEnhance || isPortrait) && total <= 25_000_000) {
            val clarityAmt = when {
                isUltra -> 0.42f
                doEnhance -> 0.28f
                else -> 0.16f
            }
            applyMicroContrastClarityInPlace(pixels, w, h, clarityAmt)
        }

        // 5. Anti-halo fine micro-detail unsharp mask (crisp leaves, wires, eyes, hair without halos)
        val sharpAmount = when {
            isUltra -> 0.64f
            doEnhance -> 0.46f
            isPortrait || applyBlurLens -> 0.28f
            else -> 0f
        }
        if (sharpAmount > 0.05f && total <= 25_000_000) {
            applyUnsharpMaskAntiHaloInPlace(pixels, w, h, sharpAmount)
        }

        work.setPixels(pixels, 0, w, 0, 0, w, h)

        // 5. Creamy Optical Bokeh Depth Blur (Portrait mode OR Blur Lens active in Photo/Pro mode)
        val blurStrength = if (applyBlurLens) apertureToBlurStrength(apertureFStop) else 0f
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

        // 6. Portrait Lighting (only when in Portrait Mode)
        val out = if (isPortrait && portraitLighting != PortraitLightingMode.NATURAL) {
            applyPortraitLighting(
                bitmap = withBokeh,
                lighting = portraitLighting,
                focusXNorm = focusNormalizedX,
                focusYNorm = focusNormalizedY
            )
        } else {
            withBokeh
        }

        if (withBokeh !== work && withBokeh !== out) withBokeh.recycle()
        if (out !== work) work.recycle()
        return out
    }

    /**
     * Smooths chrominance (Cb/Cr color noise) using a fast box window while leaving sharp luminance
     * edges untouched. Dramatically cleans night/indoor photos and portrait skin tones!
     */
    private fun applyChromaDenoiseInPlace(pixels: IntArray, w: Int, h: Int, strength: Float) {
        val total = w * h
        val blend = strength.coerceIn(0f, 0.88f)
        val yArr = IntArray(total)
        val uArr = IntArray(total)
        val vArr = IntArray(total)

        for (i in 0 until total) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            yArr[i] = (77 * r + 150 * g + 29 * b) shr 8
            uArr[i] = ((-43 * r - 85 * g + 128 * b) shr 8) + 128
            vArr[i] = ((128 * r - 107 * g - 21 * b) shr 8) + 128
        }

        // Smooth Cb/Cr on a 2px-stepped 3x3 cross for speed + wide color-noise elimination
        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                val i = row + x
                val cy = yArr[i]
                // Only merge chroma from neighbors with similar luminance to prevent color bleeding across edges
                var sumU = uArr[i] * 2
                var sumV = vArr[i] * 2
                var weight = 2
                val offsets = intArrayOf(i - 2, i + 2, i - w * 2, i + w * 2, i - 1, i + 1, i - w, i + w)
                for (ni in offsets) {
                    if (abs(yArr[ni] - cy) < 34) {
                        sumU += uArr[ni]
                        sumV += vArr[ni]
                        weight++
                    }
                }
                val nu = (uArr[i] + ((sumU / weight) - uArr[i]) * blend).roundToInt() - 128
                val nv = (vArr[i] + ((sumV / weight) - vArr[i]) * blend).roundToInt() - 128

                val r = (cy + ((359 * nv) shr 8)).coerceIn(0, 255)
                val g = (cy - ((88 * nu + 183 * nv) shr 8)).coerceIn(0, 255)
                val b = (cy + ((454 * nu) shr 8)).coerceIn(0, 255)
                pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    /**
     * HDR+ Adaptive Auto Enhance:
     * - Measures top-region brightness & clipped highlight ratio to detect bright outdoor/sky scenes
     * - Lifts ONLY dark shadows using a smooth (1-n)^2.3 mask (never blows out bright sky or walls!)
     * - Compresses bright highlights smoothly (filmic shoulder roll-off) to keep rich blue sky & concrete detail
     * - Gently restores cool cerulean depth in pale overcast/bright outdoor skies
     * - Balanced subtle AWB + skin-safe smart vibrance
     */
    private fun applyAutoEnhanceInPlace(pixels: IntArray, w: Int, h: Int, ultra: Boolean) {
        val total = w * h
        val step = max(1, total / 36_000)
        val lumaHist = IntArray(256)
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var samples = 0
        var brightCount = 0
        var topLumaSum = 0.0
        var topCount = 0
        val topCutoff = (h * 0.32f).toInt().coerceAtLeast(1) * w

        var i = 0
        while (i < total) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val y = ((77 * r + 150 * g + 29 * b) shr 8).coerceIn(0, 255)
            lumaHist[y]++
            if (y >= 232) brightCount++
            if (i < topCutoff) {
                topLumaSum += y
                topCount++
            }
            sumR += r
            sumG += g
            sumB += b
            samples++
            i += step
        }

        if (samples < 16) return

        val clippedRatio = brightCount.toFloat() / samples.toFloat()
        val topAvgLuma = if (topCount > 0) (topLumaSum / topCount).toFloat() else 128f
        val isBrightOutdoor = clippedRatio > 0.035f || topAvgLuma > 182f

        val lowTarget = (samples * if (ultra) 0.012f else 0.008f).toInt()
        var acc = 0
        var low = 0
        for (v in 0..255) {
            acc += lumaHist[v]
            if (acc >= lowTarget) {
                low = v
                break
            }
        }

        // Never subtract a high black point that crushes dark shadows under roofs/trees!
        val safeLow = if (isBrightOutdoor) {
            (low - 18).coerceIn(0, 6)
        } else {
            (low - 10).coerceIn(0, if (ultra) 16 else 12)
        }
        val span = (255 - safeLow).coerceAtLeast(235).toFloat()

        val avgLuma = ((sumR * 0.299 + sumG * 0.587 + sumB * 0.114) / samples).toFloat()
        // Shadow-only lift strength (opens dark undersides of roofs & indoor shadows without touching sky!)
        val shadowLiftAmt = when {
            isBrightOutdoor -> if (ultra) 0.58f else 0.42f
            avgLuma < 120f -> ((140f - avgLuma) / if (ultra) 165f else 210f).coerceIn(0.16f, if (ultra) 0.54f else 0.38f)
            else -> if (ultra) 0.30f else 0.20f
        }
        // Highlight recovery pull-down (stronger when outdoor sky threatens to clip!)
        val highlightPull = when {
            clippedRatio > 0.08f -> if (ultra) 0.36f else 0.28f
            isBrightOutdoor -> if (ultra) 0.28f else 0.21f
            else -> if (ultra) 0.14f else 0.10f
        }
        val sMix = if (ultra) 0.18f else 0.12f

        val lut = IntArray(256)
        for (v in 0..255) {
            var n = ((v - safeLow) / span).coerceIn(0f, 1f)
            // 1. Masked shadow-only lift: strong in shadows (n < 0.35), ~ZERO in bright sky (n > 0.65)!
            val shadowMask = (1f - n).pow(2.2f)
            n = (n + shadowMask * n.pow(0.55f) * shadowLiftAmt * 0.72f).coerceIn(0f, 1f)
            // 2. Filmic highlight recovery shoulder: pulls bright sky & sunlit concrete down safely
            if (n > 0.58f) {
                val t = (n - 0.58f) / 0.42f
                val pull = t * t * highlightPull * 0.42f
                n = (n - pull).coerceIn(0f, 1f)
            }
            // 3. Gentle S-curve midtone snap
            val s = n * n * (3f - 2f * n)
            n = (n * (1f - sMix) + s * sMix).coerceIn(0f, 1f)
            lut[v] = (n * 255f).roundToInt().coerceIn(0, 255)
        }

        val avgR = (sumR / samples).coerceAtLeast(1.0)
        val avgG = (sumG / samples).coerceAtLeast(1.0)
        val avgB = (sumB / samples).coerceAtLeast(1.0)
        val gray = (avgR + avgG + avgB) / 3.0
        // Keep AWB restrained on outdoor daylight scenes so sky stays crisp blue & sunlight stays natural
        val wbStrength = if (isBrightOutdoor) 0.14 else if (ultra) 0.28 else 0.20
        val gainR = (1.0 + ((gray / avgR) - 1.0) * wbStrength).toFloat().coerceIn(0.93f, 1.07f)
        val gainG = (1.0 + ((gray / avgG) - 1.0) * wbStrength).toFloat().coerceIn(0.95f, 1.05f)
        val gainB = (1.0 + ((gray / avgB) - 1.0) * wbStrength).toFloat().coerceIn(0.93f, 1.10f)
        val vibScale = if (ultra) 0.34f else 0.22f
        val skyRecover = if (isBrightOutdoor) (if (ultra) 0.28f else 0.18f) else 0f

        for (idx in 0 until total) {
            val c = pixels[idx]
            var r = lut[(((c shr 16) and 0xFF) * gainR).roundToInt().coerceIn(0, 255)].toFloat()
            var g = lut[(((c shr 8) and 0xFF) * gainG).roundToInt().coerceIn(0, 255)].toFloat()
            var b = lut[((c and 0xFF) * gainB).roundToInt().coerceIn(0, 255)].toFloat()

            // Natural blue sky recovery: deepen washed-out bright sky pixels gently toward crisp cerulean
            if (skyRecover > 0f && idx < (total * 0.65f).toInt()) {
                val lum = 0.299f * r + 0.587f * g + 0.114f * b
                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val sat = if (maxC > 1f) (maxC - minC) / maxC else 0f
                if (lum > 148f && b >= r - 6f && b >= g - 12f && sat < 0.55f) {
                    val skyWeight = (((lum - 148f) / 100f).coerceIn(0f, 1f)) *
                        ((0.55f - sat) / 0.55f) *
                        (1f - (idx.toFloat() / (total * 0.65f))).coerceIn(0f, 1f) *
                        skyRecover
                    r *= (1f - skyWeight * 0.55f)
                    g *= (1f - skyWeight * 0.22f)
                    b = (b + skyWeight * 16f).coerceIn(0f, 255f)
                }
            }

            // Smart vibrance boosts muted tones more than skin/already vivid hues
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val sat = if (maxC > 1f) (maxC - minC) / maxC else 0f
            val vibAmt = (1f - sat) * vibScale
            val avg = (r + g + b) / 3f

            val rf = (r + (r - avg) * vibAmt).roundToInt().coerceIn(0, 255)
            val gf = (g + (g - avg) * vibAmt).roundToInt().coerceIn(0, 255)
            val bf = (b + (b - avg) * vibAmt).roundToInt().coerceIn(0, 255)
            pixels[idx] = (0xFF shl 24) or (rf shl 16) or (gf shl 8) or bf
        }
    }

    /**
     * Fast 1/4-resolution separable local-contrast (Clarity) enhancer.
     * Adds crisp 3D depth to concrete blocks, tree leaves, sand pebbles, and textures without OOM or halos.
     */
    private fun applyMicroContrastClarityInPlace(pixels: IntArray, w: Int, h: Int, amount: Float) {
        if (w < 16 || h < 16 || amount <= 0.02f) return
        val sw = max(4, w / 4)
        val sh = max(4, h / 4)
        val small = FloatArray(sw * sh)
        val tmp = FloatArray(sw * sh)

        for (sy in 0 until sh) {
            val y = ((sy * h) / sh).coerceIn(0, h - 1)
            val srcRow = y * w
            val dstRow = sy * sw
            for (sx in 0 until sw) {
                val x = ((sx * w) / sw).coerceIn(0, w - 1)
                val c = pixels[srcRow + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                small[dstRow + sx] = 0.299f * r + 0.587f * g + 0.114f * b
            }
        }

        // Separable box blur radius 3 on 1/4-res (~radius 12px at full 12.5MP resolution!)
        val r = 3
        val div = (r * 2 + 1).toFloat()
        for (sy in 0 until sh) {
            val row = sy * sw
            var sum = 0f
            for (dx in -r..r) sum += small[row + dx.coerceIn(0, sw - 1)]
            for (sx in 0 until sw) {
                tmp[row + sx] = sum / div
                sum += small[row + (sx + r + 1).coerceIn(0, sw - 1)] - small[row + (sx - r).coerceIn(0, sw - 1)]
            }
        }
        for (sx in 0 until sw) {
            var sum = 0f
            for (dy in -r..r) sum += tmp[dy.coerceIn(0, sh - 1) * sw + sx]
            for (sy in 0 until sh) {
                small[sy * sw + sx] = sum / div
                sum += tmp[(sy + r + 1).coerceIn(0, sh - 1) * sw + sx] - tmp[(sy - r).coerceIn(0, sh - 1) * sw + sx]
            }
        }

        val maxPush = 24f
        for (y in 0 until h) {
            val fy = (y.toFloat() / h) * (sh - 1)
            val sy0 = fy.toInt().coerceIn(0, sh - 1)
            val sy1 = min(sy0 + 1, sh - 1)
            val wy = fy - sy0
            val r0 = sy0 * sw
            val r1 = sy1 * sw
            val pRow = y * w
            for (x in 0 until w) {
                val fx = (x.toFloat() / w) * (sw - 1)
                val sx0 = fx.toInt().coerceIn(0, sw - 1)
                val sx1 = min(sx0 + 1, sw - 1)
                val wx = fx - sx0

                val top = small[r0 + sx0] * (1f - wx) + small[r0 + sx1] * wx
                val bot = small[r1 + sx0] * (1f - wx) + small[r1 + sx1] * wx
                val localMean = top * (1f - wy) + bot * wy

                val c = pixels[pRow + x]
                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF
                val luma = 0.299f * cr + 0.587f * cg + 0.114f * cb

                // Midtone weighting avoids ringing on deep shadows or clipped skies
                val midMask = (4f * (luma / 255f) * (1f - luma / 255f)).coerceIn(0f, 1f)
                val delta = ((luma - localMean) * amount * (0.45f + 0.55f * midMask))
                    .coerceIn(-maxPush, maxPush)
                if (abs(delta) > 0.5f) {
                    val nr = (cr + delta).roundToInt().coerceIn(0, 255)
                    val ng = (cg + delta).roundToInt().coerceIn(0, 255)
                    val nb = (cb + delta).roundToInt().coerceIn(0, 255)
                    pixels[pRow + x] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
                }
            }
        }
    }

    /**
     * Fast edge-preserving bilateral-lite smoothing across 8 neighbors.
     * Removes grain in flat areas (skin, skies, dark walls) while keeping eyes/hair razor sharp.
     */
    private fun applyEdgePreservingDenoiseInPlace(pixels: IntArray, w: Int, h: Int, strength: Float) {
        val threshold = (20f + strength * 30f).roundToInt()
        val copy = pixels.copyOf()
        val blend = (strength * 0.72f).coerceIn(0f, 0.72f)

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

                val nOffsets = intArrayOf(i - 1, i + 1, i - w, i + w, i - w - 1, i + w + 1)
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
     * Anti-halo luminance-aware unsharp mask: sharpens true fine edges while clamping overshoot
     * so portraits, foliage, and text look clean DSLR-sharp without glowing halos.
     */
    private fun applyUnsharpMaskAntiHaloInPlace(pixels: IntArray, w: Int, h: Int, amount: Float) {
        val copy = pixels.copyOf()
        val maxDelta = 28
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
                if (abs(dr) + abs(dg) + abs(db) > 12) {
                    val pushR = (dr * amount).roundToInt().coerceIn(-maxDelta, maxDelta)
                    val pushG = (dg * amount).roundToInt().coerceIn(-maxDelta, maxDelta)
                    val pushB = (db * amount).roundToInt().coerceIn(-maxDelta, maxDelta)
                    val outR = (cr + pushR).coerceIn(0, 255)
                    val outG = (cg + pushG).coerceIn(0, 255)
                    val outB = (cb + pushB).coerceIn(0, 255)
                    pixels[i] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
                }
            }
        }
    }

    /**
     * Silky 3-pass optical bokeh depth blur centered at the user's focus subject.
     * Boosts bright specular background lights slightly to emulate real f/1.4..f/2.8 aperture blades.
     */
    private fun applyPortraitBokeh(
        sharp: Bitmap,
        blurStrength: Float,
        focusXNorm: Float,
        focusYNorm: Float
    ): Bitmap {
        val w = sharp.width
        val h = sharp.height
        val scaleDiv = (4 + (blurStrength * 11f).roundToInt()).coerceIn(4, 15)
        val bw = max(36, w / scaleDiv)
        val bh = max(36, h / scaleDiv)

        val tiny = Bitmap.createScaledBitmap(sharp, bw, bh, true)
        val blurredSmall = fastGaussianApproxBlur(
            src = tiny,
            radius = (3 + (blurStrength * 7f).roundToInt()).coerceIn(3, 10),
            passes = 3
        )
        val blurredFull = Bitmap.createScaledBitmap(blurredSmall, w, h, true)
        if (tiny !== blurredSmall) tiny.recycle()
        if (blurredSmall !== blurredFull) blurredSmall.recycle()

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val sharpPx = IntArray(w * h)
        val blurPx = IntArray(w * h)
        sharp.getPixels(sharpPx, 0, w, 0, 0, w, h)
        blurredFull.getPixels(blurPx, 0, w, 0, 0, w, h)
        blurredFull.recycle()

        val cx = w * focusXNorm.coerceIn(0.18f, 0.82f)
        val cy = h * focusYNorm.coerceIn(0.18f, 0.74f)
        val rx = min(w, h) * (0.26f + (1f - blurStrength) * 0.16f)
        val ry = rx * 1.46f
        val inner = 0.58f
        val outer = 1.38f

        // Write blended pixels directly into sharpPx to avoid allocating a third full-res IntArray
        val highlightPop = blurStrength > 0.45f
        for (y in 0 until h) {
            val dy = (y - cy) / ry
            val dy2 = dy * dy
            val row = y * w
            for (x in 0 until w) {
                val dx = (x - cx) / rx
                val dist = sqrt(dx * dx + dy2)
                val mask = when {
                    dist <= inner -> 0f
                    dist >= outer -> blurStrength.coerceIn(0f, 0.96f)
                    else -> {
                        val t = (dist - inner) / (outer - inner)
                        (t * t * (3f - 2f * t)) * blurStrength
                    }
                }
                if (mask > 0.01f) {
                    val i = row + x
                    val b = blurPx[i]
                    var br = (b shr 16) and 0xFF
                    var bg = (b shr 8) and 0xFF
                    var bb = b and 0xFF
                    // Gentle dreamy bokeh highlight bloom on bright background points
                    if (highlightPop) {
                        val bl = (br + bg + bb) / 3
                        if (bl > 205) {
                            val boost = 1f + (mask * 0.09f)
                            br = (br * boost).roundToInt().coerceAtMost(255)
                            bg = (bg * boost).roundToInt().coerceAtMost(255)
                            bb = (bb * boost).roundToInt().coerceAtMost(255)
                        }
                    }
                    if (mask >= 0.98f) {
                        sharpPx[i] = (0xFF shl 24) or (br shl 16) or (bg shl 8) or bb
                    } else {
                        val s = sharpPx[i]
                        val inv = 1f - mask
                        val rr = (((s shr 16) and 0xFF) * inv + br * mask).roundToInt().coerceIn(0, 255)
                        val gg = (((s shr 8) and 0xFF) * inv + bg * mask).roundToInt().coerceIn(0, 255)
                        val bbf = ((s and 0xFF) * inv + bb * mask).roundToInt().coerceIn(0, 255)
                        sharpPx[i] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bbf
                    }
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
                cm.set(
                    floatArrayOf(
                        1.08f, 0f, 0f, 0f, 10f,
                        0f, 1.05f, 0f, 0f, 8f,
                        0f, 0f, 1.03f, 0f, 6f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            PortraitLightingMode.CONTOUR -> {
                val c = 1.24f
                val t = (-0.5f * c + 0.5f) * 255f - 6f
                cm.set(
                    floatArrayOf(
                        c, 0f, 0f, 0f, t + 4f,
                        0f, c, 0f, 0f, t,
                        0f, 0f, c, 0f, t - 4f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            PortraitLightingMode.STAGE -> {
                val c = 1.18f
                val t = (-0.5f * c + 0.5f) * 255f + 4f
                cm.set(
                    floatArrayOf(
                        c, 0f, 0f, 0f, t,
                        0f, c, 0f, 0f, t,
                        0f, 0f, c, 0f, t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            PortraitLightingMode.STAGE_MONO -> {
                cm.setSaturation(0f)
                val c = 1.32f
                val t = (-0.5f * c + 0.5f) * 255f + 2f
                cm.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            c, 0f, 0f, 0f, t,
                            0f, c, 0f, 0f, t,
                            0f, 0f, c, 0f, t,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            PortraitLightingMode.HIGH_KEY_MONO -> {
                cm.setSaturation(0f)
                val c = 1.18f
                val t = (-0.5f * c + 0.5f) * 255f + 26f
                cm.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            c, 0f, 0f, 0f, t,
                            0f, c, 0f, 0f, t,
                            0f, 0f, c, 0f, t,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
        }

        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(bitmap, 0f, 0f, paint)

        val cx = w * focusXNorm.coerceIn(0.25f, 0.75f)
        val cy = h * focusYNorm.coerceIn(0.22f, 0.65f)
        val radius = min(w, h) * 0.78f

        when (lighting) {
            PortraitLightingMode.STUDIO -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx, cy, radius * 0.85f,
                        intArrayOf(Color.argb(38, 255, 248, 236), Color.TRANSPARENT),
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
     * Fast multi-pass separable box blur (3 passes approximate a smooth Gaussian curve for silky bokeh).
     */
    private fun fastGaussianApproxBlur(src: Bitmap, radius: Int, passes: Int = 3): Bitmap {
        if (src.isRecycled || src.width <= 0 || src.height <= 0) return src
        val w = src.width
        val h = src.height
        val pix = IntArray(w * h)
        val tmp = IntArray(w * h)
        src.getPixels(pix, 0, w, 0, 0, w, h)
        val r = radius.coerceIn(1, 16)
        val div = r * 2 + 1

        repeat(passes.coerceIn(1, 4)) {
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
                    val cOut = pix[row + (x - r).coerceIn(0, w - 1)]
                    val cIn = pix[row + (x + r + 1).coerceIn(0, w - 1)]
                    sumR += ((cIn shr 16) and 0xFF) - ((cOut shr 16) and 0xFF)
                    sumG += ((cIn shr 8) and 0xFF) - ((cOut shr 8) and 0xFF)
                    sumB += (cIn and 0xFF) - (cOut and 0xFF)
                }
            }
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
                    val cOut = tmp[(y - r).coerceIn(0, h - 1) * w + x]
                    val cIn = tmp[(y + r + 1).coerceIn(0, h - 1) * w + x]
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
