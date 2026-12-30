package com.example

import com.example.security.PairingManager
import com.example.security.PairingResult
import com.example.server.CorsPolicy
import com.example.server.HttpRequest
import com.example.server.MediaIdValidator
import com.example.server.RangeParseResult
import com.example.server.RangeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirMediaServerUnitTest {

    @Test
    fun rangeParser_handlesExplicitOpenSuffixAndInvalidRanges() {
        val total = 1000L

        assertEquals(RangeParseResult.None, RangeParser.parse(null, total))
        assertEquals(RangeParseResult.Single(0, 99), RangeParser.parse("bytes=0-99", total))
        assertEquals(RangeParseResult.Single(500, 999), RangeParser.parse("bytes=500-", total))
        assertEquals(RangeParseResult.Single(800, 999), RangeParser.parse("bytes=-200", total))
        assertEquals(RangeParseResult.Single(0, 999), RangeParser.parse("bytes=0-5000", total))
        assertEquals(RangeParseResult.Unsatisfiable, RangeParser.parse("bytes=1000-1200", total))
        assertEquals(RangeParseResult.Unsatisfiable, RangeParser.parse("bytes=200-100", total))
        assertEquals(RangeParseResult.Unsatisfiable, RangeParser.parse("items=0-10", total))
        assertEquals(RangeParseResult.Unsatisfiable, RangeParser.parse("bytes=0-10,20-30", total))
    }

    @Test
    fun mediaIdAndAssetPathValidation_rejectsTraversalAndBadIds() {
        assertEquals(12345L, MediaIdValidator.parsePositiveId("12345"))
        assertNull(MediaIdValidator.parsePositiveId("0"))
        assertNull(MediaIdValidator.parsePositiveId("-5"))
        assertNull(MediaIdValidator.parsePositiveId("../secret"))
        assertNull(MediaIdValidator.parsePositiveId("12abc"))

        assertEquals("index.html", MediaIdValidator.sanitizeAssetPath("/"))
        assertEquals("style.css", MediaIdValidator.sanitizeAssetPath("/style.css"))
        assertNull(MediaIdValidator.sanitizeAssetPath("/../AndroidManifest.xml"))
        assertNull(MediaIdValidator.sanitizeAssetPath("/web/..\\secret"))
        assertNull(MediaIdValidator.sanitizeAssetPath("/foo\u0000bar"))
    }

    @Test
    fun pairingManager_validatesTokenPinRefreshRevokeAndRateLimit() {
        var now = 1_000_000L
        val pm = PairingManager(clockMs = { now })

        val token = pm.pairingToken
        val pin = pm.pairingPin
        assertEquals(6, pin.length)

        // Pair using QR token
        val qrResult = pm.pairClient(token, null, "192.168.1.50", "Chrome on Linux", 24)
        assertTrue(qrResult is PairingResult.Success)
        val success = qrResult as PairingResult.Success
        assertNotNull(pm.validateSessionToken(success.sessionToken))
        assertNotNull(pm.validateMediaTicket(success.mediaTicket))

        // Refresh ticket invalidates old ticket and validates new one
        val refreshed = pm.refreshMediaTicket(success.sessionToken)
        assertNotNull(refreshed)
        assertNull(pm.validateMediaTicket(success.mediaTicket))
        assertNotNull(pm.validateMediaTicket(refreshed!!.first))

        // Revoking removes session & ticket immediately
        assertTrue(pm.revokeClient(success.clientId))
        assertNull(pm.validateSessionToken(success.sessionToken))
        assertNull(pm.validateMediaTicket(refreshed.first))

        // Pair using PIN
        val pinResult = pm.pairClient(null, pin, "192.168.1.60", "Safari on macOS", 1)
        assertTrue(pinResult is PairingResult.Success)
        val pinSuccess = pinResult as PairingResult.Success
        // Advance past 1-hour expiry
        now += 3_600_001L
        assertNull(pm.validateSessionToken(pinSuccess.sessionToken))

        // Rate limit after 5 failed attempts from same IP
        for (i in 1..4) {
            val fail = pm.pairClient(null, "000000", "192.168.1.99", "Bot", 24)
            assertTrue(fail is PairingResult.InvalidCredentials)
        }
        val locked = pm.pairClient(null, "000000", "192.168.1.99", "Bot", 24)
        assertTrue(locked is PairingResult.RateLimited)
    }

    @Test
    fun corsPolicy_allowsGitHubPagesLocalhostAndCustomWithoutWildcard() {
        val policy = CorsPolicy(
            customOriginsProvider = { "https://media.example.org" },
            allowGitHubPagesProvider = { true },
            serverPortProvider = { 8765 }
        )

        assertEquals("https://alice.github.io", policy.allowedOriginFor("https://alice.github.io"))
        assertEquals("http://localhost:3000", policy.allowedOriginFor("http://localhost:3000"))
        assertEquals("http://192.168.1.100:8765", policy.allowedOriginFor("http://192.168.1.100:8765"))
        assertEquals("https://media.example.org", policy.allowedOriginFor("https://media.example.org"))
        assertNull(policy.allowedOriginFor("https://evil.example.com"))
        assertNull(policy.allowedOriginFor("http://alice.github.io"))
        assertNull(policy.allowedOriginFor("null"))
    }

    @Test
    fun queryParser_decodesParametersCleanly() {
        val parsed = HttpRequest.parseQueryString("type=video&q=summer+trip%202026&page=2")
        assertEquals("video", parsed["type"])
        assertEquals("summer trip 2026", parsed["q"])
        assertEquals("2", parsed["page"])
    }
}
