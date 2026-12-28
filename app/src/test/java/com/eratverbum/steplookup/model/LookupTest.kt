package com.eratverbum.steplookup.model

import com.eratverbum.steplookup.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LookupTest {

    @Test
    fun defaultTargetsMatchSpecification() {
        val standard = TargetId.STANDARD.defaultTarget()
        assertTrue(standard.enabled)
        assertEquals(listOf("ESV"), standard.versions)
        assertEquals(setOf(OptionFlag.H, OptionFlag.V, OptionFlag.U, OptionFlag.G), standard.options)
        assertEquals(DisplayMode.INTERLEAVED, standard.displayMode)

        val original = TargetId.ORIGINAL.defaultTarget()
        assertTrue(original.enabled)
        assertEquals(listOf("ESV", "SBLG", "THOT"), original.versions)
        assertEquals(setOf(OptionFlag.H, OptionFlag.V, OptionFlag.U, OptionFlag.G), original.options)
        assertEquals(DisplayMode.INTERLEAVED, original.displayMode)
    }

    @Test
    fun optionsSerializeInCanonicalOrder() {
        assertEquals("HVUG", serializeOptions(DEFAULT_OPTIONS))
        assertEquals("HVUG", serializeOptions(setOf(OptionFlag.G, OptionFlag.V, OptionFlag.U, OptionFlag.H)))
        assertEquals("HVXLRNEATBZMODUGP", serializeOptions(OptionFlag.entries.toSet()))
        assertEquals("", serializeOptions(emptySet()))
    }

    @Test
    fun optionsParseAndIgnoreUnknownCodes() {
        assertEquals(OptionFlag.entries.toSet(), parseOptions(serializeOptions(OptionFlag.entries.toSet())))
        assertEquals(setOf(OptionFlag.H, OptionFlag.G), parseOptions("HG?"))
        assertEquals(emptySet<OptionFlag>(), parseOptions(null))
        assertEquals(emptySet<OptionFlag>(), parseOptions(""))
    }

    @Test
    fun versionsAreCommaSeparatedTokens() {
        assertEquals(listOf("ESV"), parseVersions("ESV"))
        assertEquals(listOf("ESV", "SBLG", "THOT"), parseVersions(" ESV , SBLG,THOT "))
        assertEquals(listOf("KJV.1611", "a_b-c"), parseVersions("KJV.1611, a_b-c"))
        assertNull(parseVersions(""))
        assertNull(parseVersions("   "))
        assertNull(parseVersions("ESV,"))
        assertNull(parseVersions("ESV,,SBLG"))
        assertNull(parseVersions("ESV SBLG"))
        assertNull(parseVersions("ESV@SBLG"))
    }

    @Test
    fun displayModesRoundTrip() {
        val expected = listOf(
            DisplayMode.INTERLEAVED to "INTERLEAVED",
            DisplayMode.INTERLEAVED_COMPARE to "INTERLEAVED_COMPARE",
            DisplayMode.INTERLINEAR to "INTERLINEAR",
            DisplayMode.COLUMN to "COLUMN",
            DisplayMode.COLUMN_COMPARE to "COLUMN_COMPARE",
        )
        assertEquals(expected.map { it.first }, DisplayMode.entries)
        for ((mode, code) in expected) {
            assertEquals(code, mode.code)
            assertEquals(mode, DisplayMode.fromCode(code))
        }
        assertNull(DisplayMode.fromCode("BOGUS"))
        assertNull(DisplayMode.fromCode(null))
    }

    @Test
    fun optionFlagsMatchCanonicalCodesAndLabels() {
        val expected = listOf(
            Triple(OptionFlag.H, "H", R.string.option_headings),
            Triple(OptionFlag.V, "V", R.string.option_verse_numbers),
            Triple(OptionFlag.X, "X", R.string.option_extended_reference),
            Triple(OptionFlag.L, "L", R.string.option_separate_lines),
            Triple(OptionFlag.R, "R", R.string.option_red_letter),
            Triple(OptionFlag.N, "N", R.string.option_notes),
            Triple(OptionFlag.E, "E", R.string.option_english_vocabulary),
            Triple(OptionFlag.A, "A", R.string.option_greek_vocabulary),
            Triple(OptionFlag.T, "T", R.string.option_transliteration),
            Triple(OptionFlag.B, "B", R.string.option_spanish_vocabulary),
            Triple(OptionFlag.Z, "Z", R.string.option_chinese_vocabulary),
            Triple(OptionFlag.M, "M", R.string.option_grammar),
            Triple(OptionFlag.O, "O", R.string.option_original_language_transliteration),
            Triple(OptionFlag.D, "D", R.string.option_divide_hebrew),
            Triple(OptionFlag.U, "U", R.string.option_hebrew_vowels),
            Triple(OptionFlag.G, "G", R.string.option_greek_accents),
            Triple(OptionFlag.P, "P", R.string.option_include_hebrew_pointing),
        )
        assertEquals(expected.map { it.first }, OptionFlag.entries)
        for ((flag, code, labelRes) in expected) {
            assertEquals(code, flag.code)
            assertEquals(labelRes, flag.labelRes)
        }
    }
}
