package com.eratverbum.steplookup.model

import androidx.annotation.StringRes
import com.eratverbum.steplookup.R as AppR

/** STEP display modes, as used by the `display=` query parameter. */
enum class DisplayMode(val code: String) {
    INTERLEAVED("INTERLEAVED"),
    INTERLEAVED_COMPARE("INTERLEAVED_COMPARE"),
    INTERLINEAR("INTERLINEAR"),
    COLUMN("COLUMN"),
    COLUMN_COMPARE("COLUMN_COMPARE");

    companion object {
        fun fromCode(code: String?): DisplayMode? = entries.firstOrNull { it.code == code }
    }
}

/**
 * STEP display-option flags, declared in the canonical `options=` serialisation order
 * (SPECIFICATIONS.md D3). STEP only checks for each letter's presence.
 */
enum class OptionFlag(val code: String, @StringRes val labelRes: Int) {
    H("H", AppR.string.option_headings),
    V("V", AppR.string.option_verse_numbers),
    X("X", AppR.string.option_extended_reference),
    L("L", AppR.string.option_separate_lines),
    R("R", AppR.string.option_red_letter),
    N("N", AppR.string.option_notes),
    E("E", AppR.string.option_english_vocabulary),
    A("A", AppR.string.option_greek_vocabulary),
    T("T", AppR.string.option_transliteration),
    B("B", AppR.string.option_spanish_vocabulary),
    Z("Z", AppR.string.option_chinese_vocabulary),
    M("M", AppR.string.option_grammar),
    O("O", AppR.string.option_original_language_transliteration),
    D("D", AppR.string.option_divide_hebrew),
    U("U", AppR.string.option_hebrew_vowels),
    G("G", AppR.string.option_greek_accents),
    P("P", AppR.string.option_include_hebrew_pointing),
}

data class LookupTarget(
    val enabled: Boolean,
    val versions: List<String>,
    val options: Set<OptionFlag>,
    val displayMode: DisplayMode,
)

/** The two fixed share-sheet entries. Labels and aliases are declared in the manifest. */
enum class TargetId(
    val prefKey: String,
    val shareAliasSuffix: String,
    val processAliasSuffix: String,
    @StringRes val labelRes: Int,
) {
    STANDARD(
        "standard",
        ".ShareLookupStandard",
        ".ProcessLookupStandard",
        AppR.string.lookup_standard,
    ),
    ORIGINAL(
        "original",
        ".ShareLookupOriginal",
        ".ProcessLookupOriginal",
        AppR.string.lookup_original,
    ),
}

val DEFAULT_OPTIONS: Set<OptionFlag> = setOf(OptionFlag.H, OptionFlag.V, OptionFlag.U, OptionFlag.G)

fun TargetId.defaultTarget(): LookupTarget = LookupTarget(
    enabled = true,
    versions = when (this) {
        TargetId.STANDARD -> listOf("ESV")
        TargetId.ORIGINAL -> listOf("ESV", "SBLG", "THOT")
    },
    options = DEFAULT_OPTIONS,
    displayMode = DisplayMode.INTERLEAVED,
)

fun serializeOptions(options: Set<OptionFlag>): String =
    OptionFlag.entries.filter { it in options }.joinToString("") { it.code }

fun parseOptions(raw: String?): Set<OptionFlag> =
    raw.orEmpty().mapNotNull { char -> OptionFlag.entries.firstOrNull { it.code[0] == char } }.toSet()

private val VERSION_TOKEN = Regex("[A-Za-z0-9._-]+")

/** Parses the comma-separated versions editor input; null when empty or malformed. */
fun parseVersions(raw: String): List<String>? {
    val tokens = raw.split(",").map { it.trim() }
    if (tokens.any { it.isEmpty() || !VERSION_TOKEN.matches(it) }) return null
    return tokens
}

fun serializeVersions(versions: List<String>): String = versions.joinToString(",")
