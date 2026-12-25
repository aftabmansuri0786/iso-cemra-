package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.camera.ImageEnhancer
import com.example.data.AutoEnhanceLevel
import com.example.data.EditAdjustments
import com.example.data.LmcXmlParser
import com.example.data.LmcXmlPreset
import com.example.data.MediaRepository
import com.example.data.PortraitLightingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CameraProLogicTest {

    @Test
    fun `lmc xml parser ignores default sentinels handles bom and parses real color grading`() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val xml = """
            <?xml version='1.0' encoding='utf-8' standalone='yes' ?>
            <map>
                <string name="lib_sat_key">1,35</string>
                <string name="pref_saturation_default_key">1.0</string>
                <string name="lib_saturation_disabled_key">0</string>
                <string name="lib_saturation_unset_key">-1</string>
                <string name="lib_saturation_front">0.55</string>
                <boolean name="saturation_enable_key" value="true" />
                <string name="lib_con_key" value="1.28" />
                <string name="lib_contrast_default_key">0</string>
                <string name="lib_sharp_key">1.6</string>
                <string name="lib_sharp_tele">0.2</string>
                <string name="lib_rr_key">1.18</string>
                <string name="lib_gg_key">0.98</string>
                <string name="lib_bb_key">0.84</string>
                <string name="lib_gamma_key">1.15</string>
                <string name="lib_dehaze_key">1.22</string>
                <string name="lib_dark_key">1.14</string>
                <string name="lib_light_key">0.88</string>
                <string name="lib_warm_key">6200</string>
                <string name="lib_tint_key">0.12</string>
                <string name="pref_camera_hdr_plus_key">on</string>
                <boolean name="pref_camera_grid_lines_key" value="true" />
            </map>
        """.trimIndent()
        val bytes = bom + xml.toByteArray(Charsets.UTF_8)

        val result = LmcXmlParser.parseBytes("iPhone_16_Pro_Leica.xml", bytes)
        assertTrue("Expected XML parse success, got: ${result.exceptionOrNull()}", result.isSuccess)
        val preset = result.getOrThrow()

        assertTrue("Expected hasVisualChange=true", preset.hasVisualChange)
        // Comma decimal 1,35 -> +0.35 (NOT washed out by 1.0, 0, -1, or front 0.55!)
        assertEquals(0.35f, preset.saturation, 0.03f)
        assertEquals(0.28f, preset.contrast, 0.03f)
        assertTrue("Expected sharpness > 0.35, got ${preset.sharpness}", preset.sharpness > 0.35f)
        assertEquals(1.18f, preset.redGain, 0.02f)
        assertEquals(0.98f, preset.greenGain, 0.02f)
        assertEquals(0.84f, preset.blueGain, 0.02f)
        assertEquals(1.15f, preset.gamma, 0.02f)
        assertEquals(0.22f, preset.dehaze, 0.02f)
        assertTrue("Expected positive warmth from 6200K CCT", preset.temperature > 0.35f)
        assertEquals(0.12f, preset.tint, 0.02f)
        assertEquals(true, preset.preferHdr)
        assertEquals(true, preset.showGrid)

        // Live preview tint must have visible alpha
        val overlayAlpha = Color.alpha(preset.previewOverlayColorArgb())
        assertTrue("Expected visible live overlay alpha > 15, got $overlayAlpha", overlayAlpha > 15)

        // Color matrix must differ meaningfully from identity
        val matrix = preset.toColorMatrixArray()
        assertTrue("Expected red scale != 1.0, got ${matrix[0]}", abs(matrix[0] - 1f) > 0.1f)
        assertTrue("Expected blue scale != red scale", abs(matrix[0] - matrix[12]) > 0.1f)

        // JSON round-trip preserves all grading fields
        val json = LmcXmlPreset.listToJsonString(listOf(preset))
        val restored = LmcXmlPreset.listFromJsonString(json).single()
        assertEquals(preset.redGain, restored.redGain, 0.001f)
        assertEquals(preset.greenGain, restored.greenGain, 0.001f)
        assertEquals(preset.blueGain, restored.blueGain, 0.001f)
        assertEquals(preset.gamma, restored.gamma, 0.001f)
        assertEquals(preset.dehaze, restored.dehaze, 0.001f)
        assertEquals(preset.saturation, restored.saturation, 0.001f)
        assertEquals(preset.sharpness, restored.sharpness, 0.001f)
    }

    @Test
    fun `hardware only neutral xml reports no visual change`() {
        val xml = """
            <map>
                <string name="pref_aux_key">1</string>
                <string name="lib_sat_key">0</string>
                <string name="lib_con_key">-1</string>
                <string name="lib_sharp_key">0</string>
                <string name="lib_rr_key">1.0</string>
                <string name="lib_gamma_key">1.0</string>
            </map>
        """.trimIndent()
        val preset = LmcXmlParser.parseBytes("HardwareOnly.xml", xml.toByteArray()).getOrThrow()
        assertFalse("Expected hasVisualChange=false for neutral/default XML", preset.hasVisualChange)
        assertEquals(0, Color.alpha(preset.previewOverlayColorArgb()))
    }

    @Test
    fun `xml preset visibly alters rendered bitmap pixels compared to no xml`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = MediaRepository(context)

        val src = createTestCheckerBitmap(120, 120)
        val xml = """
            <map>
                <string name="lib_sat_key">1.45</string>
                <string name="lib_con_key">1.30</string>
                <string name="lib_rr_key">1.22</string>
                <string name="lib_bb_key">0.80</string>
                <string name="lib_gamma_key">1.12</string>
                <string name="lib_sharp_key">1.8</string>
                <string name="lib_warm_key">6500</string>
            </map>
        """.trimIndent()
        val preset = LmcXmlParser.parseBytes("WarmLeica.xml", xml.toByteArray()).getOrThrow()

        val withoutXml = repo.renderAdjustedBitmap(src, EditAdjustments(), addWatermark = false, lmcPreset = null)
        val withXml = repo.renderAdjustedBitmap(src, EditAdjustments(), addWatermark = false, lmcPreset = preset)

        val (rNo, _, bNo) = averageRgb(withoutXml)
        val (rYes, _, bYes) = averageRgb(withXml)
        val totalDiff = meanPixelDiff(withoutXml, withXml)

        assertTrue("Expected warm XML to increase red relative to blue (no=$rNo/$bNo yes=$rYes/$bYes)", (rYes - bYes) > (rNo - bNo) + 15.0)
        assertTrue("Expected clear pixel difference > 12, got $totalDiff", totalDiff > 12.0)

        withoutXml.recycle()
        withXml.recycle()
        src.recycle()
    }

    @Test
    fun `aperture blur strength decreases monotonically from f1_4 to f16`() {
        val f14 = ImageEnhancer.apertureToBlurStrength(1.4f)
        val f28 = ImageEnhancer.apertureToBlurStrength(2.8f)
        val f80 = ImageEnhancer.apertureToBlurStrength(8.0f)
        val f16 = ImageEnhancer.apertureToBlurStrength(16.0f)

        assertEquals(1.0f, f14, 0.01f)
        assertTrue("Expected f/1.4 > f/2.8 ($f14 vs $f28)", f14 > f28)
        assertTrue("Expected f/2.8 > f/8.0 ($f28 vs $f80)", f28 > f80)
        assertTrue("Expected f/8.0 > f/16 ($f80 vs $f16)", f80 > f16)
        assertEquals(0.0f, f16, 0.01f)
    }

    @Test
    fun `image enhancer clean hd ultra and portrait bokeh alter output cleanly`() {
        val src = createTestCheckerBitmap(128, 128)

        val enhanced = ImageEnhancer.process(
            source = src,
            autoEnhance = true,
            enhanceLevel = AutoEnhanceLevel.ULTRA,
            isPortrait = true,
            applyBlurLens = true,
            portraitLighting = PortraitLightingMode.STUDIO,
            apertureFStop = 1.4f,
            retouchStrength = 0.4f
        )
        assertEquals(src.width, enhanced.width)
        assertEquals(src.height, enhanced.height)
        val diff = meanPixelDiff(src, enhanced)
        assertTrue("Expected ULTRA Portrait processing to change pixels (> 5), got $diff", diff > 5.0)

        // Verify quick bokeh actually blurs background edge contrast while preserving center region more closely
        val bokeh = ImageEnhancer.applyQuickBokeh(src, blurStrength = 0.9f)
        val edgeDiff = regionEdgeDiff(src, bokeh, x0 = 0, y0 = 0, x1 = 24, y1 = 24)
        val centerDiff = regionEdgeDiff(src, bokeh, x0 = 52, y0 = 52, x1 = 76, y1 = 76)
        assertTrue("Expected bokeh to change background corner ($edgeDiff) more than subject center ($centerDiff)", edgeDiff > centerDiff)

        enhanced.recycle()
        bokeh.recycle()
        src.recycle()
    }

    private fun createTestCheckerBitmap(w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val cell = ((x / 8) + (y / 8)) % 2 == 0
                val c = if (cell) {
                    Color.rgb(190, 145, 115)
                } else {
                    Color.rgb(65, 95, 130)
                }
                bmp.setPixel(x, y, c)
            }
        }
        return bmp
    }

    private fun averageRgb(bmp: Bitmap): Triple<Double, Double, Double> {
        var r = 0.0
        var g = 0.0
        var b = 0.0
        val count = (bmp.width * bmp.height).toDouble()
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                val p = bmp.getPixel(x, y)
                r += Color.red(p)
                g += Color.green(p)
                b += Color.blue(p)
            }
        }
        return Triple(r / count, g / count, b / count)
    }

    private fun meanPixelDiff(a: Bitmap, b: Bitmap): Double {
        var sum = 0.0
        val count = (a.width * a.height * 3).toDouble()
        for (y in 0 until a.height) {
            for (x in 0 until a.width) {
                val pa = a.getPixel(x, y)
                val pb = b.getPixel(x, y)
                sum += abs(Color.red(pa) - Color.red(pb)) +
                    abs(Color.green(pa) - Color.green(pb)) +
                    abs(Color.blue(pa) - Color.blue(pb))
            }
        }
        return sum / count
    }

    private fun regionEdgeDiff(a: Bitmap, b: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): Double {
        var sum = 0.0
        var count = 0.0
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                val pa = a.getPixel(x, y)
                val pb = b.getPixel(x, y)
                sum += abs(Color.red(pa) - Color.red(pb)) +
                    abs(Color.green(pa) - Color.green(pb)) +
                    abs(Color.blue(pa) - Color.blue(pb))
                count += 3.0
            }
        }
        return sum / count
    }
}
