package ani.dantotsu.connections.mangabaka

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaBakaAuthPolicyTest {

    private val nowMs = 1_767_000_000_000L

    @Test
    fun normalizeExpiresAtMs_handlesRelativeEpochSecondsEpochMsAndMissing() {
        assertEquals(nowMs + 3_600_000L, MangaBakaAuthPolicy.normalizeExpiresAtMs(3600L, nowMs))
        assertEquals(1_767_003_600_000L, MangaBakaAuthPolicy.normalizeExpiresAtMs(1_767_003_600L, nowMs))
        assertEquals(1_767_003_600_123L, MangaBakaAuthPolicy.normalizeExpiresAtMs(1_767_003_600_123L, nowMs))
        assertEquals(
            nowMs + MangaBakaAuthPolicy.DEFAULT_EXPIRES_IN_MS,
            MangaBakaAuthPolicy.normalizeExpiresAtMs(0L, nowMs)
        )
        assertEquals(
            nowMs + MangaBakaAuthPolicy.DEFAULT_EXPIRES_IN_MS,
            MangaBakaAuthPolicy.normalizeExpiresAtMs(-10L, nowMs)
        )
    }

    @Test
    fun computeExpiryLeewayMs_scalesDownForShortTokens() {
        // Standard 1h token keeps 5-minute cap.
        assertEquals(300_000L, MangaBakaAuthPolicy.computeExpiryLeewayMs(3_600_000L))
        // Short 5-minute token gets 75s leeway instead of 5m so it isn't immediately near expiry.
        assertEquals(75_000L, MangaBakaAuthPolicy.computeExpiryLeewayMs(300_000L))
        assertFalse(
            MangaBakaAuthPolicy.isNearExpiry(
                expiresAtMs = nowMs + 300_000L,
                nowMs = nowMs,
                leewayMs = MangaBakaAuthPolicy.computeExpiryLeewayMs(300_000L)
            )
        )
        // Unknown lifetime falls back to 2 minutes.
        assertEquals(MangaBakaAuthPolicy.DEFAULT_EXPIRY_LEEWAY_MS, MangaBakaAuthPolicy.computeExpiryLeewayMs(0L))
    }

    @Test
    fun shouldReuseExistingToken_avoidsRotationStorms() {
        // Peer rotated T1 -> T2 and T2 is still valid (even if within 5-minute leeway).
        assertTrue(
            MangaBakaAuthPolicy.shouldReuseExistingToken(
                accessTokenUsed = "T1",
                savedAccessToken = "T2",
                savedExpiresAtMs = nowMs + 60_000L,
                lastRefreshedAtMs = nowMs - 60_000L,
                nowMs = nowMs
            )
        )
        // Peer rotated T1 -> T2 very recently even if device clock is skewed ahead.
        assertTrue(
            MangaBakaAuthPolicy.shouldReuseExistingToken(
                accessTokenUsed = "T1",
                savedAccessToken = "T2",
                savedExpiresAtMs = nowMs - 10_000L,
                lastRefreshedAtMs = nowMs - 5_000L,
                nowMs = nowMs
            )
        )
        // Same token must not be reused as "rotated".
        assertFalse(
            MangaBakaAuthPolicy.shouldReuseExistingToken(
                accessTokenUsed = "T1",
                savedAccessToken = "T1",
                savedExpiresAtMs = nowMs + 3_600_000L,
                lastRefreshedAtMs = nowMs - 1_000L,
                nowMs = nowMs
            )
        )
        // Strictly expired and outside cooldown must refresh.
        assertFalse(
            MangaBakaAuthPolicy.shouldReuseExistingToken(
                accessTokenUsed = "T1",
                savedAccessToken = "T2",
                savedExpiresAtMs = nowMs - 1_000L,
                lastRefreshedAtMs = nowMs - 60_000L,
                nowMs = nowMs
            )
        )
    }

    @Test
    fun mergeTokenForRefresh_preservesOmittedRefreshAndRotatesWhenPresent() {
        val prev = MangaBakaToken(
            accessToken = "old_access",
            expiresIn = nowMs - 1_000L,
            refreshToken = "old_refresh",
            scope = "openid profile offline_access"
        )

        val omittedFresh = MangaBakaToken(
            accessToken = "new_access",
            expiresIn = 3600L,
            refreshToken = null,
            scope = "  "
        )
        val mergedOmitted = MangaBakaAuthPolicy.mergeTokenForRefresh(prev, omittedFresh, nowMs)
        assertEquals("new_access", mergedOmitted.accessToken)
        assertEquals("old_refresh", mergedOmitted.refreshToken)
        assertEquals("openid profile offline_access", mergedOmitted.scope)
        assertEquals(nowMs + 3_600_000L, mergedOmitted.expiresIn)
        // Input object must not be mutated.
        assertEquals(3600L, omittedFresh.expiresIn)

        val rotatedFresh = MangaBakaToken(
            accessToken = "new_access_2",
            expiresIn = 1800L,
            refreshToken = "new_refresh_2",
            scope = "openid offline_access"
        )
        val mergedRotated = MangaBakaAuthPolicy.mergeTokenForRefresh(prev, rotatedFresh, nowMs)
        assertEquals("new_refresh_2", mergedRotated.refreshToken)
        assertEquals("openid offline_access", mergedRotated.scope)
        assertEquals(nowMs + 1_800_000L, mergedRotated.expiresIn)
    }

    @Test
    fun classifyOAuthError_distinguishesTerminalRevocationFromTransientOrConfigErrors() {
        val revoked = MangaBakaAuthPolicy.classifyOAuthError(
            400,
            """{"error":"invalid_grant","error_description":"Refresh token revoked"}"""
        )
        assertEquals("invalid_grant", revoked.errorCode)
        assertTrue(revoked.isTerminalRevocation)

        val invalidToken = MangaBakaAuthPolicy.classifyOAuthError(
            401,
            """{"error":"invalid_token"}"""
        )
        assertEquals("invalid_token", invalidToken.errorCode)
        assertTrue(invalidToken.isTerminalRevocation)

        // unauthorized_client must NOT wipe a user session.
        val unauthClient = MangaBakaAuthPolicy.classifyOAuthError(
            400,
            """{"error":"unauthorized_client","error_description":"client mismatch"}"""
        )
        assertEquals("unauthorized_client", unauthClient.errorCode)
        assertFalse(unauthClient.isTerminalRevocation)

        // 403 / 429 / 500 / HTML must NOT wipe session.
        assertFalse(MangaBakaAuthPolicy.classifyOAuthError(403, """{"error":"invalid_grant"}""").isTerminalRevocation)
        assertFalse(MangaBakaAuthPolicy.classifyOAuthError(429, """{"error":"too_many_requests"}""").isTerminalRevocation)
        assertFalse(MangaBakaAuthPolicy.classifyOAuthError(500, "<html>500</html>").isTerminalRevocation)
        val malformed = MangaBakaAuthPolicy.classifyOAuthError(400, "<html>Cloudflare</html>")
        assertNull(malformed.errorCode)
        assertFalse(malformed.isTerminalRevocation)
    }

    @Test
    fun sanitizeAndRedact_neverExposeTokens() {
        val sanitized = MangaBakaAuthPolicy.sanitizeDiagnosticText(
            "Invalid Bearer secret_token_12345 and raw abcdefghijklmnopqrstuvwxyz123456"
        )
        assertFalse(sanitized.contains("secret_token_12345"))
        assertFalse(sanitized.contains("abcdefghijklmnopqrstuvwxyz123456"))
        assertTrue(sanitized.contains("[REDACTED]"))

        assertEquals("missing", MangaBakaAuthPolicy.redactPresence(null))
        assertEquals("missing", MangaBakaAuthPolicy.redactPresence("   "))
        assertEquals("present(len=5)", MangaBakaAuthPolicy.redactPresence("abcde"))
    }

    @Test
    fun hasOfflineAccess_detectsScopePresence() {
        assertEquals(true, MangaBakaAuthPolicy.hasOfflineAccess("openid profile offline_access"))
        assertEquals(false, MangaBakaAuthPolicy.hasOfflineAccess("openid profile library.read"))
        assertNull(MangaBakaAuthPolicy.hasOfflineAccess(null))
        assertNull(MangaBakaAuthPolicy.hasOfflineAccess("  "))
    }
}
