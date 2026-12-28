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
        var redirects = 0
        while (true) {
            if (cancelled) return ServerCheckResult.Cancelled
            val from = current
            val call = client.newCall(Request.Builder().url(from).get().build())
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
        client.dispatcher.cancelAll()
    }

    companion object {
        const val MAX_REDIRECTS = 5
        const val MAX_BODY_BYTES = 512L * 1024L

        private val META_TAG = Regex("""<meta\b((?:[^>"']|"[^"]*"|'[^']*')*)>""", RegexOption.IGNORE_CASE)
        private val QUOTED_ATTRIBUTE = Regex("""([^\s=/>]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()

        private fun readBodyLimited(body: ResponseBody?): String? {
            if (body == null) return ""
            val source = body.source()
            if (!source.request(MAX_BODY_BYTES + 1)) {
                return source.readUtf8()
            }
            return null
        }

        internal fun isStepServerPage(html: String): Boolean =
            META_TAG.findAll(html).any { tag ->
                QUOTED_ATTRIBUTE.findAll(tag.groupValues[1]).any { attribute ->
                    val name = attribute.groupValues[1]
                    val value = attribute.groups[2]?.value ?: attribute.groups[3]?.value
                    name.equals("name", ignoreCase = true) &&
                        value.orEmpty().equals("step.version", ignoreCase = true)
                }
            }
    }
}
