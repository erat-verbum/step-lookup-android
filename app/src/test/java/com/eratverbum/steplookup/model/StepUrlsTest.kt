package com.eratverbum.steplookup.model

import com.eratverbum.steplookup.net.DEFAULT_HOSTED_URL
import org.junit.Assert.assertEquals
import org.junit.Test

class StepUrlsTest {

    @Test
    fun defaultStandardLookupMatchesOriginalApp() {
        val url = buildLookupUrl(DEFAULT_HOSTED_URL, TargetId.STANDARD.defaultTarget(), "John 3:16")
        assertEquals(
            "https://www.stepbible.org/?q=version=ESV@reference=John%203%3A16&options=HVUG&display=INTERLEAVED",
            url,
        )
    }

    @Test
    fun defaultOriginalLanguagesLookupMatchesOriginalApp() {
        val url = buildLookupUrl(DEFAULT_HOSTED_URL, TargetId.ORIGINAL.defaultTarget(), "John 3:16")
        assertEquals(
            "https://www.stepbible.org/?q=version=ESV@version=SBLG@version=THOT@reference=John%203%3A16&options=HVUG&display=INTERLEAVED",
            url,
        )
    }

    @Test
    fun customTargetAndBasePathAreUsed() {
        val target = LookupTarget(
            enabled = true,
            versions = listOf("ESV", "SBLG"),
            options = setOf(OptionFlag.H, OptionFlag.X, OptionFlag.G),
            displayMode = DisplayMode.COLUMN_COMPARE,
        )
        val url = buildLookupUrl("https://bible.example.org/step/", target, "Genesis 1:1-3")
        assertEquals(
            "https://bible.example.org/step/?q=version=ESV@version=SBLG@reference=Genesis%201%3A1-3&options=HXG&display=COLUMN_COMPARE",
            url,
        )
    }

    @Test
    fun baseUrlWithoutTrailingSlashStillAppendsQuery() {
        val url = buildLookupUrl("https://www.stepbible.org", TargetId.STANDARD.defaultTarget(), "Psalm 23")
        assertEquals(
            "https://www.stepbible.org/?q=version=ESV@reference=Psalm%2023&options=HVUG&display=INTERLEAVED",
            url,
        )
    }

    @Test
    fun emptyOptionsProducesEmptyOptionsValue() {
        val target = TargetId.STANDARD.defaultTarget().copy(options = emptySet())
        val url = buildLookupUrl(DEFAULT_HOSTED_URL, target, "Psalm 23")
        assertEquals(
            "https://www.stepbible.org/?q=version=ESV@reference=Psalm%2023&options=&display=INTERLEAVED",
            url,
        )
    }

    @Test
    fun everyDisplayModeUsesItsStepCode() {
        val modes = listOf(
            DisplayMode.INTERLEAVED to "INTERLEAVED",
            DisplayMode.INTERLEAVED_COMPARE to "INTERLEAVED_COMPARE",
            DisplayMode.INTERLINEAR to "INTERLINEAR",
            DisplayMode.COLUMN to "COLUMN",
            DisplayMode.COLUMN_COMPARE to "COLUMN_COMPARE",
        )
        for ((mode, code) in modes) {
            val target = TargetId.STANDARD.defaultTarget().copy(displayMode = mode)
            val url = buildLookupUrl(DEFAULT_HOSTED_URL, target, "Psalm 23")
            assertEquals(
                "https://www.stepbible.org/?q=version=ESV@reference=Psalm%2023&options=HVUG&display=$code",
                url,
            )
        }
    }

    @Test
    fun referenceEncodingMatchesStepExpectations() {
        assertEquals("John%203%3A16", encodeReference("John 3:16"))
        assertEquals("John%203%3A16%2C17", encodeReference("John 3:16,17"))
        assertEquals("Psalm%2023%3A1%E2%80%932", encodeReference("Psalm 23:1–2"))
        assertEquals("1%20John%203%3A16%40test", encodeReference("1 John 3:16@test"))
        assertEquals("A-Z_a.z!~*'()", encodeReference("A-Z_a.z!~*'()"))
    }
}
