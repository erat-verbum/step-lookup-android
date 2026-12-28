package com.eratverbum.steplookup.net

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HeldCertificate
import okhttp3.tls.HandshakeCertificates
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class StepServerValidatorTest {
    private lateinit var server: MockWebServer
    private lateinit var trustedClient: OkHttpClient
    private lateinit var validator: StepServerValidator

    @Before
    fun setUp() {
        val certificate = HeldCertificate.Builder()
            .addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("127.0.0.1")
            .build()
        val serverCertificates = HandshakeCertificates.Builder()
            .heldCertificate(certificate)
            .build()
        server = MockWebServer()
        server.useHttps(serverCertificates.sslSocketFactory(), false)
        server.start()

        val clientCertificates = HandshakeCertificates.Builder()
            .addTrustedCertificate(certificate.certificate)
            .build()
        trustedClient = OkHttpClient.Builder()
            .sslSocketFactory(clientCertificates.sslSocketFactory(), clientCertificates.trustManager)
            .hostnameVerifier { hostname, _ -> hostname == "localhost" || hostname == "127.0.0.1" }
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .build()
        validator = StepServerValidator(trustedClient)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun stepPage(meta: String = """<meta name="step.version" content="26.12.3"/>"""): String =
        """<!doctype html><html><head>$meta</head><body></body></html>"""

    @Test
    fun successWithStepMetaMarker() {
        server.enqueue(MockResponse().setResponseCode(200).setBody(stepPage()))
        val baseUrl = server.url("/step/").toString()

        assertEquals(ServerCheckResult.Success(baseUrl), validator.check(baseUrl))

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/step/", request.path)
    }

    @Test
    fun nonStepPageIsRejected() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html><body>Hello</body></html>"))

        assertEquals(
            ServerCheckResult.Failure(HostedServerError.NOT_STEP_SERVER),
            validator.check(server.url("/").toString()),
        )
    }

    @Test
    fun httpErrorStatusIsRejected() {
        server.enqueue(MockResponse().setResponseCode(404).setBody(stepPage()))

        assertEquals(
            ServerCheckResult.Failure(HostedServerError.HTTP_ERROR),
            validator.check(server.url("/").toString()),
        )
    }

    @Test
    fun relativeHttpsRedirectIsFollowed() {
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/step/"))
        server.enqueue(MockResponse().setResponseCode(200).setBody(stepPage()))

        assertEquals(
            ServerCheckResult.Success(server.url("/step/").toString()),
            validator.check(server.url("/").toString()),
        )
    }

    @Test
    fun absoluteHttpsRedirectIsFollowed() {
        val target = server.url("/step/").toString()
        server.enqueue(MockResponse().setResponseCode(301).setHeader("Location", target))
        server.enqueue(MockResponse().setResponseCode(200).setBody(stepPage()))

        assertEquals(
            ServerCheckResult.Success(target),
            validator.check(server.url("/old/").toString()),
        )
    }

    @Test
    fun upToMaxRedirectsIsAllowed() {
        repeat(StepServerValidator.MAX_REDIRECTS) { index ->
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/step${index + 1}"))
        }
        server.enqueue(MockResponse().setResponseCode(200).setBody(stepPage()))

        assertEquals(
            ServerCheckResult.Success(server.url("/step5/").toString()),
            validator.check(server.url("/").toString()),
        )
    }

    @Test
    fun redirectToHttpIsRejected() {
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "http://example.com/"))

        assertEquals(
            ServerCheckResult.Failure(HostedServerError.INSECURE_REDIRECT),
            validator.check(server.url("/").toString()),
        )
    }

    @Test
    fun redirectLoopIsRejected() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse().setResponseCode(302).setHeader("Location", "/")
        }

        assertEquals(
            ServerCheckResult.Failure(HostedServerError.TOO_MANY_REDIRECTS),
            validator.check(server.url("/").toString()),
        )
    }

    @Test
    fun redirectWithoutLocationIsHttpError() {
        server.enqueue(MockResponse().setResponseCode(302))

        assertEquals(
            ServerCheckResult.Failure(HostedServerError.HTTP_ERROR),
            validator.check(server.url("/").toString()),
        )
    }

    @Test
    fun unreachableServerFails() {
        val dead = MockWebServer()
        dead.start()
        val port = dead.port
        dead.shutdown()

        assertEquals(
            ServerCheckResult.Failure(HostedServerError.UNREACHABLE),
            validator.check("https://localhost:$port/"),
        )
    }

    @Test
    fun nonHttpsBaseUrlIsRejected() {
        assertEquals(
            ServerCheckResult.Failure(HostedServerError.NOT_HTTPS),
            validator.check("http://example.com/"),
        )
        assertEquals(
            ServerCheckResult.Failure(HostedServerError.INVALID_URL),
            validator.check("not a url"),
        )
        assertEquals(
            ServerCheckResult.Failure(HostedServerError.INVALID_URL),
            validator.check("https://example.com:99999/"),
        )
    }

    @Test
    fun cancelledBeforeStartDoesNotContactServer() {
        validator.cancel()

        assertEquals(ServerCheckResult.Cancelled, validator.check(server.url("/").toString()))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun cancelDuringRedirectChainReturnsCancelled() {
        lateinit var localValidator: StepServerValidator
        val client = trustedClient.newBuilder()
            .addInterceptor { chain ->
                val request = chain.request()
                if (request.url.encodedPath == "/step/") {
                    localValidator.cancel()
                }
                chain.proceed(request)
            }
            .build()
        localValidator = StepServerValidator(client)
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/step/"))
        server.enqueue(MockResponse().setResponseCode(200).setBody(stepPage()))

        assertEquals(ServerCheckResult.Cancelled, localValidator.check(server.url("/").toString()))
    }

    @Test
    fun redirectToFinalUrlWithQueryIsRejected() {
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/step/?q=1"))
        server.enqueue(MockResponse().setResponseCode(200).setBody(stepPage()))

        assertEquals(
            ServerCheckResult.Failure(HostedServerError.HTTP_ERROR),
            validator.check(server.url("/").toString()),
        )
    }

    @Test
    fun redirectToFinalUrlWithFragmentIsRejected() {
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/step/#section"))
        server.enqueue(MockResponse().setResponseCode(200).setBody(stepPage()))

        assertEquals(
            ServerCheckResult.Failure(HostedServerError.HTTP_ERROR),
            validator.check(server.url("/").toString()),
        )
    }

    @Test
    fun bodyAtLimitIsAccepted() {
        val marker = stepPage()
        val body = marker + "x".repeat((StepServerValidator.MAX_BODY_BYTES - marker.length).toInt())
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))

        assertEquals(
            ServerCheckResult.Success(server.url("/").toString()),
            validator.check(server.url("/").toString()),
        )
    }

    @Test
    fun oversizedBodyIsRejected() {
        val marker = stepPage()
        val body = marker + "x".repeat((StepServerValidator.MAX_BODY_BYTES - marker.length).toInt() + 1)
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))

        assertEquals(
            ServerCheckResult.Failure(HostedServerError.NOT_STEP_SERVER),
            validator.check(server.url("/").toString()),
        )
    }

    @Test
    fun slowResponseHitsOverallCallTimeout() {
        val client = trustedClient.newBuilder()
            .callTimeout(200, TimeUnit.MILLISECONDS)
            .build()
        val localValidator = StepServerValidator(client)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeadersDelay(1, TimeUnit.SECONDS)
                .setBody(stepPage()),
        )

        assertEquals(
            ServerCheckResult.Failure(HostedServerError.UNREACHABLE),
            localValidator.check(server.url("/").toString()),
        )
    }

    @Test
    fun stepMetaMarkerVariantsAreRecognised() {
        assertTrue(StepServerValidator.isStepServerPage(stepPage()))
        assertTrue(
            StepServerValidator.isStepServerPage("""<META NAME="STEP.VERSION" CONTENT="26.12.3">"""),
        )
        assertTrue(
            StepServerValidator.isStepServerPage("""<meta name='step.version' content='26.12.3'>"""),
        )
        assertTrue(
            StepServerValidator.isStepServerPage("""<meta content="26.12.3" name="step.version">"""),
        )
        assertTrue(
            StepServerValidator.isStepServerPage(
                """<meta charset="utf-8" name="step.version" content="26.12.3"/>""",
            ),
        )
    }

    @Test
    fun nonStepContentIsNotRecognised() {
        listOf(
            """<meta name="viewport" content="width=device-width">""",
            """<meta name="step.version.extra" content="26.12.3">""",
            """<meta data-name="step.version" content="26.12.3">""",
            """<meta content="foo name='step.version'">""",
            "name=\"step.version\"",
            """<div>step.version</div>""",
            "",
        ).forEach {
            assertFalse("[$it]", StepServerValidator.isStepServerPage(it))
        }
    }

    @Test
    fun overallCallTimeoutSpansRedirects() {
        val client = trustedClient.newBuilder()
            .callTimeout(1, TimeUnit.SECONDS)
            .build()
        val localValidator = StepServerValidator(client)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.path == "/step/") {
                    MockResponse()
                        .setResponseCode(200)
                        .setHeadersDelay(700, TimeUnit.MILLISECONDS)
                        .setBody(stepPage())
                } else {
                    MockResponse()
                        .setResponseCode(302)
                        .setHeader("Location", "/step/")
                        .setHeadersDelay(700, TimeUnit.MILLISECONDS)
                }
        }

        val startNanos = System.nanoTime()
        val result = localValidator.check(server.url("/").toString())
        val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos)

        assertEquals(ServerCheckResult.Failure(HostedServerError.UNREACHABLE), result)
        assertTrue("elapsed=$elapsedMs ms", elapsedMs < 4_000)
    }

    @Test
    fun unquotedMetaAttributesAreRecognised() {
        assertTrue(
            StepServerValidator.isStepServerPage("""<meta name=step.version content=26.12.3>"""),
        )
        assertTrue(
            StepServerValidator.isStepServerPage(
                """<meta content=26.12.3 name=STEP.VERSION/>""",
            ),
        )
    }

    @Test
    fun metaLikeTagsAndCommentsAreNotRecognised() {
        assertFalse(
            StepServerValidator.isStepServerPage(
                """<meta-data name="step.version" content="26.12.3">""",
            ),
        )
        assertFalse(
            StepServerValidator.isStepServerPage(
                """<metadata name="step.version" content="26.12.3">""",
            ),
        )
        assertFalse(
            StepServerValidator.isStepServerPage(
                """<!-- <meta name="step.version" content="26.12.3"> -->""",
            ),
        )
        assertFalse(
            StepServerValidator.isStepServerPage(
                stepPage("""<!-- <meta name="step.version"> -->"""),
            ),
        )
    }

    @Test
    fun malformedMetaTagsReturnFalseWithoutThrowing() {
        assertFalse(StepServerValidator.isStepServerPage("<meta ".repeat(300)))
        assertFalse(StepServerValidator.isStepServerPage("<meta " + "x".repeat(3000) + ">"))
        assertFalse(
            StepServerValidator.isStepServerPage(
                "<meta ".repeat((StepServerValidator.MAX_BODY_BYTES / 6).toInt()),
            ),
        )
        assertFalse(
            StepServerValidator.isStepServerPage(
                "<meta name=\"" + "x".repeat(StepServerValidator.MAX_BODY_BYTES.toInt()),
            ),
        )
    }

    @Test
    fun defaultClientTimeoutsMatchSpecification() {
        val client = StepServerValidator.defaultClient()

        assertEquals(10_000, client.connectTimeoutMillis)
        assertEquals(10_000, client.readTimeoutMillis)
        assertEquals(20_000, client.callTimeoutMillis)
    }
}
