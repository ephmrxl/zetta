package ani.dantotsu.connections.mangabaka

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Pure, JVM-testable OAuth2 policy helpers for MangaBaka token expiry, rotation merging,
 * error classification, and non-sensitive diagnostic redaction.
 */
internal object MangaBakaAuthPolicy {
    /** Default access-token lifetime when the server omits `expires_in`. */
    const val DEFAULT_EXPIRES_IN_MS: Long = 3_600L * 1_000L

    /** Maximum proactive refresh leeway before access-token expiry. */
    const val MAX_EXPIRY_LEEWAY_MS: Long = 5L * 60L * 1_000L

    /** Fallback leeway when lifetime is unknown. */
    const val DEFAULT_EXPIRY_LEEWAY_MS: Long = 2L * 60L * 1_000L

    /** Minimum window after a successful refresh during which concurrent stale callers reuse the new token. */
    const val RECENT_REFRESH_COOLDOWN_MS: Long = 30L * 1_000L

    /** Values above this are treated as epoch milliseconds (year 2001+). */
    const val EPOCH_MS_THRESHOLD: Long = 1_000_000_000_000L

    /** Values above this (and below [EPOCH_MS_THRESHOLD]) are treated as epoch seconds (year 2001+). */
    const val EPOCH_SECONDS_THRESHOLD: Long = 1_000_000_000L

