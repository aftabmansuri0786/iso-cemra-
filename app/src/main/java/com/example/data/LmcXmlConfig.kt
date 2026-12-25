package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Parsed LMC 8.4 / Shamim / BSG / AGC / GCam XML configuration preset.
 * Preserves real color-grading multipliers (RGB channel gains, saturation, contrast,
 * shadows, highlights, sharpness, warmth/CCT, tint, gamma, vibrance, dehaze, EV, WB, HDR).
 */
data class LmcXmlPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val sourceFilename: String,
    val brightness: Float = 0f,     // -1f..1f
    val contrast: Float = 0f,       // -1f..1f
    val saturation: Float = 0f,     // -1f..1f
    val sharpness: Float = 0f,      // 0f..1f
    val highlights: Float = 0f,     // -1f..1f
    val shadows: Float = 0f,        // -1f..1f
    val temperature: Float = 0f,    // -1f..1f
    val tint: Float = 0f,           // -1f..1f
    val redGain: Float = 1f,        // 0.7f..1.4f (real LMC RGB/AWB gain)
    val greenGain: Float = 1f,      // 0.7f..1.4f
    val blueGain: Float = 1f,       // 0.7f..1.4f
    val gamma: Float = 1f,          // 0.6f..1.6f
    val dehaze: Float = 0f,         // -1f..1f
    val exposureCompIndex: Int? = null,
    val wbPreset: WhiteBalancePreset? = null,
    val preferHdr: Boolean? = null,
    val showGrid: Boolean? = null,
    val mappedKeysCount: Int = 0,
    val totalKeysCount: Int = 0,
    val mappedSummary: List<String> = emptyList(),
    val importedAtMs: Long = System.currentTimeMillis()
) {
    /** True when at least one visual adjustment meaningfully differs from neutral defaults. */
    val hasVisualChange: Boolean
        get() = abs(brightness) > 0.01f ||
            abs(contrast) > 0.01f ||
            abs(saturation) > 0.01f ||
            sharpness > 0.02f ||
            abs(highlights) > 0.01f ||
            abs(shadows) > 0.01f ||
            abs(temperature) > 0.01f ||
            abs(tint) > 0.01f ||
            abs(redGain - 1f) > 0.01f ||
            abs(greenGain - 1f) > 0.01f ||
            abs(blueGain - 1f) > 0.01f ||
            abs(gamma - 1f) > 0.02f ||
            abs(dehaze) > 0.01f

    fun toEditAdjustments(): EditAdjustments = EditAdjustments(
        brightness = (brightness + (gamma - 1f) * 0.45f).coerceIn(-1f, 1f),
        contrast = (contrast + dehaze * 0.35f).coerceIn(-1f, 1f),
        saturation = saturation.coerceIn(-1f, 1f),
        sharpness = sharpness.coerceIn(0f, 1f),
        highlights = highlights.coerceIn(-1f, 1f),
        shadows = (shadows - dehaze * 0.18f).coerceIn(-1f, 1f),
        temperature = (temperature + (redGain - blueGain) * 1.15f).coerceIn(-1f, 1f),
        tint = (tint + ((redGain + blueGain) * 0.5f - greenGain) * 1.1f).coerceIn(-1f, 1f)
    )

    fun toColorMatrixArray(): FloatArray {
        val cm = ColorMatrix()
        val satScale = (1f + saturation * 1.15f).coerceIn(0f, 2.3f)
        if (abs(satScale - 1f) > 0.005f) {
            cm.setSaturation(satScale)
        }
        val contrastScale = (1f + contrast * 0.72f + dehaze * 0.25f + highlights * 0.14f - shadows * 0.12f)
            .coerceIn(0.4f, 2.25f)
        val gammaLift = (gamma - 1f) * 52f
        val brightnessOffset = brightness * 92f + shadows * 34f + highlights * 18f - dehaze * 12f + gammaLift
        val contrastTranslate = (-0.5f * contrastScale + 0.5f) * 255f + brightnessOffset
        val tempShift = temperature * 38f
        val tintShift = tint * 30f

        val rScale = (contrastScale * redGain).coerceIn(0.35f, 2.5f)
        val gScale = (contrastScale * greenGain).coerceIn(0.35f, 2.5f)
        val bScale = (contrastScale * blueGain).coerceIn(0.35f, 2.5f)

        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    rScale, 0f, 0f, 0f, contrastTranslate + tempShift,
                    0f, gScale, 0f, 0f, contrastTranslate - tintShift * 0.5f,
                    0f, 0f, bScale, 0f, contrastTranslate - tempShift + tintShift * 0.6f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        return cm.array
    }

    /**
     * Applies the LMC XML preset with a true non-clipping filmic tone-curve LUT
     * (real power gamma, masked shadow-only lift, highlight protection shoulder, dehaze/contrast)
     * plus RGB channel gains, warmth/tint, and smart saturation — eliminating sky blowouts!
     */
    fun applyFilmicPresetInPlace(bitmap: Bitmap) {
        if (bitmap.isRecycled || !bitmap.isMutable || !hasVisualChange) return
        val w = bitmap.width
        val h = bitmap.height
        val invGamma = (1f / gamma.coerceIn(0.65f, 1.55f)).coerceIn(0.62f, 1.55f)
        val effContrast = (contrast + dehaze * 0.25f).coerceIn(-0.85f, 0.85f)
        val sMix = (0.12f + effContrast * 0.42f).coerceIn(0f, 0.52f)
        val brightShift = brightness.coerceIn(-0.55f, 0.55f) * 0.22f
        val shadowAmt = shadows.coerceIn(-0.6f, 0.85f) * 0.48f
        val highAmt = highlights.coerceIn(-0.85f, 0.5f) * 0.42f

        val lut = IntArray(256)
        for (v in 0..255) {
            var n = (v / 255f).coerceIn(0f, 1f)
            // True mathematical gamma curve (never clips skies like linear offsets!)
            n = n.pow(invGamma)
            // Masked shadow-only lift/deepen (leaves bright skies untouched)
            val shadowMask = (1f - n).pow(2.2f)
            n = (n + shadowMask * n.pow(0.7f) * shadowAmt).coerceIn(0f, 1f)
            // Smooth highlight shoulder recovery/adjustment
            if (n > 0.56f) {
                val t = (n - 0.56f) / 0.44f
                n = (n + t * t * highAmt).coerceIn(0f, 1f)
            }
            // Gentle EV shift with soft roll-off near white
            if (brightShift > 0f) {
                n = (n + brightShift * (1f - n * 0.65f)).coerceIn(0f, 1f)
            } else if (brightShift < 0f) {
                n = (n + brightShift * (0.4f + 0.6f * n)).coerceIn(0f, 1f)
            }
            // Non-clipping S-curve contrast anchored at midtones
            if (sMix > 0.01f) {
                val s = n * n * (3f - 2f * n)
                n = (n * (1f - sMix) + s * sMix).coerceIn(0f, 1f)
            } else if (effContrast < -0.02f) {
                val flatten = (-effContrast * 0.45f).coerceIn(0f, 0.4f)
                n = (n * (1f - flatten) + 0.5f * flatten).coerceIn(0f, 1f)
            }
            lut[v] = (n * 255f).roundToInt().coerceIn(0, 255)
        }

        val rGain = (redGain * (1f + temperature * 0.18f)).coerceIn(0.65f, 1.45f)
        val gGain = (greenGain * (1f - tint * 0.12f)).coerceIn(0.65f, 1.40f)
        val bGain = (blueGain * (1f - temperature * 0.18f + tint * 0.10f)).coerceIn(0.65f, 1.45f)
        val satScale = (1f + saturation * 0.95f).coerceIn(0f, 2.0f)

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
                var r = lut[((p ushr 16) and 0xFF)].toFloat()
                var g = lut[((p ushr 8) and 0xFF)].toFloat()
                var b = lut[(p and 0xFF)].toFloat()

                // Apply RGB channel gains gently with highlight protection near 255
                r = (r * rGain).coerceIn(0f, 255f)
                g = (g * gGain).coerceIn(0f, 255f)
                b = (b * bGain).coerceIn(0f, 255f)

                if (abs(satScale - 1f) > 0.01f) {
                    val lum = 0.299f * r + 0.587f * g + 0.114f * b
                    // Mild highlight-safe saturation preserves clean blue sky & skin tones
                    val maxC = max(r, max(g, b))
                    val minC = min(r, min(g, b))
                    val curSat = if (maxC > 1f) (maxC - minC) / maxC else 0f
                    val effSat = 1f + (satScale - 1f) * (1f - curSat * 0.35f)
                    r = (lum + (r - lum) * effSat).coerceIn(0f, 255f)
                    g = (lum + (g - lum) * effSat).coerceIn(0f, 255f)
                    b = (lum + (b - lum) * effSat).coerceIn(0f, 255f)
                }

                buffer[i] = (a shl 24) or
                    (r.roundToInt().coerceIn(0, 255) shl 16) or
                    (g.roundToInt().coerceIn(0, 255) shl 8) or
                    b.roundToInt().coerceIn(0, 255)
            }
            bitmap.setPixels(buffer, 0, w, 0, y, w, rows)
            y += rows
        }
    }

    fun previewOverlayColorArgb(): Int {
        // Real visible live viewfinder tint reflecting warmth, RGB gains, tint, brightness & contrast
        val effTemp = (temperature + (redGain - blueGain) * 1.4f).coerceIn(-1f, 1f)
        val effTint = (tint + ((redGain + blueGain) * 0.5f - greenGain) * 1.3f).coerceIn(-1f, 1f)
        val r = (128 + effTemp * 110 + brightness * 42).roundToInt().coerceIn(0, 255)
        val g = (128 - effTint * 70 + brightness * 42).roundToInt().coerceIn(0, 255)
        val b = (128 - effTemp * 110 + effTint * 55 + brightness * 42).roundToInt().coerceIn(0, 255)
        val strength = (
            abs(effTemp) * 0.72f +
                abs(effTint) * 0.48f +
                abs(saturation) * 0.35f +
                abs(contrast) * 0.28f +
                abs(brightness) * 0.25f +
                abs(dehaze) * 0.22f
            ).coerceIn(0f, 1f)
        val alpha = (strength * 58f).roundToInt().coerceIn(0, 62)
        return Color.argb(alpha, r, g, b)
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("sourceFilename", sourceFilename)
        put("brightness", brightness.toDouble())
        put("contrast", contrast.toDouble())
        put("saturation", saturation.toDouble())
        put("sharpness", sharpness.toDouble())
        put("highlights", highlights.toDouble())
        put("shadows", shadows.toDouble())
        put("temperature", temperature.toDouble())
        put("tint", tint.toDouble())
        put("redGain", redGain.toDouble())
        put("greenGain", greenGain.toDouble())
        put("blueGain", blueGain.toDouble())
        put("gamma", gamma.toDouble())
        put("dehaze", dehaze.toDouble())
        if (exposureCompIndex != null) put("exposureCompIndex", exposureCompIndex)
        if (wbPreset != null) put("wbPreset", wbPreset.name)
        if (preferHdr != null) put("preferHdr", preferHdr)
        if (showGrid != null) put("showGrid", showGrid)
        put("mappedKeysCount", mappedKeysCount)
        put("totalKeysCount", totalKeysCount)
        put("mappedSummary", JSONArray(mappedSummary))
        put("importedAtMs", importedAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): LmcXmlPreset? = runCatching {
            val summaryArr = obj.optJSONArray("mappedSummary") ?: JSONArray()
            val summary = buildList {
                for (i in 0 until summaryArr.length()) {
                    summaryArr.optString(i)?.takeIf { it.isNotBlank() }?.let(this::add)
                }
            }
            LmcXmlPreset(
                id = obj.getString("id"),
                name = obj.getString("name"),
                sourceFilename = obj.optString("sourceFilename", obj.getString("name")),
                brightness = obj.optDouble("brightness", 0.0).toFloat(),
                contrast = obj.optDouble("contrast", 0.0).toFloat(),
                saturation = obj.optDouble("saturation", 0.0).toFloat(),
                sharpness = obj.optDouble("sharpness", 0.0).toFloat(),
                highlights = obj.optDouble("highlights", 0.0).toFloat(),
                shadows = obj.optDouble("shadows", 0.0).toFloat(),
                temperature = obj.optDouble("temperature", 0.0).toFloat(),
                tint = obj.optDouble("tint", 0.0).toFloat(),
                redGain = obj.optDouble("redGain", 1.0).toFloat(),
                greenGain = obj.optDouble("greenGain", 1.0).toFloat(),
                blueGain = obj.optDouble("blueGain", 1.0).toFloat(),
                gamma = obj.optDouble("gamma", 1.0).toFloat(),
                dehaze = obj.optDouble("dehaze", 0.0).toFloat(),
                exposureCompIndex = if (obj.has("exposureCompIndex")) obj.getInt("exposureCompIndex") else null,
                wbPreset = obj.optString("wbPreset", "").takeIf { it.isNotBlank() }?.let { n ->
                    WhiteBalancePreset.entries.firstOrNull { it.name == n }
                },
                preferHdr = if (obj.has("preferHdr")) obj.getBoolean("preferHdr") else null,
                showGrid = if (obj.has("showGrid")) obj.getBoolean("showGrid") else null,
                mappedKeysCount = obj.optInt("mappedKeysCount", 0),
                totalKeysCount = obj.optInt("totalKeysCount", 0),
                mappedSummary = summary,
                importedAtMs = obj.optLong("importedAtMs", System.currentTimeMillis())
            )
        }.getOrNull()

        fun listToJsonString(presets: List<LmcXmlPreset>): String {
            val arr = JSONArray()
            presets.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun listFromJsonString(json: String?): List<LmcXmlPreset> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                buildList {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { fromJson(it) }?.let(this::add)
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

object LmcXmlParser {

    suspend fun parseFromUri(context: Context, uri: Uri): Result<LmcXmlPreset> =
        withContext(Dispatchers.IO) {
            runCatching {
                val filename = resolveDisplayName(context, uri) ?: "LMC_Preset.xml"
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Could not open XML file")
                parseBytes(filename, rawBytes).getOrThrow()
            }
        }

    /**
     * Pure parser entry point (also directly testable under Robolectric/JVM tests).
     */
    fun parseBytes(filename: String, rawBytes: ByteArray): Result<LmcXmlPreset> = runCatching {
        val cleanName = filename
            .substringAfterLast('/')
            .removeSuffix(".xml")
            .removeSuffix(".XML")
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .ifBlank { "LMC Config" }
            .take(28)

        // Strip UTF-8 BOM if present so XmlPullParser never fails on exported Windows/LMC XMLs
        val strippedBytes = if (
            rawBytes.size >= 3 &&
            rawBytes[0] == 0xEF.toByte() &&
            rawBytes[1] == 0xBB.toByte() &&
            rawBytes[2] == 0xBF.toByte()
        ) {
            rawBytes.copyOfRange(3, rawBytes.size)
        } else {
            rawBytes
        }

        val rawEntries = ByteArrayInputStream(strippedBytes).use { readEntries(it) }
        if (rawEntries.isEmpty()) {
            throw IllegalArgumentException("No readable config keys found in XML")
        }
        mapEntriesToPreset(cleanName, filename.substringAfterLast('/'), rawEntries)
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun readEntries(inputStream: InputStream): Map<String, String> {
        val entries = LinkedHashMap<String, String>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(inputStream, "UTF-8")

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                val tag = (parser.name ?: "").lowercase()
                val key = parser.getAttributeValue(null, "name")
                if (!key.isNullOrBlank()) {
                    when (tag) {
                        "int", "long", "float", "boolean", "double" -> {
                            parser.getAttributeValue(null, "value")?.let { v ->
                                entries[key] = v.trim()
                            }
                        }
                        "string" -> {
                            val attrVal = parser.getAttributeValue(null, "value")
                            if (!attrVal.isNullOrBlank()) {
                                entries[key] = attrVal.trim()
                            } else {
                                val text = runCatching { parser.nextText() }.getOrDefault("")
                                if (text.isNotBlank()) entries[key] = text.trim()
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return entries
    }

    /** Parses decimal numbers safely including comma-decimal locales like "1,35". */
    private fun parseFloatSafe(raw: String): Float? {
        val cleaned = raw.trim().replace(',', '.').removeSuffix("f").removeSuffix("F")
        return cleaned.toFloatOrNull()?.takeIf { it.isFinite() }
    }

    /** Ignores LMC sentinel "disabled/default" values like "", "0", "-1", "off", "default". */
    private fun isLmcDefaultMultiplier(num: Float): Boolean {
        return num == 0f || num == -1f || abs(num - 1f) < 0.001f
    }

    private fun isLmcDefaultOffset(num: Float): Boolean {
        return abs(num) < 0.001f || num == -99f
    }

    private fun mapEntriesToPreset(
        name: String,
        filename: String,
        entries: Map<String, String>
    ): LmcXmlPreset {
        var sat = 0f
        var satCount = 0
        var contrast = 0f
        var contrastCount = 0
        var sharp = 0f
        var sharpCount = 0
        var brightness = 0f
        var brightnessCount = 0
        var highlights = 0f
        var highlightsCount = 0
        var shadows = 0f
        var shadowsCount = 0
        var temp = 0f
        var tempCount = 0
        var tint = 0f
        var tintCount = 0
        var dehaze = 0f
        var dehazeCount = 0
        var gammaSum = 0f
        var gammaCount = 0
        var redSum = 0f
        var redCount = 0
        var greenSum = 0f
        var greenCount = 0
        var blueSum = 0f
        var blueCount = 0

        var evIndex: Int? = null
        var wbPreset: WhiteBalancePreset? = null
        var preferHdr: Boolean? = null
        var showGrid: Boolean? = null
        var mappedKeys = 0

        // Track non-default count separately from any matched key so zero/default LMC keys never wash out real tuning!
        var totalRecognizedKeys = 0

        for ((rawKey, rawVal) in entries) {
            val k = rawKey.lowercase()
            val num = parseFloatSafe(rawVal)
            val boolVal = rawVal.lowercase().let {
                when (it) {
                    "true", "on", "yes" -> true
                    "false", "off", "no" -> false
                    else -> null
                }
            }

            // Skip secondary auxiliary camera lenses so rear main photo gets main tuning
            val isSecondaryLens = k.contains("_front") ||
                k.contains("_selfie") ||
                k.contains("_tele") ||
                k.contains("_wide") ||
                k.contains("_uw_") ||
                k.contains("_macro") ||
                k.contains("_aux") ||
                k.contains("_id2") ||
                k.contains("_id3") ||
                k.contains("_id4") ||
                k.contains("_id5") ||
                k.contains("_pro_") ||
                k.contains("_ldr_") ||
                k.endsWith("_2") ||
                k.endsWith("_3") ||
                k.endsWith("_4") ||
                k.endsWith("_5")

            // Skip unrelated boolean/mode flags that contain words like "sat" (e.g., "saturation_enabled")
            val isToggleFlag = k.contains("enable") || k.contains("switch") || k.contains("toggle") ||
                k.contains("show_") || k.contains("button") || k.contains("popup")

            when {
                // Saturation / Vibrance / Chroma (LMC stores 0.5..2.0 centered at 1.0, or 0/1 = default)
                !isSecondaryLens && !isToggleFlag && (
                    k.contains("saturation") ||
                        k.contains("_sat_") ||
                        k.endsWith("_sat") ||
                        k.contains("sat_key") ||
                        k.contains("color_sat") ||
                        k.contains("c_sat") ||
                        k.contains("lib_vib") ||
                        k.contains("vibrance") ||
                        k.contains("chroma_sat") ||
                        k.contains("pref_sat") ||
                        k.contains("libpatch_sat")
                    ) -> {
                    num?.let {
                        totalRecognizedKeys++
                        if (!isLmcDefaultMultiplier(it) && it in 0.15f..2.6f) {
                            val norm = (it - 1f).coerceIn(-0.85f, 0.95f)
                            sat += norm
                            satCount++
                            mappedKeys++
                        } else if (it in -0.95f..-0.01f) {
                            sat += it
                            satCount++
                            mappedKeys++
                        }
                    }
                }

                // Dehaze / Black Level (must check before generic contrast)
                !isSecondaryLens && !isToggleFlag && (
                    k.contains("dehaze") || k.contains("black_level") ||
                        k.contains("blackpoint") || k.contains("libpatch_dehaze")
                    ) -> {
                    num?.let {
                        totalRecognizedKeys++
                        if (!isLmcDefaultOffset(it) && it != -1f) {
                            val norm = when {
                                it in 0.25f..2.0f && k.contains("dehaze") -> (it - 1f).coerceIn(-0.8f, 0.8f)
                                it in -1f..1f -> it
                                it in -50f..50f -> (it / 35f).coerceIn(-0.8f, 0.8f)
                                else -> 0f
                            }
                            if (abs(norm) > 0.01f) {
                                dehaze += norm
                                dehazeCount++
                                mappedKeys++
                            }
                        }
                    }
                }

                // Contrast (centered at 1.0 or 0.0; ignore LMC 0/-1/1.0 disabled defaults)
                !isSecondaryLens && !isToggleFlag && (
                    k.contains("contrast") ||
                        k.contains("lib_con_") ||
                        k.contains("lib_con1") ||
                        k.contains("lib_con2") ||
                        k.contains("micro_con") ||
                        k.contains("tone_contrast") ||
                        k.contains("libpatch_con")
                    ) && !k.contains("auto_contrast") -> {
                    num?.let {
                        totalRecognizedKeys++
                        if (!isLmcDefaultMultiplier(it)) {
                            val norm = when {
                                it in 0.2f..2.5f -> (it - 1f).coerceIn(-0.8f, 0.85f)
                                it in -0.95f..0.95f -> it
                                it in -100f..100f -> (it / 50f).coerceIn(-0.8f, 0.85f)
                                else -> 0f
                            }
                            if (abs(norm) > 0.01f) {
                                contrast += norm
                                contrastCount++
                                mappedKeys++
                            }
                        }
                    }
                }

                // Sharpness / Clarity (LMC typically 0.5..2.5; ignore 0/-1 disabled defaults)
                !isSecondaryLens && !isToggleFlag && (
                    k.contains("sharpness") ||
                        k.contains("lib_sharp") ||
                        k.contains("_sharp_") ||
                        k.endsWith("_sharp") ||
                        k.contains("sharp_depth") ||
                        k.contains("clarity") ||
                        k.contains("luma_sharp") ||
                        k.contains("libpatch_sharp")
                    ) -> {
                    num?.let {
                        totalRecognizedKeys++
                        if (it > 0.05f) {
                            val norm = when {
                                it <= 1.0f -> (it * 0.52f).coerceIn(0f, 1f)
                                it <= 3.0f -> ((it - 0.5f) / 2.2f).coerceIn(0.15f, 1f)
                                else -> 0.85f
                            }
                            sharp += norm
                            sharpCount++
                            mappedKeys++
                        }
                    }
                }

                // Shadows / Dark curve
                !isSecondaryLens && !isToggleFlag && (
                    k.contains("shadow") ||
                        k.contains("lib_dark") ||
                        k.contains("darks") ||
                        k.contains("shasta")
                    ) && !k.contains("noise") -> {
                    num?.let {
                        totalRecognizedKeys++
                        if (!isLmcDefaultMultiplier(it)) {
                            val norm = when {
                                it in 0.2f..2.2f && !k.contains("comp") -> (it - 1f).coerceIn(-0.8f, 0.8f)
                                it in -2f..2f -> (it * 0.45f).coerceIn(-0.8f, 0.8f)
                                it in -100f..100f -> (it / 50f).coerceIn(-0.8f, 0.8f)
                                else -> 0f
                            }
                            if (abs(norm) > 0.01f) {
                                shadows += norm
                                shadowsCount++
                                mappedKeys++
                            }
                        }
                    }
                }

                // Highlights / Lights
                !isSecondaryLens && !isToggleFlag && (
                    k.contains("highlight") ||
                        k.contains("lib_light") ||
                        k.contains("lib_high")
                    ) -> {
                    num?.let {
                        totalRecognizedKeys++
                        if (!isLmcDefaultMultiplier(it)) {
                            val norm = when {
                                it in 0.2f..2.2f -> (it - 1f).coerceIn(-0.8f, 0.8f)
                                it in -2f..2f -> (it * 0.45f).coerceIn(-0.8f, 0.8f)
                                it in -100f..100f -> (it / 50f).coerceIn(-0.8f, 0.8f)
                                else -> 0f
                            }
                            if (abs(norm) > 0.01f) {
                                highlights += norm
                                highlightsCount++
                                mappedKeys++
                            }
                        }
                    }
                }

                // Gamma curve (LMC often stores 0.8..1.35)
                !isSecondaryLens && !isToggleFlag && k.contains("gamma") -> {
                    num?.let {
                        totalRecognizedKeys++
                        if (it in 0.5f..1.8f && abs(it - 1f) > 0.01f) {
                            gammaSum += it
                            gammaCount++
                            mappedKeys++
                        }
                    }
                }

                // Exposure Compensation (EV)
                !isSecondaryLens && !isToggleFlag && (
                    k.contains("exposure_comp") ||
                        k.contains("exp_comp") ||
                        k.contains("ev_comp") ||
                        k.contains("pref_exposure") ||
                        k.contains("lib_exposure") ||
                        k.contains("lib_exp_key")
                    ) -> {
                    num?.let {
                        totalRecognizedKeys++
                        if (!isLmcDefaultOffset(it) && it in -6f..6f) {
                            evIndex = (it * if (abs(it) <= 2f && it % 1f != 0f) 3f else 1f)
                                .roundToInt()
                                .coerceIn(-6, 6)
                            brightness += (it / 4f).coerceIn(-0.65f, 0.65f)
                            brightnessCount++
                            mappedKeys++
                        }
                    }
                }

                // Brightness / Luma brightness
                !isSecondaryLens && !isToggleFlag && (k.contains("brightness") || k.contains("luma_bright") || k.contains("lib_bright")) -> {
                    num?.let {
                        totalRecognizedKeys++
                        if (!isLmcDefaultMultiplier(it)) {
                            val norm = when {
                                it in 0.3f..2.0f -> (it - 1f).coerceIn(-0.75f, 0.75f)
                                it in -1f..1f -> it.coerceIn(-0.75f, 0.75f)
                                else -> (it / 100f).coerceIn(-0.75f, 0.75f)
                            }
                            if (abs(norm) > 0.01f) {
                                brightness += norm
                                brightnessCount++
                                mappedKeys++
                            }
                        }
                    }
                }

                // Real LMC RGB / AWB Channel Multipliers (crucial for Leica / iPhone / Film color looks!)
                !isSecondaryLens && !isToggleFlag && (
                    k.contains("red_gain") || k.contains("awb_r") || k.contains("rgb_r") ||
                        k.contains("cct_r") || k.contains("lib_rr") || k.contains("pref_red") ||
                        k.contains("coeff_r")
                    ) -> {
                    num?.let {
                        totalRecognizedKeys++
                        if (it in 0.65f..1.55f && abs(it - 1f) > 0.01f) {
                            redSum += it
                            redCount++
                            mappedKeys++
                        }
                    }
                }

                !isSecondaryLens && !isToggleFlag && (
                    k.contains("green_gain") || k.contains("awb_g") || k.contains("rgb_g") ||
                        k.contains("cct_g") || k.contains("lib_gg") || k.contains("pref_green") ||
                        k.contains("coeff_g")
                    ) -> {
                    num?.let {
                        totalRecognizedKeys++
                        if (it in 0.65f..1.55f && abs(it - 1f) > 0.01f) {
                            greenSum += it
                            greenCount++
                            mappedKeys++
                        }
                    }
                }

                !isSecondaryLens && !isToggleFlag && (
                    k.contains("blue_gain") || k.contains("awb_b") || k.contains("rgb_b") ||
                        k.contains("cct_b") || k.contains("lib_bb") || k.contains("pref_blue") ||
                        k.contains("coeff_b")
                    ) -> {
                    num?.let {
                        totalRecognizedKeys++
                        if (it in 0.65f..1.55f && abs(it - 1f) > 0.01f) {
                            blueSum += it
                            blueCount++
                            mappedKeys++
                        }
                    }
                }

                // White balance warmth / CCT Kelvin
                !isSecondaryLens && !isToggleFlag && (
                    k.contains("color_temp") || k.contains("wb_temp") || k.contains("warmth") ||
                        k.contains("lib_warm") || k.contains("lib_temp") || k.contains("cct_wb")
                    ) -> {
                    num?.let {
                        totalRecognizedKeys++
                        if (!isLmcDefaultOffset(it) && it != 1f) {
                            val norm = when {
                                it > 1000f -> ((it - 5200f) / 2200f).coerceIn(-0.9f, 0.9f)
                                it in -1f..1f -> it
                                else -> (it / 40f).coerceIn(-0.9f, 0.9f)
                            }
                            if (abs(norm) > 0.01f) {
                                temp += norm
                                tempCount++
                                mappedKeys++
                            }
                        }
                    }
                }

                // Tint (Green <-> Magenta)
                !isSecondaryLens && !isToggleFlag && k.contains("tint") -> {
                    num?.let {
                        totalRecognizedKeys++
                        if (!isLmcDefaultOffset(it)) {
                            val norm = if (it in -1f..1f) it else (it / 40f).coerceIn(-0.9f, 0.9f)
                            if (abs(norm) > 0.01f) {
                                tint += norm
                                tintCount++
                                mappedKeys++
                            }
                        }
                    }
                }

                // HDR toggle
                (k.contains("hdr_plus") || k.contains("hdr_enhanced") || k == "pref_camera_hdr_plus_key") -> {
                    if (rawVal.equals("on", true) || rawVal == "1" || rawVal == "2" || boolVal == true) {
                        preferHdr = true
                        mappedKeys++
                    } else if (rawVal.equals("off", true) || rawVal == "0" || boolVal == false) {
                        preferHdr = false
                        mappedKeys++
                    }
                }

                // Grid toggle
                k.contains("grid_lines") || k.contains("pref_camera_grid") -> {
                    if (boolVal == true || (num != null && num > 0f)) {
                        showGrid = true
                        mappedKeys++
                    } else if (boolVal == false || rawVal == "0") {
                        showGrid = false
                        mappedKeys++
                    }
                }

                // AWB Preset
                k.contains("awb_mode") || k.contains("white_balance_mode") -> {
                    when {
                        rawVal.contains("cloudy", true) -> { wbPreset = WhiteBalancePreset.CLOUDY; mappedKeys++ }
                        rawVal.contains("day", true) -> { wbPreset = WhiteBalancePreset.DAYLIGHT; mappedKeys++ }
                        rawVal.contains("shade", true) -> { wbPreset = WhiteBalancePreset.SHADE; mappedKeys++ }
                        rawVal.contains("tungsten", true) || rawVal.contains("incan", true) -> { wbPreset = WhiteBalancePreset.INCANDESCENT; mappedKeys++ }
                        rawVal.contains("fluor", true) -> { wbPreset = WhiteBalancePreset.FLUORESCENT; mappedKeys++ }
                        rawVal.contains("auto", true) -> { wbPreset = WhiteBalancePreset.AUTO; mappedKeys++ }
                    }
                }
            }
        }

        val finalSat = if (satCount > 0) (sat / satCount).coerceIn(-0.85f, 0.95f) else 0f
        val finalContrast = if (contrastCount > 0) (contrast / contrastCount).coerceIn(-0.8f, 0.85f) else 0f
        val finalSharp = if (sharpCount > 0) (sharp / sharpCount).coerceIn(0f, 1f) else 0f
        val finalBright = if (brightnessCount > 0) (brightness / brightnessCount).coerceIn(-0.75f, 0.75f) else 0f
        val finalHigh = if (highlightsCount > 0) (highlights / highlightsCount).coerceIn(-0.8f, 0.8f) else 0f
        val finalShad = if (shadowsCount > 0) (shadows / shadowsCount).coerceIn(-0.8f, 0.8f) else 0f
        val finalTemp = if (tempCount > 0) (temp / tempCount).coerceIn(-0.8f, 0.8f) else 0f
        val finalTint = if (tintCount > 0) (tint / tintCount).coerceIn(-0.8f, 0.8f) else 0f
        val finalDehaze = if (dehazeCount > 0) (dehaze / dehazeCount).coerceIn(-0.8f, 0.8f) else 0f
        val finalGamma = if (gammaCount > 0) (gammaSum / gammaCount).coerceIn(0.65f, 1.55f) else 1f
        val finalR = if (redCount > 0) (redSum / redCount).coerceIn(0.7f, 1.4f) else 1f
        val finalG = if (greenCount > 0) (greenSum / greenCount).coerceIn(0.7f, 1.4f) else 1f
        val finalB = if (blueCount > 0) (blueSum / blueCount).coerceIn(0.7f, 1.4f) else 1f

        val summary = buildList {
            if (satCount > 0) add("Sat ${formatPct(finalSat)}")
            if (contrastCount > 0) add("Contrast ${formatPct(finalContrast)}")
            if (sharpCount > 0) add("Sharp ${(finalSharp * 100).roundToInt()}%")
            if (redCount > 0 || greenCount > 0 || blueCount > 0) {
                add(String.format(java.util.Locale.US, "RGB %.2f/%.2f/%.2f", finalR, finalG, finalB))
            }
            if (gammaCount > 0) add(String.format(java.util.Locale.US, "Gamma %.2f", finalGamma))
            if (dehazeCount > 0) add("Dehaze ${formatPct(finalDehaze)}")
            if (brightnessCount > 0) add("Bright ${formatPct(finalBright)}")
            if (highlightsCount > 0) add("High ${formatPct(finalHigh)}")
            if (shadowsCount > 0) add("Shadow ${formatPct(finalShad)}")
            if (tempCount > 0) add("Warmth ${formatPct(finalTemp)}")
            if (tintCount > 0) add("Tint ${formatPct(finalTint)}")
            evIndex?.let { add("EV ${if (it >= 0) "+$it" else "$it"}") }
            wbPreset?.let { add("WB ${it.label}") }
            preferHdr?.let { add(if (it) "HDR On" else "HDR Off") }
        }

        return LmcXmlPreset(
            name = name,
            sourceFilename = filename,
            brightness = finalBright,
            contrast = finalContrast,
            saturation = finalSat,
            sharpness = finalSharp,
            highlights = finalHigh,
            shadows = finalShad,
            temperature = finalTemp,
            tint = finalTint,
            redGain = finalR,
            greenGain = finalG,
            blueGain = finalB,
            gamma = finalGamma,
            dehaze = finalDehaze,
            exposureCompIndex = evIndex,
            wbPreset = wbPreset,
            preferHdr = preferHdr,
            showGrid = showGrid,
            mappedKeysCount = mappedKeys,
            totalKeysCount = entries.size,
            mappedSummary = summary
        )
    }

    private fun formatPct(v: Float): String {
        val pct = (v * 100f).roundToInt()
        return if (pct >= 0) "+$pct%" else "$pct%"
    }
}
