package com.eratverbum.steplookup.net

import java.net.URI
import java.net.URISyntaxException

const val DEFAULT_HOSTED_URL = "https://www.stepbible.org/"

enum class HostedServerError {
    INVALID_URL,
    NOT_HTTPS,
    HAS_QUERY,
    HAS_FRAGMENT,
    HAS_USER_INFO,
    UNREACHABLE,
    INSECURE_REDIRECT,
    TOO_MANY_REDIRECTS,
    HTTP_ERROR,
    NOT_STEP_SERVER,
}

sealed interface BaseUrlResult {
    data class Valid(val url: String) : BaseUrlResult
    data class Invalid(val error: HostedServerError) : BaseUrlResult
}

fun normalizeBaseUrl(raw: String): BaseUrlResult {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return BaseUrlResult.Invalid(HostedServerError.INVALID_URL)
    val uri = try {
        URI(trimmed)
    } catch (e: URISyntaxException) {
        return BaseUrlResult.Invalid(HostedServerError.INVALID_URL)
    }
    val scheme = uri.scheme ?: return BaseUrlResult.Invalid(HostedServerError.INVALID_URL)
    if (!scheme.equals("https", ignoreCase = true)) {
        return BaseUrlResult.Invalid(HostedServerError.NOT_HTTPS)
    }
    if (uri.rawUserInfo != null) {
        return BaseUrlResult.Invalid(HostedServerError.HAS_USER_INFO)
    }
    if (uri.rawQuery != null) {
        return BaseUrlResult.Invalid(HostedServerError.HAS_QUERY)
    }
    if (uri.rawFragment != null) {
        return BaseUrlResult.Invalid(HostedServerError.HAS_FRAGMENT)
    }
    val rawAuthority = uri.rawAuthority
    if (uri.host.isNullOrBlank() || rawAuthority == null) {
        return BaseUrlResult.Invalid(HostedServerError.INVALID_URL)
    }
    if (rawAuthority.endsWith(":") || (uri.port != -1 && uri.port !in 1..65535)) {
        return BaseUrlResult.Invalid(HostedServerError.INVALID_URL)
    }
    val rawPath = uri.rawPath.orEmpty()
    val path = when {
        rawPath.isEmpty() -> "/"
        rawPath.endsWith("/") -> rawPath
        else -> "$rawPath/"
    }
    return BaseUrlResult.Valid("https://$rawAuthority$path")
}