    private const val MAX_ERROR_DETAIL_LEN = 120

    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
    }

    private val sensitiveValueRegex = Regex(
        """(?i)(bearer\s+\S+|eyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]*|[A-Za-z0-9+/=_-]{24,})"""
    )

    data class OAuthErrorClassification(
        val errorCode: String?,
        val sanitizedDescription: String?,
        val isTerminalRevocation: Boolean
    )

    /**
     * Normalizes `expires_in` from the token endpoint or saved storage to an epoch millisecond timestamp.
     * Supports:
     * - epoch milliseconds (> 1e12)
     * - epoch seconds (1e9..1e12)
     * - relative seconds (1..1e9)
     * - missing / non-positive (defaults to [nowMs] + [DEFAULT_EXPIRES_IN_MS])
     */
    fun normalizeExpiresAtMs(rawExpiresIn: Long, nowMs: Long = System.currentTimeMillis()): Long = when {
        rawExpiresIn > EPOCH_MS_THRESHOLD -> rawExpiresIn
        rawExpiresIn > EPOCH_SECONDS_THRESHOLD -> rawExpiresIn * 1_000L
        rawExpiresIn > 0L -> nowMs + (rawExpiresIn * 1_000L)
        else -> nowMs + DEFAULT_EXPIRES_IN_MS
    }

    /**
     * Computes a safe proactive refresh leeway proportional to token lifetime so short-lived tokens
     * (e.g. `expires_in <= 300`) do not immediately appear near expiry and trigger rotation storms.
     */
    fun computeExpiryLeewayMs(lastLifetimeMs: Long): Long {
        if (lastLifetimeMs <= 0L) return DEFAULT_EXPIRY_LEEWAY_MS
        return minOf(MAX_EXPIRY_LEEWAY_MS, maxOf(10_000L, lastLifetimeMs / 4L))
    }

    fun isExpired(expiresAtMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (expiresAtMs <= 0L) return true
        return nowMs >= expiresAtMs
    }

    fun isNearExpiry(
        expiresAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        leewayMs: Long = DEFAULT_EXPIRY_LEEWAY_MS
    ): Boolean {
        if (expiresAtMs <= 0L) return true
        return nowMs + leewayMs >= expiresAtMs
    }

    fun isRecentlyRefreshed(
        lastRefreshedAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        cooldownMs: Long = RECENT_REFRESH_COOLDOWN_MS
    ): Boolean {
        if (lastRefreshedAtMs <= 0L) return false
        val elapsed = nowMs - lastRefreshedAtMs
        return elapsed in 0L..cooldownMs
    }

    /**
     * Double-checked locking rule: if another thread/coroutine rotated the access token while we
     * were waiting on the lock, reuse it as long as it is not strictly expired (or was just refreshed),
     * avoiding unnecessary back-to-back refresh-token rotations under clock skew or short TTLs.
     */
    fun shouldReuseExistingToken(
        accessTokenUsed: String?,
        savedAccessToken: String,
        savedExpiresAtMs: Long,
        lastRefreshedAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (accessTokenUsed.isNullOrBlank()) return false
        if (savedAccessToken.isBlank() || savedAccessToken == accessTokenUsed) return false
        return !isExpired(savedExpiresAtMs, nowMs) || isRecentlyRefreshed(lastRefreshedAtMs, nowMs)
    }

    /**
     * Merges a refresh response with the previous saved token without mutating either input:
     * - Preserves the existing refresh token when the server omits or blanks `refresh_token`.
     * - Preserves the existing scope when the server omits or blanks `scope`.
     * - Normalizes `expiresIn` to epoch milliseconds.
     */
    fun mergeTokenForRefresh(
        previous: MangaBakaToken,
        fresh: MangaBakaToken,
        nowMs: Long = System.currentTimeMillis()
    ): MangaBakaToken {
        val expiresAtMs = normalizeExpiresAtMs(fresh.expiresIn, nowMs)
        return fresh.copy(
            expiresIn = expiresAtMs,
            refreshToken = fresh.refreshToken?.takeIf { it.isNotBlank() } ?: previous.refreshToken?.takeIf { it.isNotBlank() },
            scope = fresh.scope?.takeIf { it.isNotBlank() } ?: previous.scope?.takeIf { it.isNotBlank() }
        )
    }

    /**
     * Returns whether the given scope string includes `offline_access`.
     * Returns `null` when scope was not reported by the server.
     */
    fun hasOfflineAccess(scope: String?): Boolean? {
        val clean = scope?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return clean.split(Regex("\\s+")).contains("offline_access")
    }

    /**
     * Classifies an error response from the OAuth token endpoint.
     *
     * Only explicit `invalid_grant` or `invalid_token` on HTTP 400/401 from the refresh endpoint
     * itself is treated as terminal revocation. `unauthorized_client`, `invalid_request`,
     * `temporarily_unavailable`, `server_error`, 403, 429, 5xx, and unparseable responses are
     * treated as non-terminal so transient or config issues never wipe a user's session.
     */
    fun classifyOAuthError(httpCode: Int, bodyText: String): OAuthErrorClassification {
        val obj = runCatching {
            json.parseToJsonElement(bodyText) as? JsonObject
        }.getOrNull()

        val errorCode = (obj?.get("error") as? JsonPrimitive)
            ?.takeIf { it.isString }
            ?.content
            ?.trim()
            ?.lowercase()
            ?.takeIf { it.isNotEmpty() }

        val rawDescription = (obj?.get("error_description") as? JsonPrimitive)
            ?.takeIf { it.isString }
            ?.content
            ?.let(::sanitizeDiagnosticText)

        val isTerminal = (httpCode == 400 || httpCode == 401) &&
            (errorCode == "invalid_grant" || errorCode == "invalid_token")

        return OAuthErrorClassification(
            errorCode = errorCode,
            sanitizedDescription = rawDescription,
            isTerminalRevocation = isTerminal
        )
    }

    /** Strips anything resembling a token/secret and caps length for safe logging. */
    fun sanitizeDiagnosticText(raw: String): String {
        val singleLine = raw.replace(Regex("\\s+"), " ").trim()
        val redacted = sensitiveValueRegex.replace(singleLine, "[REDACTED]")
        return if (redacted.length > MAX_ERROR_DETAIL_LEN) {
            redacted.take(MAX_ERROR_DETAIL_LEN) + "..."
        } else {
            redacted
        }
    }

    /** Never leaks token content; only reports presence and length. */
    fun redactPresence(value: String?): String =
        if (value.isNullOrBlank()) "missing" else "present(len=${value.length})"
}
