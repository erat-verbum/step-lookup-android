package com.eratverbum.steplookup.model

private const val UNRESERVED_EXTRA = "-_.!~*'()"
private const val HEX = "0123456789ABCDEF"

/**
 * Matches `Uri.encode(parsed).replace("@", "%40")` from step-bible-android, without needing
 * an Android runtime.
 */
fun encodeReference(reference: String): String {
    val bytes = reference.toByteArray(Charsets.UTF_8)
    val encoded = StringBuilder(bytes.size)
    for (byte in bytes) {
        val value = byte.toInt() and 0xFF
        val char = value.toChar()
        val allowed = char in 'A'..'Z' || char in 'a'..'z' || char in '0'..'9' ||
            char in UNRESERVED_EXTRA
        if (allowed) {
            encoded.append(char)
        } else {
            encoded.append('%')
            encoded.append(HEX[value shr 4])
            encoded.append(HEX[value and 0x0F])
        }
    }
    return encoded.toString().replace("@", "%40")
}

/**
 * Builds the hosted STEP lookup URL using the same query shape as step-bible-android.
 * [baseUrl] is expected to be a normalised base address.
 */
fun buildLookupUrl(baseUrl: String, target: LookupTarget, parsedReference: String): String {
    val base = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
    val versions = target.versions.joinToString("@") { "version=$it" }
    val options = serializeOptions(target.options)
    return "${base}?q=${versions}@reference=${encodeReference(parsedReference)}" +
        "&options=${options}&display=${target.displayMode.code}"
}
