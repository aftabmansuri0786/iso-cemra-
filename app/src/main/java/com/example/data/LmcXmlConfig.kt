package com.example.data

import android.content.Context
import android.graphics.ColorMatrix
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.util.UUID
import kotlin.math.roundToInt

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
    val exposureCompIndex: Int? = null,
    val wbPreset: WhiteBalancePreset? = null,
    val preferHdr: Boolean? = null,
    val showGrid: Boolean? = null,
    val mappedKeysCount: Int = 0,
    val totalKeysCount: Int = 0,
    val mappedSummary: List<String> = emptyList(),
    val importedAtMs: Long = System.currentTimeMillis()
) {
    fun toEditAdjustments(): EditAdjustments = EditAdjustments(
        brightness = brightness,
        contrast = contrast,
        saturation = saturation,
        sharpness = sharpness,
        highlights = highlights,
        shadows = shadows,
        temperature = temperature,
        tint = tint
    )

    fun toColorMatrixArray(): FloatArray {
        val cm = ColorMatrix()
        if (saturation != 0f) {
            cm.setSaturation((1f + saturation).coerceIn(0f, 2.2f))
        }
        val contrastScale = (1f + contrast * 0.65f + highlights * 0.14f - shadows * 0.12f).coerceIn(0.35f, 2.2f)
        val brightnessOffset = (brightness * 88f + shadows * 30f + highlights * 16f)
        val contrastTranslate = (-0.5f * contrastScale + 0.5f) * 255f + brightnessOffset
        val tempShift = temperature * 34f
        val tintShift = tint * 26f
        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    contrastScale, 0f, 0f, 0f, contrastTranslate + tempShift,
                    0f, contrastScale, 0f, 0f, contrastTranslate - tintShift * 0.5f,
                    0f, 0f, contrastScale, 0f, contrastTranslate - tempShift + tintShift * 0.6f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        return cm.array
    }

    fun previewOverlayColorArgb(): Int {
        // Subtle live viewfinder tint hint reflecting warmth/coolness/saturation
        val r = (128 + temperature * 90 + brightness * 35).roundToInt().coerceIn(0, 255)
        val g = (128 - tint * 55 + brightness * 35).roundToInt().coerceIn(0, 255)
        val b = (128 - temperature * 90 + tint * 45 + brightness * 35).roundToInt().coerceIn(0, 255)
        val strength = (
            kotlin.math.abs(temperature) * 0.6f +
                kotlin.math.abs(tint) * 0.4f +
                kotlin.math.abs(contrast) * 0.25f +
                kotlin.math.abs(brightness) * 0.2f
            ).coerceIn(0f, 1f)
        val alpha = (strength * 44f).roundToInt().coerceIn(0, 48)
        return android.graphics.Color.argb(alpha, r, g, b)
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
                val cleanName = filename
                    .removeSuffix(".xml")
                    .removeSuffix(".XML")
                    .replace('_', ' ')
                    .replace('-', ' ')
                    .trim()
                    .ifBlank { "LMC Config" }
                    .take(28)

                val rawEntries = context.contentResolver.openInputStream(uri)?.use { stream ->
                    readEntries(stream)
                } ?: throw IllegalStateException("Could not open XML file")

                if (rawEntries.isEmpty()) {
                    throw IllegalArgumentException("No readable config keys found in XML")
                }

                mapEntriesToPreset(cleanName, filename, rawEntries)
            }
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
        parser.setInput(inputStream, null)

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                val tag = parser.name ?: ""
                val key = parser.getAttributeValue(null, "name")
                if (!key.isNullOrBlank()) {
                    when (tag) {
                        "int", "long", "float", "boolean", "double" -> {
                            parser.getAttributeValue(null, "value")?.let { v ->
                                entries[key] = v
                            }
                        }
                        "string" -> {
                            val text = runCatching { parser.nextText() }.getOrDefault("")
                            if (text.isNotBlank()) entries[key] = text.trim()
                        }
                    }
                }
            }
            event = parser.next()
        }
        return entries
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
        var evIndex: Int? = null
        var wbPreset: WhiteBalancePreset? = null
        var preferHdr: Boolean? = null
        var showGrid: Boolean? = null
        var mappedKeys = 0

        for ((rawKey, rawVal) in entries) {
            val k = rawKey.lowercase()
            val num = rawVal.toFloatOrNull()
            val boolVal = rawVal.toBooleanStrictOrNull()

            // Skip unrelated camera lens suffixes except main/default
            val isSecondaryLens = k.contains("_front") || k.contains("_tele") || k.contains("_wide") || k.contains("_macro") || k.contains("_aux")

            when {
                // Saturation (LMC typically stores 0.5..2.0 centered around 1.0)
                !isSecondaryLens && (k.contains("saturation") || k.endsWith("_sat") || k.contains("sat_key") || k.contains("color_sat")) -> {
                    num?.let {
                        val norm = normalizeMultiplier(it)
                        sat += norm
                        satCount++
                        mappedKeys++
                    }
                }

                // Contrast (centered around 1.0 or 0.0)
                !isSecondaryLens && (k.contains("contrast") && !k.contains("auto_contrast")) -> {
                    num?.let {
                        val norm = if (it in 0.2f..2.5f) (it - 1f).coerceIn(-1f, 1f) else (it / 2f).coerceIn(-1f, 1f)
                        contrast += norm
                        contrastCount++
                        mappedKeys++
                    }
                }

                // Sharpness (LMC typically 0.5..2.0 or 0..3)
                !isSecondaryLens && (k.contains("sharpness") || k.contains("lib_sharp") || k.endsWith("_sharp")) -> {
                    num?.let {
                        val norm = when {
                            it <= 0f -> 0f
                            it <= 1.0f -> (it * 0.6f).coerceIn(0f, 1f)
                            it <= 2.5f -> ((it - 0.5f) / 2.0f).coerceIn(0f, 1f)
                            else -> 0.85f
                        }
                        sharp += norm
                        sharpCount++
                        mappedKeys++
                    }
                }

                // Shadows / Dehaze / Black level
                !isSecondaryLens && (k.contains("shadow") || k.contains("dehaze")) -> {
                    num?.let {
                        val norm = when {
                            it in 0.2f..2.0f -> (it - 1f).coerceIn(-1f, 1f)
                            else -> (it / 50f).coerceIn(-1f, 1f)
                        }
                        shadows += norm
                        shadowsCount++
                        mappedKeys++
                    }
                }

                // Highlights
                !isSecondaryLens && k.contains("highlight") -> {
                    num?.let {
                        val norm = when {
                            it in 0.2f..2.0f -> (it - 1f).coerceIn(-1f, 1f)
                            else -> (it / 50f).coerceIn(-1f, 1f)
                        }
                        highlights += norm
                        highlightsCount++
                        mappedKeys++
                    }
                }

                // Brightness / Gamma / Exposure Compensation
                !isSecondaryLens && (k.contains("exposure_comp") || k.contains("exp_comp") || k.contains("ev_comp") || k.contains("pref_exposure")) -> {
                    num?.let {
                        evIndex = it.roundToInt().coerceIn(-6, 6)
                        brightness += (it / 6f).coerceIn(-0.6f, 0.6f)
                        brightnessCount++
                        mappedKeys++
                    }
                }

                !isSecondaryLens && (k.contains("brightness") || k.contains("luma_bright")) -> {
                    num?.let {
                        val norm = if (it in 0.3f..2.0f) (it - 1f).coerceIn(-0.8f, 0.8f) else (it / 100f).coerceIn(-0.8f, 0.8f)
                        brightness += norm
                        brightnessCount++
                        mappedKeys++
                    }
                }

                // White balance warmth / CCT
                !isSecondaryLens && (k.contains("cct") || k.contains("color_temp") || k.contains("wb_temp") || k.contains("warmth")) -> {
                    num?.let {
                        val norm = when {
                            it > 1000f -> ((it - 5200f) / 2400f).coerceIn(-1f, 1f)
                            else -> (it / 50f).coerceIn(-1f, 1f)
                        }
                        temp += norm
                        tempCount++
                        mappedKeys++
                    }
                }

                // Tint
                !isSecondaryLens && k.contains("tint") -> {
                    num?.let {
                        tint += (it / 50f).coerceIn(-1f, 1f)
                        tintCount++
                        mappedKeys++
                    }
                }

                // HDR toggle
                (k.contains("hdr_plus") || k.contains("hdr_enhanced") || k == "pref_camera_hdr_plus_key") -> {
                    if (rawVal == "on" || rawVal == "1" || rawVal == "2" || boolVal == true) {
                        preferHdr = true
                        mappedKeys++
                    } else if (rawVal == "off" || rawVal == "0" || boolVal == false) {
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

        val summary = buildList {
            if (satCount > 0) add("Saturation ${formatPct(finalSat)}")
            if (contrastCount > 0) add("Contrast ${formatPct(finalContrast)}")
            if (sharpCount > 0) add("Sharpness ${(finalSharp * 100).roundToInt()}%")
            if (brightnessCount > 0) add("Brightness ${formatPct(finalBright)}")
            if (highlightsCount > 0) add("Highlights ${formatPct(finalHigh)}")
            if (shadowsCount > 0) add("Shadows ${formatPct(finalShad)}")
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
            exposureCompIndex = evIndex,
            wbPreset = wbPreset,
            preferHdr = preferHdr,
            showGrid = showGrid,
            mappedKeysCount = mappedKeys,
            totalKeysCount = entries.size,
            mappedSummary = summary
        )
    }

    private fun normalizeMultiplier(value: Float): Float {
        return when {
            value in 0.1f..2.5f -> (value - 1f).coerceIn(-0.9f, 0.9f)
            value in -1f..1f -> value
            else -> (value / 100f).coerceIn(-0.9f, 0.9f)
        }
    }

    private fun formatPct(v: Float): String {
        val pct = (v * 100f).roundToInt()
        return if (pct >= 0) "+$pct%" else "$pct%"
    }
}
