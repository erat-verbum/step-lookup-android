// SPDX-License-Identifier: BSD-3-Clause
// Portions Copyright (c) 2024, Erat Verbum (step-bible-android)
// Adapted from step-bible-android:
// https://github.com/erat-verbum/step-bible-android (app/src/main/java/com/eratverbum/stepbible/MainActivity.kt).
// Deliberate deviations: book names may begin with a lowercase letter as well as uppercase;
// a word immediately before an ordinal-prefixed reference is not matched as a chapter-only
// reference; extraction uses a non-backtracking scanner with the same grammar so untrusted
// shared text cannot trigger pathological backtracking. Otherwise keep in parity with that
// project. See THIRD_PARTY_NOTICES.md.

package com.eratverbum.steplookup.parser

private val extractUrlRegex = Regex("https?://\\S+")
private val extractQuotesRegex = Regex("[\"'`\u201C\u201D\u2018\u2019]")
private val extractWhitespaceRegex = Regex("\\s+")

private val parseFootnoteRegex = Regex("[);]\\s*\\.\\d+")
private val parseBracketsRegex = Regex("[()\\[\\]{}]")
private val parseWhitespaceRegex = Regex("\\s+")
private val parseOrdinalRegex = Regex("(\\d+)(st|nd|rd|th)\\s+", RegexOption.IGNORE_CASE)
private val parseBookPunctuationRegex = Regex("([a-zA-Z]+)\\s*[\\.:]\\s*(\\d+)", RegexOption.IGNORE_CASE)
private val parseChapterPunctuationRegex = Regex("(\\d+)\\s*[\\.:]\\s*(\\d+)")
private val parseDashRegex = Regex("\\s*[-–—]\\s*")
private val parseAndRegex = Regex(",?\\s*and\\s*", RegexOption.IGNORE_CASE)
private val parseCommaWhitespaceRegex = Regex(",\\s+")
private val parseIntroducerRegex =
    Regex("\\b(cf|cf\\.|eg|eg\\.|see also|see|for example|for instance|e\\.g\\.|i\\.e\\.|such as)\\b\\.?\\s*", RegexOption.IGNORE_CASE)
private val parseSemicolonRegex = Regex(";\\s*")
private val parseDotRegex = Regex("\\.(\\s*)")
private val parseDoubleCommaRegex = Regex(",\\s*,")
private val parseCommaTrimRegex = Regex("\\s*,\\s*")

private data class ExtractionMatch(val end: Int, val chapterEnd: Int)

internal fun extractBibleReference(text: String): List<String> {
    var t = text
    t = t.replace(extractUrlRegex, " ")
    t = t.replace(extractQuotesRegex, " ")
    t = t.replace(extractWhitespaceRegex, " ").trim()
    val results = ArrayList<String>()
    var i = 0
    while (i < t.length) {
        val match = matchAt(t, i)
        if (match != null && !isSpuriousOrdinalPrefixMatch(t, match)) {
            results.add(t.substring(i, match.end))
            i = match.end
        } else {
            i = nextScanStart(t, i)
        }
    }
    return results
}

// Reproduces the step-bible-android extraction pattern without regex backtracking:
// (?:prefix)? [A-Za-z][a-z]+\.? \s* \d+ (?: :\d+(?:[-–—,]\d+)*(?:;\d+...)* )?
private fun matchAt(s: String, start: Int): ExtractionMatch? {
    if (start >= s.length) return null
    val c = s[start]
    if (isAsciiDigit(c)) {
        var digitsEnd = start
        while (digitsEnd < s.length && isAsciiDigit(s[digitsEnd])) digitsEnd++

        // Preferred branch: ordinal prefix with a lowercase suffix.
        var suffixPos = digitsEnd
        while (suffixPos < s.length && isRegexWhitespace(s[suffixPos])) suffixPos++
        if (isLowercaseOrdinalSuffixAt(s, suffixPos)) {
            var bookStart = suffixPos + 2
            while (bookStart < s.length && isRegexWhitespace(s[bookStart])) bookStart++
            if (bookStart > suffixPos + 2) {
                val match = matchBookChapterVerse(s, bookStart)
                if (match != null) return match
            }
        }

        // Fallback branch: digits are the ordinal number with no suffix.
        if (digitsEnd < s.length && isRegexWhitespace(s[digitsEnd])) {
            var bookStart = digitsEnd
            while (bookStart < s.length && isRegexWhitespace(s[bookStart])) bookStart++
            return matchBookChapterVerse(s, bookStart)
        }
        return null
    }
    if (isAsciiLetter(c)) return matchBookChapterVerse(s, start)
    return null
}

private fun matchBookChapterVerse(s: String, start: Int): ExtractionMatch? {
    if (start >= s.length || !isAsciiLetter(s[start])) return null
    var p = start + 1
    val lowercaseStart = p
    while (p < s.length && isAsciiLower(s[p])) p++
    if (p == lowercaseStart) return null
    if (p < s.length && s[p] == '.') p++
    while (p < s.length && isRegexWhitespace(s[p])) p++
    if (p >= s.length || !isAsciiDigit(s[p])) return null
    while (p < s.length && isAsciiDigit(s[p])) p++
    val chapterEnd = p
    if (p < s.length && s[p] == ':') {
        val verseEnd = consumeVerseAndSemicolons(s, p)
        if (verseEnd >= 0) p = verseEnd
    }
    return ExtractionMatch(p, chapterEnd)
}

