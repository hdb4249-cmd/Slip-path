package com.example

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.SlipPathPalettes
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class SlipPathThemeContrastTest {

    private fun relativeLuminance(c: Color): Double {
        fun channel(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private fun assertContrast(label: String, fg: Color, bg: Color, minRatio: Double = 4.5) {
        val ratio = contrastRatio(fg, bg)
        assertTrue(
            "$label contrast too low: %.2f (expected >= %.2f)".format(ratio, minRatio),
            ratio >= minRatio
        )
    }

    @Test
    fun allPalettesMeetWcagAaContrast() {
        for (p in SlipPathPalettes.all) {
            assertContrast("${p.id} onBackground/background", p.onBackground, p.background)
            assertContrast("${p.id} onPrimary/primary", p.onPrimary, p.primary)
            assertContrast("${p.id} tileInk/arrowUp", p.tileInk, p.arrowUp)
            assertContrast("${p.id} tileInk/arrowRight", p.tileInk, p.arrowRight)
            assertContrast("${p.id} tileInk/arrowDown", p.tileInk, p.arrowDown)
            assertContrast("${p.id} tileInk/arrowLeft", p.tileInk, p.arrowLeft)
            assertContrast("${p.id} warningText/surface", p.warningText, p.surface)
            assertContrast("${p.id} iceTint/background", p.iceTint, p.background)
            assertContrast("${p.id} iceTint/surface", p.iceTint, p.surface)
            assertContrast("${p.id} danger/surface", p.danger, p.surface)
            assertContrast("${p.id} arrowLeft/surface", p.arrowLeft, p.surface)
        }
    }
}
