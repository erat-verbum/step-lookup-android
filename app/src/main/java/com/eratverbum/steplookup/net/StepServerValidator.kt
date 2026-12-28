package com.eratverbum.steplookup.net

import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import java.io.IOException
import java.util.concurrent.TimeUnit

interface ServerValidator {
    fun check(baseUrl: String): ServerCheckResult
    fun cancel()
}

sealed interface ServerCheckResult {
    data class Success(val url: String) : ServerCheckResult
    data class Failure(val error: HostedServerError) : ServerCheckResult
    data object Cancelled : ServerCheckResult
}

class StepServerValidator(baseClient: OkHttpClient = defaultClient()) : ServerValidator {
    private val client = baseClient.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    @Volatile
    private var cancelled = false

    @Volatile
    private var activeCall: Call? = null

    override fun check(baseUrl: String): ServerCheckResult {
        if (cancelled) return ServerCheckResult.Cancelled
        var current = baseUrl.toHttpUrlOrNull()
            ?: return ServerCheckResult.Failure(HostedServerError.INVALID_URL)
        if (current.scheme != "https") {
            return ServerCheckResult.Failure(HostedServerError.NOT_HTTPS)
        }
        val callTimeoutMillis = client.callTimeoutMillis
        val deadlineNanos = if (callTimeoutMillis > 0) {
            System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(callTimeoutMillis.toLong())
        } else {
            0L
        }
        var redirects = 0
        while (true) {
            if (cancelled) return ServerCheckResult.Cancelled
            val remainingNanos = deadlineNanos - System.nanoTime()
            if (callTimeoutMillis > 0 && remainingNanos <= 0) {
                return ServerCheckResult.Failure(HostedServerError.UNREACHABLE)
            }
            val from = current
            val call = client.newCall(Request.Builder().url(from).get().build())
            if (callTimeoutMillis > 0) {
                val remainingMs = TimeUnit.NANOSECONDS.toMillis(remainingNanos).coerceAtLeast(1L)
                call.timeout().timeout(remainingMs, TimeUnit.MILLISECONDS)
            }
            activeCall = call
            if (cancelled) {
                call.cancel()
                return ServerCheckResult.Cancelled
            }
            try {
                current = call.execute().use { response ->
                    if (cancelled) return ServerCheckResult.Cancelled
                    if (response.code in 300..399) {
                        val location = response.header("Location")
                            ?: return ServerCheckResult.Failure(HostedServerError.HTTP_ERROR)
                        if (redirects >= MAX_REDIRECTS) {
                            return ServerCheckResult.Failure(HostedServerError.TOO_MANY_REDIRECTS)
                        }
                        val target = from.resolve(location)
                            ?: return ServerCheckResult.Failure(HostedServerError.HTTP_ERROR)
                        if (target.scheme != "https") {
                            return ServerCheckResult.Failure(HostedServerError.INSECURE_REDIRECT)
                        }
                        redirects++
                        target
                    } else {
                        if (!response.isSuccessful) {
                            return ServerCheckResult.Failure(HostedServerError.HTTP_ERROR)
                        }
                        val html = readBodyLimited(response.body)
                            ?: return ServerCheckResult.Failure(HostedServerError.NOT_STEP_SERVER)
                        if (cancelled) return ServerCheckResult.Cancelled
                        if (!isStepServerPage(html)) {
                            return ServerCheckResult.Failure(HostedServerError.NOT_STEP_SERVER)
                        }
                        val finalUrl = when (val result = normalizeBaseUrl(response.request.url.toString())) {
                            is BaseUrlResult.Valid -> result.url
                            is BaseUrlResult.Invalid ->
                                return ServerCheckResult.Failure(HostedServerError.HTTP_ERROR)
                        }
                        return ServerCheckResult.Success(finalUrl)
                    }
                }
            } catch (e: IOException) {
                return if (cancelled) {
                    ServerCheckResult.Cancelled
                } else {
                    ServerCheckResult.Failure(HostedServerError.UNREACHABLE)
                }
            } finally {
                if (activeCall === call) activeCall = null
            }
        }
    }