private fun consumeVerseAndSemicolons(s: String, colonIndex: Int): Int {
    var p = consumeDigitsEnd(s, colonIndex + 1)
    if (p < 0) return -1
    p = consumeRangesEnd(s, p)
    while (p < s.length && s[p] == ';') {
        var q = consumeDigitsEnd(s, p + 1)
        if (q < 0) break
        if (q < s.length && s[q] == ':') {
            val verseEnd = consumeDigitsEnd(s, q + 1)
            if (verseEnd >= 0) q = consumeRangesEnd(s, verseEnd)
        }
        p = q
    }
    return p
}

private fun consumeRangesEnd(s: String, start: Int): Int {
    var p = start
    while (p < s.length && isRangeDelimiter(s[p])) {
        val next = consumeDigitsEnd(s, p + 1)
        if (next < 0) break
        p = next
    }
    return p
}

private fun consumeDigitsEnd(s: String, start: Int): Int {
    var p = start
    while (p < s.length && isAsciiDigit(s[p])) p++
    return if (p > start) p else -1
}

// The old negative lookahead rejected every chapter followed by "st|nd|rd|th",
// which made digits backtrack or fail ("Psalm 24th" -> "Psalm 2", "John 3rd" -> none).
// Only reject a chapter match when it is really a lowercase book followed by an
// ordinal prefix for a following reference, as in "read 1st john 3:16".
private fun isSpuriousOrdinalPrefixMatch(s: String, match: ExtractionMatch): Boolean {
    if (match.chapterEnd != match.end) return false
    var p = match.chapterEnd
    while (p < s.length && isRegexWhitespace(s[p])) p++
    if (!isLowercaseOrdinalSuffixAt(s, p)) return false
    val afterSuffix = p + 2
    if (afterSuffix < s.length && isRegexWordChar(s[afterSuffix])) return false
    var nextStart = afterSuffix
    while (nextStart < s.length && isRegexWhitespace(s[nextStart])) nextStart++
    if (nextStart == afterSuffix) return false
    return matchAt(s, nextStart) != null
}

private fun nextScanStart(s: String, index: Int): Int {
    val c = s[index]
    if (isAsciiDigit(c)) {
        var p = index + 1
        while (p < s.length && isAsciiDigit(s[p])) p++
        return p
    }
    if (isAsciiLetter(c)) {
        var p = index + 1
        if (isAsciiUpper(c) && (p >= s.length || !isAsciiLower(s[p]))) return p
        while (p < s.length && isAsciiLower(s[p])) p++
        return p
    }
    return index + 1
}

private fun isLowercaseOrdinalSuffixAt(s: String, index: Int): Boolean {
    if (index + 2 > s.length) return false
    val a = s[index]
    val b = s[index + 1]
    return (a == 's' && b == 't') ||
        (a == 'n' && b == 'd') ||
        (a == 'r' && b == 'd') ||
        (a == 't' && b == 'h')
}

private fun isRangeDelimiter(c: Char): Boolean =
    c == '-' || c == '\u2013' || c == '\u2014' || c == ','

private fun isRegexWhitespace(c: Char): Boolean =
    c == ' ' || c == '\t' || c == '\n' || c == '\u000B' || c == '\u000C' || c == '\r'

private fun isRegexWordChar(c: Char): Boolean =
    isAsciiLetter(c) || isAsciiDigit(c) || c == '_'

private fun isAsciiLetter(c: Char): Boolean = isAsciiUpper(c) || isAsciiLower(c)

private fun isAsciiUpper(c: Char): Boolean = c in 'A'..'Z'

private fun isAsciiLower(c: Char): Boolean = c in 'a'..'z'

private fun isAsciiDigit(c: Char): Boolean = c in '0'..'9'

internal fun parseReference(input: String): String {
    var p = input
    p = p.replace("+", " ")
    p = p.replace(parseFootnoteRegex, "")
    p = p.replace(parseBracketsRegex, "")
    p = p.replace(parseWhitespaceRegex, " ").trim()
    p = p.replace(parseOrdinalRegex, "$1 ")
    p = p.replace(parseBookPunctuationRegex, "$1 $2")
    p = p.replace(parseChapterPunctuationRegex, "$1:$2")
    p = p.replace(parseDashRegex, "-")
    p = p.replace(parseAndRegex, ",")
    p = p.replace(parseCommaWhitespaceRegex, ",")
    p = p.replace(parseIntroducerRegex, ", ")
    p = p.replace(parseSemicolonRegex, ", ")
    p = p.replace(parseDotRegex, "$1")
    p = p.replace(parseDoubleCommaRegex, ",")
    p = p.replace(parseCommaTrimRegex, ",")
    return p
}
