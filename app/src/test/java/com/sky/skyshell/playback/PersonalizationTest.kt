package com.sky.skyshell.playback

import androidx.compose.ui.graphics.Color
import com.sky.skyshell.ui.theme.*
import org.junit.Assert.*
import org.junit.Test

class PersonalizationTest {
    @Test fun customHexHasExactlySixNormalizedDigits() {
        assertEquals("AC10BF", normalizeHex("#ac10Bf"))
        assertEquals("000000", normalizeHex("000000"))
        listOf("fff", "###fff", "34567z", "#AABBCCDD", "00000", "").forEach { assertNull(normalizeHex(it)) }
    }

    @Test fun generatedRolesMeetContrastAcrossBothGlassBounds() {
        for (smoky in listOf(true, false)) {
            val back = if (smoky) Color(0xff464c54) else Color(0xff333333)
            for (r in 0..255 step 17) for (g in 0..255 step 17) for (b in 0..255 step 17) {
                val palette = PersonalPalette(Color(r,g,b), smoky)
                assertTrue(contrast(palette.text, back) >= 4.5f)
                assertTrue(contrast(palette.graphic, back) >= 3f)
                assertTrue(contrast(palette.surface, palette.ink) >= 4.5f)
            }
        }
    }
    @Test fun compactRangesIncludeOnlyNecessaryDateParts() {
        val last = java.time.LocalDate.of(2026,12,13)
        assertEquals("Dec 7–13, 2026", com.sky.skyshell.history.compactDates(last.minusDays(6), last))
        assertEquals("Nov 30 – Dec 13, 2026", com.sky.skyshell.history.compactDates(last.minusDays(13), last))
        assertEquals("Dec 13, 2026 – Jan 1, 2027", com.sky.skyshell.history.compactDates(last, last.plusDays(19)))
    }
}