    override fun cancel() {
        cancelled = true
        activeCall?.cancel()
    }

    companion object {
        const val MAX_REDIRECTS = 5
        const val MAX_BODY_BYTES = 512L * 1024L

        private const val META_TAG_NAME = "meta"
        private const val META_ATTRIBUTE_NAME = "name"
        private const val META_ATTRIBUTE_VALUE = "step.version"

        private val defaultClientInstance: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .callTimeout(20, TimeUnit.SECONDS)
                .build()
        }

        fun defaultClient(): OkHttpClient = defaultClientInstance

        private fun readBodyLimited(body: ResponseBody?): String? {
            if (body == null) return ""
            val source = body.source()
            if (!source.request(MAX_BODY_BYTES + 1)) {
                return source.readUtf8()
            }
            return null
        }

        internal fun isStepServerPage(html: String): Boolean {
            var index = 0
            while (index < html.length) {
                val tagStart = html.indexOf('<', index)
                if (tagStart < 0) return false
                if (html.startsWith("<!--", tagStart)) {
                    val commentEnd = html.indexOf("-->", tagStart + 4)
                    if (commentEnd < 0) return false
                    index = commentEnd + 3
                    continue
                }
                if (isMetaTagStart(html, tagStart)) {
                    val attributesStart = tagStart + 1 + META_TAG_NAME.length
                    val tagEnd = findTagEnd(html, attributesStart)
                    if (tagEnd < 0) return false
                    if (hasStepVersionAttribute(html, attributesStart, tagEnd)) return true
                    index = tagEnd + 1
                } else {
                    index = tagStart + 1
                }
            }
            return false
        }

        private fun isMetaTagStart(html: String, tagStart: Int): Boolean {
            val nameStart = tagStart + 1
            if (!html.regionMatches(nameStart, META_TAG_NAME, 0, META_TAG_NAME.length, ignoreCase = true)) {
                return false
            }
            val afterName = nameStart + META_TAG_NAME.length
            if (afterName >= html.length) return false
            val next = html[afterName]
            return next.isWhitespace() || next == '/' || next == '>'
        }

        private fun findTagEnd(html: String, from: Int): Int {
            var quote: Char? = null
            var i = from
            while (i < html.length) {
                val c = html[i]
                if (quote != null) {
                    if (c == quote) quote = null
                } else if (c == '"' || c == '\'') {
                    quote = c
                } else if (c == '>') {
                    return i
                }
                i++
            }
            return -1
        }

        private fun hasStepVersionAttribute(html: String, start: Int, end: Int): Boolean {
            var i = start
            while (i < end) {
                while (i < end && (html[i].isWhitespace() || html[i] == '/')) i++
                if (i >= end) return false

                val nameStart = i
                while (i < end && !html[i].isWhitespace() && html[i] != '=' && html[i] != '/' && html[i] != '>') i++
                val nameEnd = i
                if (nameEnd == nameStart) {
                    i++
                    continue
                }

                while (i < end && html[i].isWhitespace()) i++
                if (i >= end || html[i] != '=') continue
                i++
                while (i < end && html[i].isWhitespace()) i++
                if (i >= end) continue

                val valueStart: Int
                val valueEnd: Int
                val quote = html[i]
                if (quote == '"' || quote == '\'') {
                    i++
                    valueStart = i
                    while (i < end && html[i] != quote) i++
                    valueEnd = i
                    if (i < end) i++
                } else {
                    valueStart = i
                    while (i < end && !html[i].isWhitespace() && html[i] != '/') i++
                    valueEnd = i
                }

                val isNameAttribute = nameEnd - nameStart == META_ATTRIBUTE_NAME.length &&
                    html.regionMatches(nameStart, META_ATTRIBUTE_NAME, 0, META_ATTRIBUTE_NAME.length, ignoreCase = true)
                if (isNameAttribute &&
                    valueEnd - valueStart == META_ATTRIBUTE_VALUE.length &&
                    html.regionMatches(valueStart, META_ATTRIBUTE_VALUE, 0, META_ATTRIBUTE_VALUE.length, ignoreCase = true)
                ) {
                    return true
                }
            }
            return false
        }
    }
}
