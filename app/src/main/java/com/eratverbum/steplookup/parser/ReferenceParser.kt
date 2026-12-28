// SPDX-License-Identifier: BSD-3-Clause
// Portions Copyright (c) 2024, Erat Verbum (step-bible-android)
// Ported from step-bible-android:
// https://github.com/erat-verbum/step-bible-android (app/src/main/java/com/eratverbum/stepbible/MainActivity.kt).
// Deliberate deviation: book names may begin with a lowercase letter as well as uppercase.
// Otherwise keep in parity with that project. See THIRD_PARTY_NOTICES.md.

package com.eratverbum.steplookup.parser

internal fun extractBibleReference(text: String): List<String> {
    var t = text
    t = t.replace(Regex("https?://\\S+"), " ")
    t = t.replace(Regex("[\"'`\u201C\u201D\u2018\u2019]"), " ")
    t = t.replace(Regex("\\s+"), " ").trim()
    val regex = Regex("(?:\\d+(?:\\s*(?:st|nd|rd|th))?\\s+)?[A-Za-z][a-z]+\\.?\\s*\\d+(?!\\s*(?:st|nd|rd|th)\\b)(?::\\d+(?:[-–—,]\\d+)*(?:;\\d+(?::\\d+(?:[-–—,]\\d+)*)?)*)?")
    return regex.findAll(t).map { it.value }.toList()
}

internal fun parseReference(input: String): String {
    var p = input
    p = p.replace("+", " ")
    p = p.replace(Regex("[);]\\s*\\.\\d+"), "")
    p = p.replace(Regex("[()\\[\\]{}]"), "")
    p = p.replace(Regex("\\s+"), " ").trim()
    p = p.replace(Regex("(\\d+)(st|nd|rd|th)\\s+", RegexOption.IGNORE_CASE), "$1 ")
    p = p.replace(Regex("([a-zA-Z]+)\\s*[\\.:]\\s*(\\d+)", RegexOption.IGNORE_CASE), "$1 $2")
    p = p.replace(Regex("(\\d+)\\s*[\\.:]\\s*(\\d+)"), "$1:$2")
    p = p.replace(Regex("\\s*[-–—]\\s*"), "-")
    p = p.replace(Regex(",?\\s*and\\s*", RegexOption.IGNORE_CASE), ",")
    p = p.replace(Regex(",\\s+"), ",")
    p = p.replace(Regex("\\b(cf|cf\\.|eg|eg\\.|see also|see|for example|for instance|e\\.g\\.|i\\.e\\.|such as)\\b\\.?\\s*", RegexOption.IGNORE_CASE), ", ")
    p = p.replace(Regex(";\\s*"), ", ")
    p = p.replace(Regex("\\.(\\s*)"), "$1")
    p = p.replace(Regex(",\\s*,"), ",")
    p = p.replace(Regex("\\s*,\\s*"), ",")
    return p
}
