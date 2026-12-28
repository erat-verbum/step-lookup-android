package com.eratverbum.steplookup.net

import org.junit.Assert.assertEquals
import org.junit.Test

class HostedServerTest {
    @Test
    fun defaultUrlNormalisesUnchanged() {
        assertEquals(
            BaseUrlResult.Valid("https://www.stepbible.org/"),
            normalizeBaseUrl(DEFAULT_HOSTED_URL),
        )
    }

    @Test
    fun surroundingWhitespaceIsTrimmed() {
        assertEquals(
            BaseUrlResult.Valid("https://www.stepbible.org/"),
            normalizeBaseUrl("  https://www.stepbible.org/ \t\n"),
        )
    }

    @Test
    fun trailingSlashIsAddedWhenPathIsEmpty() {
        assertEquals(
            BaseUrlResult.Valid("https://www.stepbible.org/"),
            normalizeBaseUrl("https://www.stepbible.org"),
        )
    }

    @Test
    fun trailingSlashIsAddedToPath() {
        assertEquals(
            BaseUrlResult.Valid("https://example.com/step/"),
            normalizeBaseUrl("https://example.com/step"),
        )
        assertEquals(
            BaseUrlResult.Valid("https://example.com/step/"),
            normalizeBaseUrl("https://example.com/step/"),
        )
    }

    @Test
    fun pathIsPreservedAsGiven() {
        assertEquals(
            BaseUrlResult.Valid("https://example.com/a/../b/"),
            normalizeBaseUrl("https://example.com/a/../b"),
        )
    }

    @Test
    fun portIsPreserved() {
        assertEquals(
            BaseUrlResult.Valid("https://example.com:8443/step/"),
            normalizeBaseUrl("https://example.com:8443/step"),
        )
    }

    @Test
    fun schemeCaseIsIgnoredAndNormalisedToLowercase() {
        assertEquals(
            BaseUrlResult.Valid("https://example.com/step/"),
            normalizeBaseUrl("HTTPS://example.com/step"),
        )
    }

    @Test
    fun nonHttpsSchemesAreRejected() {
        assertEquals(BaseUrlResult.Invalid(HostedServerError.NOT_HTTPS), normalizeBaseUrl("http://example.com/"))
        assertEquals(BaseUrlResult.Invalid(HostedServerError.NOT_HTTPS), normalizeBaseUrl("ftp://example.com/"))
        assertEquals(
            BaseUrlResult.Invalid(HostedServerError.NOT_HTTPS),
            normalizeBaseUrl("http://user@example.com/?q=1#frag"),
        )
    }

    @Test
    fun malformedOrBlankUrlsAreInvalid() {
        listOf("", "   ", "not a url", "https://exa mple.com/", "example.com/", "//example.com/", "https://").forEach {
            assertEquals("[$it]", BaseUrlResult.Invalid(HostedServerError.INVALID_URL), normalizeBaseUrl(it))
        }
    }

    @Test
    fun missingHostIsInvalid() {
        listOf("https:///path", "https:example.com", "https://:443/").forEach {
            assertEquals("[$it]", BaseUrlResult.Invalid(HostedServerError.INVALID_URL), normalizeBaseUrl(it))
        }
    }

    @Test
    fun userInfoIsRejected() {
        listOf(
            "https://user@example.com/",
            "https://user:pass@example.com/step",
            "https://@example.com/",
        ).forEach {
            assertEquals("[$it]", BaseUrlResult.Invalid(HostedServerError.HAS_USER_INFO), normalizeBaseUrl(it))
        }
    }

    @Test
    fun queryIsRejected() {
        listOf(
            "https://example.com/?q=1",
            "https://example.com/?",
            "https://example.com?q=1",
        ).forEach {
            assertEquals("[$it]", BaseUrlResult.Invalid(HostedServerError.HAS_QUERY), normalizeBaseUrl(it))
        }
    }

    @Test
    fun fragmentIsRejected() {
        listOf(
            "https://example.com/#top",
            "https://example.com/#",
            "https://example.com#top",
        ).forEach {
            assertEquals("[$it]", BaseUrlResult.Invalid(HostedServerError.HAS_FRAGMENT), normalizeBaseUrl(it))
        }
    }

    @Test
    fun invalidPortsAreRejected() {
        listOf(
            "https://example.com:0/",
            "https://example.com:65536/",
            "https://example.com:99999/",
            "https://example.com:/",
            "https://[::1]:/",
            "https://[::1]:99999/",
        ).forEach {
            assertEquals("[$it]", BaseUrlResult.Invalid(HostedServerError.INVALID_URL), normalizeBaseUrl(it))
        }
    }

    @Test
    fun validPortsAndIpv6HostsAreAccepted() {
        assertEquals(
            BaseUrlResult.Valid("https://example.com:65535/"),
            normalizeBaseUrl("https://example.com:65535/"),
        )
        assertEquals(
            BaseUrlResult.Valid("https://[::1]/"),
            normalizeBaseUrl("https://[::1]"),
        )
        assertEquals(
            BaseUrlResult.Valid("https://[::1]:8443/step/"),
            normalizeBaseUrl("https://[::1]:8443/step"),
        )
    }
}
