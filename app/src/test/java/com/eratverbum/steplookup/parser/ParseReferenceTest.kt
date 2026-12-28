// SPDX-License-Identifier: BSD-3-Clause
// Portions Copyright (c) 2024, Erat Verbum (step-bible-android)
// Parser and extractor cases copied from step-bible-android for parity:
// https://github.com/erat-verbum/step-bible-android (app/src/test/java/com/eratverbum/stepbible/ParseReferenceTest.kt).
// Deliberate deviation: lowercase book names are accepted. See THIRD_PARTY_NOTICES.md.
package com.eratverbum.steplookup.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class ParseReferenceTest {

    private data class TestCase(val input: String, val expected: String)

    @Test
    fun parseReference_matchesOriginalTypeScriptTestCases() {
        val cases = listOf(
            TestCase("John 3:16", "John 3:16"),
            TestCase("John+3:16", "John 3:16"),
            TestCase("John  3:16", "John 3:16"),
            TestCase("John++3:16", "John 3:16"),
            TestCase("1st John 3:16", "1 John 3:16"),
            TestCase("1st+John+3:16", "1 John 3:16"),
            TestCase("2nd Samuel 5:4", "2 Samuel 5:4"),
            TestCase("3rd Revelation 1:1", "3 Revelation 1:1"),
            TestCase("John 3.16", "John 3:16"),
            TestCase("Genesis 1:1-3", "Genesis 1:1-3"),
            TestCase("Psalm 23:1-6", "Psalm 23:1-6"),
            TestCase("Romans 8:28", "Romans 8:28"),
            TestCase("1 Corinthians 13:4", "1 Corinthians 13:4"),
            TestCase("Matthew 5:9", "Matthew 5:9"),
            TestCase("(John 3:16)", "John 3:16"),
            TestCase("( John 3:16 )", "John 3:16"),
            TestCase("  John 3:16  ", "John 3:16"),
            TestCase("(Genesis 1:1)", "Genesis 1:1"),
            TestCase("((Psalm 23:1))", "Psalm 23:1"),
            TestCase("  (  Romans 8:28  )  ", "Romans 8:28"),
            TestCase("[John 3:16]", "John 3:16"),
            TestCase("[ John 3:16]", "John 3:16"),
            TestCase("John 3:16]", "John 3:16"),
            TestCase("{Romans 12:2}", "Romans 12:2"),
            TestCase("John 3:16,17", "John 3:16,17"),
            TestCase("John 3:16 and 17", "John 3:16,17"),
            TestCase("John 3:16, 17 and 24", "John 3:16,17,24"),
            TestCase("John 3:16,17,18", "John 3:16,17,18"),
            TestCase("John 3:16, 17, 18 and 19", "John 3:16,17,18,19"),
            TestCase("Romans 5:1,2 and 3", "Romans 5:1,2,3"),
            TestCase("John 3:16 cf Romans 5:8", "John 3:16,Romans 5:8"),
            TestCase("John 3:16 cf. Romans 5:8", "John 3:16,Romans 5:8"),
            TestCase("John 3:16 eg Romans 5:8", "John 3:16,Romans 5:8"),
            TestCase("John 3:16, cf. Romans 5:8", "John 3:16,Romans 5:8"),
            TestCase("John 3:16; see also Romans 5:8", "John 3:16,Romans 5:8"),
            TestCase("John 3:16. See also Romans 5:8", "John 3:16,Romans 5:8"),
            TestCase("Deut. 10:14", "Deut 10:14"),
            TestCase("Deut. 10:14; 1 Chron. 29:11", "Deut 10:14,1 Chron 29:11"),
            TestCase("(Deut. 10:14; 1 Chron. 29:11)", "Deut 10:14,1 Chron 29:11"),
            TestCase("Deut. 10:14; 1 Chron. 29:11; Job 41:11", "Deut 10:14,1 Chron 29:11,Job 41:11"),
            TestCase("Pss. 24:1–2", "Pss 24:1-2"),
            TestCase("Ps. 24:1–2", "Ps 24:1-2"),
            TestCase("John 3:16;.123", "John 3:16"),
            TestCase("John 3:16).123", "John 3:16"),
            TestCase("Psalm 119", "Psalm 119"),
            TestCase("KJV John 3:16", "KJV John 3:16"),
            TestCase("John 3:16—18", "John 3:16-18"),
            TestCase("John 3:16-18,20-22", "John 3:16-18,20-22"),
        )
        for ((input, expected) in cases) {
            assertEquals("Failed for input: $input", expected, parseReference(input))
        }
    }

    @Test
    fun parseReference_footnotePatterns() {
        assertEquals("John 3:16", parseReference("John 3:16;.123"))
        assertEquals("John 3:16", parseReference("John 3:16).123"))
    }

    @Test
    fun parseReference_chapterOnly() {
        assertEquals("Psalm 119", parseReference("Psalm 119"))
    }

    @Test
    fun parseReference_versionPrefix() {
        assertEquals("KJV John 3:16", parseReference("KJV John 3:16"))
    }

    @Test
    fun parseReference_emDash() {
        assertEquals("John 3:16-18", parseReference("John 3:16—18"))
    }

    @Test
    fun parseReference_multipleRanges() {
        assertEquals("John 3:16-18,20-22", parseReference("John 3:16-18,20-22"))
    }

    // --- extractBibleReference: single reference cases ---

    @Test
    fun extractBibleReference_handlesUrlWithQuote() {
        val input = "\"Genesis 1:2-3\" https://example.org/page"
        assertEquals(listOf("Genesis 1:2-3"), extractBibleReference(input))
    }

    @Test
    fun extractBibleReference_handlesUrlWithScrollToText() {
        val input = "\"Genesis 1:2\u20133\"\nhttps://frame-poythress.org/page/#:~:text=of%20God%20in-,Genesis%201%3A2%E2%80%933,-.)"
        val result = extractBibleReference(input)
        assertEquals(listOf("Genesis 1:2–3"), result)
    }

    @Test
    fun extractBibleReference_handlesTextWithReference() {
        assertEquals(listOf("John 3:16"), extractBibleReference("I just read John 3:16 and it was amazing!"))
    }

    @Test
    fun extractBibleReference_pureReferencePassesThrough() {
        assertEquals(listOf("John 3:16"), extractBibleReference("John 3:16"))
    }

    @Test
    fun extractAndParse_combined() {
        val input = "\"Genesis 1:2-3\" https://example.org/page"
        val ref = extractBibleReference(input)[0]
        assertEquals("Genesis 1:2-3", parseReference(ref))
    }

    @Test
    fun extract_ordinalBookName() {
        assertEquals(listOf("1 John 3:16"), extractBibleReference("1 John 3:16"))
        assertEquals(listOf("2nd Samuel 5:4"), extractBibleReference("2nd Samuel 5:4"))
    }

    @Test
    fun extract_noReferenceInText_returnsEmptyList() {
        assertEquals(emptyList<String>(), extractBibleReference("Just a regular sentence without a reference"))
    }

    @Test
    fun extract_urlOnly_returnsEmptyList() {
        assertEquals(emptyList<String>(), extractBibleReference("https://example.com/some-page"))
    }

    @Test
    fun extract_emptyInput_returnsEmptyList() {
        assertEquals(emptyList<String>(), extractBibleReference(""))
        assertEquals(emptyList<String>(), extractBibleReference("   "))
    }

    @Test
    fun extract_referenceEndOfSentence() {
        assertEquals(listOf("John 3:16"), extractBibleReference("Read John 3:16."))
    }

    @Test
    fun extract_chapterOnly() {
        assertEquals(listOf("Psalm 23"), extractBibleReference("Psalm 23"))
    }

    @Test
    fun extract_enDashInText() {
        assertEquals(listOf("Genesis 1:2–3"), extractBibleReference("Genesis 1:2–3"))
    }

    @Test
    fun extract_allReferences() {
        assertEquals(listOf("John 3:16", "Romans 8:28"), extractBibleReference("John 3:16 and Romans 8:28"))
    }

    @Test
    fun extract_bookNameWithPeriod() {
        assertEquals(listOf("Jn. 3:16"), extractBibleReference("Jn. 3:16"))
        assertEquals(listOf("Gen. 1:1"), extractBibleReference("Gen. 1:1"))
    }

    @Test
    fun extract_multiWordBookName() {
        assertEquals(listOf("1 Chronicles 29:11"), extractBibleReference("1 Chronicles 29:11"))
        assertEquals(listOf("2 Corinthians 5:17"), extractBibleReference("2 Corinthians 5:17"))
    }

    @Test
    fun extract_typographicDoubleQuotes() {
        assertEquals(listOf("Genesis 1:1"), extractBibleReference("\u201CGenesis 1:1\u201D"))
    }

    @Test
    fun extract_typographicSingleQuotes() {
        assertEquals(listOf("John 3:16"), extractBibleReference("\u2018John 3:16\u2019"))
    }

    @Test
    fun extract_mixedQuoteTypes() {
        assertEquals(listOf("Romans 8:28"), extractBibleReference("\u201CRomans 8:28\u2019"))
    }

    @Test
    fun extract_backtickQuotes() {
        assertEquals(listOf("Psalm 23:1"), extractBibleReference("`Psalm 23:1`"))
    }

    @Test
    fun extract_shortAbbreviation() {
        assertEquals(listOf("Mt 5:3"), extractBibleReference("Mt 5:3"))
    }

    @Test
    fun extract_largeVerseRange() {
        assertEquals(listOf("Psalm 23:1-176"), extractBibleReference("Psalm 23:1-176"))
    }

    @Test
    fun extract_lowercaseBookName_isRecognised() {
        assertEquals(listOf("john 3:16"), extractBibleReference("john 3:16"))
        assertEquals(listOf("1 john 3:16"), extractBibleReference("1 john 3:16"))
        assertEquals(listOf("2nd samuel 5:4"), extractBibleReference("2nd samuel 5:4"))
        assertEquals(listOf("psalm 23"), extractBibleReference("psalm 23"))
        assertEquals(listOf("gen. 1:1"), extractBibleReference("gen. 1:1"))
        assertEquals(
            listOf("romans 8:28", "1 corinthians 13:4"),
            extractBibleReference("romans 8:28, 1 corinthians 13:4"),
        )
        assertEquals(
            listOf("john 3:16"),
            extractBibleReference("I just read john 3:16 and it was amazing!"),
        )
    }

    // --- extractBibleReference: multi-reference cases ---

    @Test
    fun extract_multipleReferences_commaBetweenBooks() {
        assertEquals(
            listOf("John 3:16", "Romans 8:28"),
            extractBibleReference("John 3:16, Romans 8:28")
        )
    }

    @Test
    fun extract_multipleReferences_semicolonBetweenBooks() {
        assertEquals(
            listOf("John 3:16", "Romans 8:28"),
            extractBibleReference("John 3:16; Romans 8:28")
        )
    }

    @Test
    fun extract_multipleReferences_threeBooks() {
        assertEquals(
            listOf("Genesis 1:1", "Exodus 20:1-17", "Psalm 1"),
            extractBibleReference("Genesis 1:1, Exodus 20:1-17, Psalm 1")
        )
    }

    @Test
    fun extract_multipleReferences_multiWordBookNames() {
        assertEquals(
            listOf("1 Corinthians 13:4", "Ephesians 4:32"),
            extractBibleReference("1 Corinthians 13:4, Ephesians 4:32")
        )
    }

    @Test
    fun extract_multipleReferences_inSurroundingText() {
        assertEquals(
            listOf("John 3:16", "Romans 8:28"),
            extractBibleReference("I love John 3:16 and Romans 8:28 for their messages")
        )
    }

    // --- extractBibleReference: semicolons within a single reference ---

    @Test
    fun extract_semicolons_multiChapterSameBook() {
        assertEquals(
            listOf("John 1:1;2:12"),
            extractBibleReference("John 1:1;2:12")
        )
    }

    @Test
    fun extract_semicolons_versesAndChapters() {
        assertEquals(
            listOf("John 1:1,14-16;2:12"),
            extractBibleReference("John 1:1,14-16;2:12")
        )
    }

    @Test
    fun extract_semicolons_rangesAndChapters() {
        assertEquals(
            listOf("Romans 5:1-2;6:3-4"),
            extractBibleReference("Romans 5:1-2;6:3-4")
        )
    }

    @Test
    fun extract_semicolons_threeChaptersSameBook() {
        assertEquals(
            listOf("John 1:1;2:12;3:18"),
            extractBibleReference("John 1:1;2:12;3:18")
        )
    }

    // --- extractBibleReference: mixed semicolons and multiple books ---

    @Test
    fun extract_mixed_semicolonsWithinRefAndMultipleBooks() {
        assertEquals(
            listOf("John 1:1,14-16;2:12", "Matthew 1:14", "Psalm 140"),
            extractBibleReference("John 1:1,14-16;2:12, Matthew 1:14, Psalm 140")
        )
    }

    @Test
    fun extract_mixed_abbreviationsWithSemicolons() {
        assertEquals(
            listOf("Deut. 10:14", "1 Chron. 29:11", "Job 41:11"),
            extractBibleReference("Deut. 10:14; 1 Chron. 29:11; Job 41:11")
        )
    }

    // --- end-to-end pipeline: extract → join → parse ---

    @Test
    fun extractAndParse_multiReferencePipeline() {
        val input = "John 1:1,14-16;2:12, Matthew 1:14, Psalm 140"
        val refs = extractBibleReference(input)
        assertEquals(listOf("John 1:1,14-16;2:12", "Matthew 1:14", "Psalm 140"), refs)
        val combined = refs.joinToString(", ")
        val parsed = parseReference(combined)
        assertEquals("John 1:1,14-16,2:12,Matthew 1:14,Psalm 140", parsed)
    }

    @Test
    fun extractAndParse_multiBookWithSemicolons() {
        val input = "Deut. 10:14; 1 Chron. 29:11; Job 41:11"
        val refs = extractBibleReference(input)
        val combined = refs.joinToString(", ")
        val parsed = parseReference(combined)
        assertEquals("Deut 10:14,1 Chron 29:11,Job 41:11", parsed)
    }

    @Test
    fun extractAndParse_lowercasePipeline() {
        val refs = extractBibleReference("read 1st john 3:16 today")
        assertEquals(listOf("1st john 3:16"), refs)
        assertEquals("1 john 3:16", parseReference(refs.joinToString(", ")))
    }

    @Test
    fun extractAndParse_singleBookMultiChapter() {
        val input = "John 1:1;2:12;3:18"
        val refs = extractBibleReference(input)
        assertEquals(listOf("John 1:1;2:12;3:18"), refs)
        val parsed = parseReference(refs.joinToString(", "))
        assertEquals("John 1:1,2:12,3:18", parsed)
    }

    // --- extractBibleReference: robustness and ordinal edge cases ---

    @Test(timeout = 10_000)
    fun extract_longMultiChapterInput_completes() {
        val input = "John 1:1" + ";2:1".repeat(1000)
        assertEquals(listOf(input), extractBibleReference(input))
    }

    @Test(timeout = 10_000)
    fun extract_longNonReferencePrefix_returnsReference() {
        val input = "a".repeat(30000) + " John 3:16"
        assertEquals(listOf("John 3:16"), extractBibleReference(input))
    }

    @Test
    fun extract_chapterFollowedByOrdinalSuffix() {
        assertEquals(listOf("Psalm 24"), extractBibleReference("Psalm 24th"))
        assertEquals(listOf("John 21"), extractBibleReference("John 21st"))
        assertEquals(listOf("John 3"), extractBibleReference("John 3rd"))
        assertEquals(listOf("John 3"), extractBibleReference("John 3RD"))
    }

    @Test
    fun extract_lowercaseOrdinalContext() {
        assertEquals(listOf("1st john 3:16"), extractBibleReference("read 1st john 3:16"))
        assertEquals(listOf("2nd samuel 5:4"), extractBibleReference("read 2nd samuel 5:4"))
    }
}
