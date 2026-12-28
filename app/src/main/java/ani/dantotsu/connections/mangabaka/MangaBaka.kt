package ani.dantotsu.connections.mangabaka

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import ani.dantotsu.Mapper
import ani.dantotsu.okHttpClient
import ani.dantotsu.openLinkInBrowser
import ani.dantotsu.settings.saving.PrefManager
import ani.dantotsu.settings.saving.PrefName
import ani.dantotsu.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Authenticator
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

object MangaBaka {
    val query: MangaBakaQueries = MangaBakaQueries()
    val stacks: MangaBakaStacks = MangaBakaStacks()
    val lists: MangaBakaLibraryLists = MangaBakaLibraryLists()
    val feeds: MangaBakaFeeds = MangaBakaFeeds()
    const val clientId = "NdZDwxSEMCdPvWmGOkOXbviYOyJjqZpd"
    const val redirectUri = "dantotsu://mangabaka"
    const val apiHost = "https://api.mangabaka.org/v1"
    const val oauthHost = "https://mangabaka.org/auth/oauth2"

    @Volatile
    var username: String? = null
    @Volatile
    var avatar: String? = null
    @Volatile
    var token: String? = null
    @Volatile
    var userId: String? = null
    @Volatile
    var chaptersRead: Int? = null

    sealed class RefreshResult {
        data class Success(val token: MangaBakaToken) : RefreshResult()
        /** The refresh endpoint definitively returned invalid_grant / invalid_token. */
        data object Revoked : RefreshResult()
        /** Transient failure (offline, timeout, 429, 5xx, parse error, non-revocation 4xx, or missing refresh token). */
        data object TransientError : RefreshResult()
    }

    fun loginIntent(context: Context) {
        val verifierBytes = ByteArray(64)
        SecureRandom().nextBytes(verifierBytes)
        val codeVerifier = Base64.encodeToString(
            verifierBytes,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        PrefManager.setVal(PrefName.MangaBakaCodeChallenge, codeVerifier)

        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        val codeChallenge = Base64.encodeToString(
            digest,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )

        val stateBytes = ByteArray(16)
        SecureRandom().nextBytes(stateBytes)
        val state = Base64.encodeToString(
            stateBytes,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )

        val request = "$oauthHost/authorize?" +
            "client_id=$clientId" +
            "&redirect_uri=${Uri.encode(redirectUri)}" +
            "&response_type=code" +
            "&code_challenge=$codeChallenge" +
            "&code_challenge_method=S256" +
            "&scope=${Uri.encode(SCOPES)}" +
            "&state=$state" +
            "&prompt=consent"

        try {
            CustomTabsIntent.Builder().build().launchUrl(
                context,
                Uri.parse(request)
            )
        } catch (e: ActivityNotFoundException) {
            openLinkInBrowser(request)
        }
    }

    private val refreshLock = ReentrantLock()
    private val sessionReadLock = Any()

    @Volatile
    private var lastRefreshedAtMs: Long = 0L

    private fun refreshClient(): OkHttpClient = runCatching {
        okHttpClient.newBuilder()
            .authenticator(Authenticator.NONE)
            .cache(null)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }.getOrElse {
        OkHttpClient.Builder()
            .authenticator(Authenticator.NONE)
            .cache(null)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Single source of truth for the active access token.
     * Hydrates from SharedPreferences if in-memory state was cleared by process death.
     */
    fun currentAccessToken(): String? {
        token?.takeIf { it.isNotBlank() }?.let { return it }
        val saved = loadSavedToken() ?: return null
        token = saved.accessToken
        return saved.accessToken
    }

    fun isTokenNearExpiry(expiresAtMs: Long = currentExpiresAt()): Boolean {
        val leewayMs = MangaBakaAuthPolicy.computeExpiryLeewayMs(MangaBakaAuthDiagnostics.lastLifetimeMs())
        return MangaBakaAuthPolicy.isNearExpiry(expiresAtMs = expiresAtMs, leewayMs = leewayMs)
    }

    fun currentExpiresAt(): Long {
        val explicit = PrefManager.getVal(PrefName.MangaBakaExpiresAt, 0L)
        if (explicit > 0L) return explicit
        return loadSavedToken()?.expiresIn ?: 0L
    }

    /**
     * Reads saved credentials from explicit primitive SharedPreferences keys,
     * recovering transparently from legacy serialized [PrefName.MangaBakaToken]
     * if either the entire record or its `refreshToken` / `scope` is missing.
     */
    fun loadSavedToken(): MangaBakaToken? = synchronized(sessionReadLock) {
        val access = PrefManager.getVal(PrefName.MangaBakaAccessToken, null as String?)
        if (!access.isNullOrBlank()) {
            var refresh = PrefManager.getVal(PrefName.MangaBakaRefreshToken, null as String?)
                ?.takeIf { it.isNotBlank() }
            var expiresAt = PrefManager.getVal(PrefName.MangaBakaExpiresAt, 0L)
            var scope = PrefManager.getVal(PrefName.MangaBakaScope, null as String?)
                ?.takeIf { it.isNotBlank() }

            if (refresh == null || expiresAt <= 0L || scope == null) {
                val legacy = runCatching {
                    PrefManager.getNullableVal<MangaBakaToken>(PrefName.MangaBakaToken, null)
                }.getOrNull()
                if (legacy != null && legacy.accessToken == access) {
                    var recovered = false
                    if (refresh == null && !legacy.refreshToken.isNullOrBlank()) {
                        refresh = legacy.refreshToken
                        recovered = true
                    }
                    if (expiresAt <= 0L && legacy.expiresIn > 0L) {
                        expiresAt = MangaBakaAuthPolicy.normalizeExpiresAtMs(legacy.expiresIn)
                        recovered = true
                    }
                    if (scope == null && !legacy.scope.isNullOrBlank()) {
                        scope = legacy.scope
                        recovered = true
                    }
                    if (recovered) {
                        val merged = MangaBakaToken(
                            accessToken = access,
                            tokenType = "Bearer",
                            expiresIn = expiresAt,
                            refreshToken = refresh,
                            scope = scope
                        )
                        saveResponse(merged, preserveExistingRefreshToken = true, caller = "legacy_recover")
                        return@synchronized merged
                    }
                }
            }

            return@synchronized MangaBakaToken(
                accessToken = access,
                tokenType = "Bearer",
                expiresIn = expiresAt,
                refreshToken = refresh,
                scope = scope
            )
        }

        // One-time migration from legacy Java-serialized token blob.
        val legacy = runCatching {
            PrefManager.getNullableVal<MangaBakaToken>(PrefName.MangaBakaToken, null)
        }.getOrNull() ?: return@synchronized null
        if (legacy.accessToken.isBlank()) return@synchronized null
        val normalized = legacy.copy(expiresIn = MangaBakaAuthPolicy.normalizeExpiresAtMs(legacy.expiresIn))
        saveResponse(normalized, preserveExistingRefreshToken = true, caller = "legacy_migrate")
        return@synchronized normalized
    }

    /**
     * Single-flight token refresh serialized across OkHttp Interceptor, OkHttp Authenticator,
     * and all coroutines via [refreshLock] with double-checked locking.
     *
     * Never clears credentials on normal API 401s, network errors, timeouts, 403, 429, 5xx,
     * parse errors, `unauthorized_client`, or other non-revocation 4xx errors.
     * Only clears credentials when the refresh endpoint itself explicitly returns `invalid_grant`
     * or `invalid_token` on HTTP 400/401 for the currently persisted refresh token.
     */
    fun refreshTokenBlocking(
        staleAccessToken: String? = null,
        force: Boolean = false,
        caller: String = "unknown"
    ): RefreshResult {
        val accessTokenUsed = staleAccessToken ?: token
        return refreshLock.withLock {
            val nowMs = System.currentTimeMillis()
            val savedToken = loadSavedToken()
            if (savedToken == null) {
                MangaBakaAuthDiagnostics.record(
                    event = "REFRESH_SKIPPED",
                    caller = caller,
                    hasAccessToken = false,
                    hasRefreshToken = false,
                    note = "no_saved_token",
                    warn = true
                )
                return@withLock RefreshResult.Revoked
            }
            val hasRefresh = !savedToken.refreshToken.isNullOrBlank()
            val lastOkMs = maxOf(lastRefreshedAtMs, MangaBakaAuthDiagnostics.lastRefreshOkAtMs())

            // Double-checked locking: reuse rotated token if another caller already refreshed it.
            if (MangaBakaAuthPolicy.shouldReuseExistingToken(
                    accessTokenUsed = accessTokenUsed,
                    savedAccessToken = savedToken.accessToken,
                    savedExpiresAtMs = savedToken.expiresIn,
                    lastRefreshedAtMs = lastOkMs,
                    nowMs = nowMs
                )
            ) {
                token = savedToken.accessToken
                MangaBakaAuthDiagnostics.record(
                    event = "REFRESH_REUSED",
                    caller = caller,
                    hasAccessToken = true,
                    hasRefreshToken = hasRefresh,
                    expiresAtMs = savedToken.expiresIn,
                    hasOfflineAccess = MangaBakaAuthPolicy.hasOfflineAccess(savedToken.scope),
                    note = "rotated_by_peer"
                )
                return@withLock RefreshResult.Success(savedToken)
            }

            if (!force && !isTokenNearExpiry(savedToken.expiresIn)) {
                token = savedToken.accessToken
                return@withLock RefreshResult.Success(savedToken)
            }

            val refreshTok = savedToken.refreshToken?.takeIf { it.isNotBlank() }
            if (refreshTok == null) {
                MangaBakaAuthDiagnostics.record(
                    event = "REFRESH_SKIPPED",
                    caller = caller,
                    hasAccessToken = true,
                    hasRefreshToken = false,
                    expiresAtMs = savedToken.expiresIn,
                    hasOfflineAccess = MangaBakaAuthPolicy.hasOfflineAccess(savedToken.scope),
                    note = "missing_refresh_token",
                    warn = true
                )
                return@withLock RefreshResult.TransientError
            }

            try {
                val formBody = FormBody.Builder()
                    .add("client_id", clientId)
                    .add("grant_type", "refresh_token")
                    .add("refresh_token", refreshTok)
                    .build()

                val request = Request.Builder()
                    .url("$oauthHost/token")
                    .removeHeader("Authorization")
                    .header("Accept", "application/json")
                    .header("Cache-Control", "no-store")
                    .post(formBody)
                    .build()

                refreshClient().newCall(request).execute().use { response ->
                    val code = response.code
                    val bodyText = response.body.string()

                    when {
                        code in 200..299 -> {
                            val parsed = runCatching {
                                Mapper.json.decodeFromString<MangaBakaToken>(bodyText)
                            }.getOrNull()
                            if (parsed == null || parsed.accessToken.isBlank()) {
                                MangaBakaAuthDiagnostics.record(
                                    event = "REFRESH_TRANSIENT",
                                    caller = caller,
                                    httpStatus = code,
                                    errorCode = "parse_error",
                                    hasAccessToken = true,
                                    hasRefreshToken = hasRefresh,
                                    expiresAtMs = savedToken.expiresIn,
                                    warn = true
                                )
                                return@withLock RefreshResult.TransientError
                            }
                            val responseTimeMs = System.currentTimeMillis()
                            val rawLifetimeMs = if (parsed.expiresIn in 1L..MangaBakaAuthPolicy.EPOCH_SECONDS_THRESHOLD) {
                                parsed.expiresIn * 1_000L
                            } else {
                                null
                            }
                            val rotated = !parsed.refreshToken.isNullOrBlank() && parsed.refreshToken != refreshTok
                            val merged = MangaBakaAuthPolicy.mergeTokenForRefresh(
                                previous = savedToken,
                                fresh = parsed,
                                nowMs = responseTimeMs
                            )
                            // Persist synchronously BEFORE releasing refreshLock so concurrent callers never reuse an old token.
                            val persistedOk = saveResponse(
                                res = merged,
                                preserveExistingRefreshToken = true,
                                caller = caller
                            )
                            lastRefreshedAtMs = responseTimeMs
                            MangaBakaAuthDiagnostics.record(
                                event = "REFRESH_SUCCESS",
                                caller = caller,
                                httpStatus = code,
                                hasAccessToken = true,
                                hasRefreshToken = !merged.refreshToken.isNullOrBlank(),
                                refreshRotated = rotated,
                                expiresAtMs = merged.expiresIn,
                                lifetimeMs = rawLifetimeMs,
                                hasOfflineAccess = MangaBakaAuthPolicy.hasOfflineAccess(merged.scope),
                                persistedOk = persistedOk,
                                warn = !persistedOk
                            )
                            RefreshResult.Success(merged)
                        }
                        code == 400 || code == 401 -> {
                            val classified = MangaBakaAuthPolicy.classifyOAuthError(code, bodyText)
                            if (classified.isTerminalRevocation) {
                                val clearReason = "refresh_revoked_http_${code}_${classified.errorCode ?: "unknown"}"
                                MangaBakaAuthDiagnostics.record(
                                    event = "REFRESH_REVOKED",
                                    caller = caller,
                                    httpStatus = code,
                                    errorCode = classified.errorCode,
                                    errorDetail = classified.sanitizedDescription,
                                    hasAccessToken = true,
                                    hasRefreshToken = hasRefresh,
                                    expiresAtMs = savedToken.expiresIn,
                                    hasOfflineAccess = MangaBakaAuthPolicy.hasOfflineAccess(savedToken.scope),
                                    clearReason = clearReason,
                                    warn = true
                                )
                                removeSavedToken(reason = clearReason)
                                RefreshResult.Revoked
                            } else {
                                MangaBakaAuthDiagnostics.record(
                                    event = "REFRESH_TRANSIENT",
                                    caller = caller,
                                    httpStatus = code,
                                    errorCode = classified.errorCode ?: "non_revocation_4xx",
                                    errorDetail = classified.sanitizedDescription,
                                    hasAccessToken = true,
                                    hasRefreshToken = hasRefresh,
                                    expiresAtMs = savedToken.expiresIn,
                                    hasOfflineAccess = MangaBakaAuthPolicy.hasOfflineAccess(savedToken.scope),
                                    note = "session_kept",
                                    warn = true
                                )
                                RefreshResult.TransientError
                            }
                        }
                        else -> {
                            val classified = MangaBakaAuthPolicy.classifyOAuthError(code, bodyText)
                            MangaBakaAuthDiagnostics.record(
                                event = "REFRESH_TRANSIENT",
                                caller = caller,
                                httpStatus = code,
                                errorCode = classified.errorCode ?: "http_$code",
                                errorDetail = classified.sanitizedDescription,
                                hasAccessToken = true,
                                hasRefreshToken = hasRefresh,
                                expiresAtMs = savedToken.expiresIn,
                                note = "session_kept",
                                warn = true
                            )
                            RefreshResult.TransientError
                        }
                    }
                }
            } catch (e: Exception) {
                MangaBakaAuthDiagnostics.record(
                    event = "REFRESH_TRANSIENT",
                    caller = caller,
                    errorCode = e.javaClass.simpleName,
                    errorDetail = e.message,
                    hasAccessToken = true,
                    hasRefreshToken = hasRefresh,
                    expiresAtMs = savedToken.expiresIn,
                    note = "exception_session_kept",
                    warn = true
                )
                RefreshResult.TransientError
            }
        }
    }

    suspend fun refreshToken(
        staleAccessToken: String? = token,
        force: Boolean = false,
        caller: String = "coroutine"
    ): MangaBakaToken? = withContext(Dispatchers.IO) {
        when (val result = refreshTokenBlocking(staleAccessToken = staleAccessToken, force = force, caller = caller)) {
            is RefreshResult.Success -> result.token
            RefreshResult.Revoked, RefreshResult.TransientError -> null
        }
    }

    suspend fun getSavedToken(): Boolean {
        val saved = loadSavedToken() ?: return false
        token = saved.accessToken
        username = PrefManager.getVal(PrefName.MangaBakaUserName, null as String?)
        avatar = PrefManager.getVal(PrefName.MangaBakaAvatar, null as String?)
        userId = PrefManager.getVal(PrefName.MangaBakaUserId, null as String?)

        MangaBakaAuthDiagnostics.record(
            event = "HYDRATE",
            caller = "startup",
            hasAccessToken = saved.accessToken.isNotBlank(),
            hasRefreshToken = !saved.refreshToken.isNullOrBlank(),
            expiresAtMs = saved.expiresIn,
            hasOfflineAccess = MangaBakaAuthPolicy.hasOfflineAccess(saved.scope)
        )

        if (isTokenNearExpiry(saved.expiresIn)) {
            val result = withContext(Dispatchers.IO) {
                refreshTokenBlocking(staleAccessToken = saved.accessToken, force = false, caller = "startup")
            }
            if (result is RefreshResult.Revoked) {
                return false
            }
            // On TransientError, keep saved credentials & in-memory token so the user stays logged in.
        }
        return currentAccessToken() != null
    }

    /** Everything the app asks for. Stacks need stack.read / stack.write, added later than the rest. */
    private const val SCOPES = "openid profile library.read library.write stack.read stack.write offline_access"

    /**
     * Whether the saved login was granted [scope]. Logins from before Stacks lack the stack scopes;
     * the app then asks the user to log in again instead of sending requests that would fail.
     * A token that does not list its scopes is assumed to have them.
     */
    fun hasScope(scope: String): Boolean {
        val granted = loadSavedToken()?.scope ?: return currentAccessToken() != null
        return granted.split(' ').contains(scope)
    }

    fun removeSavedToken(reason: String = "user_logout") {
        refreshLock.withLock {
            val hadAccess = !token.isNullOrBlank() ||
                !PrefManager.getVal(PrefName.MangaBakaAccessToken, null as String?).isNullOrBlank()
            val hadRefresh = !PrefManager.getVal(PrefName.MangaBakaRefreshToken, null as String?).isNullOrBlank()
            MangaBakaAuthDiagnostics.record(
                event = if (reason.startsWith("refresh_revoked")) "LOGOUT_REVOKED" else "LOGOUT_USER",
                caller = reason,
                hasAccessToken = hadAccess,
                hasRefreshToken = hadRefresh,
                clearReason = reason,
                warn = reason.startsWith("refresh_revoked")
            )
            token = null
            username = null
            avatar = null
            userId = null
            chaptersRead = null
            lastRefreshedAtMs = 0L
            lists.clear()
            PrefManager.commitProtected {
                remove(PrefName.MangaBakaToken.name)
                remove(PrefName.MangaBakaAccessToken.name)
                remove(PrefName.MangaBakaRefreshToken.name)
                remove(PrefName.MangaBakaExpiresAt.name)
                remove(PrefName.MangaBakaScope.name)
                remove(PrefName.MangaBakaUserName.name)
                remove(PrefName.MangaBakaAvatar.name)
                remove(PrefName.MangaBakaUserId.name)
                remove(PrefName.MangaBakaCodeChallenge.name)
            }
        }
    }

    /**
     * Atomically persists a MangaBaka token session to protected SharedPreferences with read-back
     * verification and updates in-memory [token].
     *
     * When [preserveExistingRefreshToken] is `true`, an omitted/blank `refreshToken` or `scope`
     * will never erase the currently persisted value.
     */
    fun saveResponse(
        res: MangaBakaToken,
        preserveExistingRefreshToken: Boolean = true,
        caller: String = "save_response"
    ): Boolean = refreshLock.withLock {
        val nowMs = System.currentTimeMillis()
        val expiresAt = MangaBakaAuthPolicy.normalizeExpiresAtMs(res.expiresIn, nowMs)
        val existingRefresh = if (preserveExistingRefreshToken) {
            PrefManager.getVal(PrefName.MangaBakaRefreshToken, null as String?)?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val existingScope = if (preserveExistingRefreshToken) {
            PrefManager.getVal(PrefName.MangaBakaScope, null as String?)?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val effectiveRefresh = res.refreshToken?.takeIf { it.isNotBlank() } ?: existingRefresh
        val effectiveScope = res.scope?.takeIf { it.isNotBlank() } ?: existingScope

        val stored = res.copy(
            expiresIn = expiresAt,
            refreshToken = effectiveRefresh,
            scope = effectiveScope
        )
        val encoded = PrefManager.encodeSerializable(stored)
        val committed = PrefManager.commitProtected {
            putString(PrefName.MangaBakaAccessToken.name, stored.accessToken)
            if (!stored.refreshToken.isNullOrBlank()) {
                putString(PrefName.MangaBakaRefreshToken.name, stored.refreshToken)
            } else if (!preserveExistingRefreshToken) {
                remove(PrefName.MangaBakaRefreshToken.name)
            }
            putLong(PrefName.MangaBakaExpiresAt.name, expiresAt)
            if (!stored.scope.isNullOrBlank()) {
                putString(PrefName.MangaBakaScope.name, stored.scope)
            } else if (!preserveExistingRefreshToken) {
                remove(PrefName.MangaBakaScope.name)
            }
            if (encoded != null) {
                putString(PrefName.MangaBakaToken.name, encoded)
            }
            if (caller == "login") {
                remove(PrefName.MangaBakaCodeChallenge.name)
            }
        }
        val readBackAccess = PrefManager.getVal(PrefName.MangaBakaAccessToken, null as String?)
        val readBackRefresh = PrefManager.getVal(PrefName.MangaBakaRefreshToken, null as String?)
        val verified = committed &&
            readBackAccess == stored.accessToken &&
            (stored.refreshToken.isNullOrBlank() || readBackRefresh == stored.refreshToken)

        token = stored.accessToken
        if (caller == "login" || !verified) {
            val rawLifetimeMs = if (res.expiresIn in 1L..MangaBakaAuthPolicy.EPOCH_SECONDS_THRESHOLD) {
                res.expiresIn * 1_000L
            } else {
                null
            }
            if (caller == "login") lastRefreshedAtMs = nowMs
            MangaBakaAuthDiagnostics.record(
                event = if (!verified) "SAVE_FAILED" else "LOGIN_SAVED",
                caller = caller,
                hasAccessToken = stored.accessToken.isNotBlank(),
                hasRefreshToken = !stored.refreshToken.isNullOrBlank(),
                expiresAtMs = expiresAt,
                lifetimeMs = rawLifetimeMs,
                hasOfflineAccess = MangaBakaAuthPolicy.hasOfflineAccess(stored.scope),
                persistedOk = verified,
                warn = !verified || stored.refreshToken.isNullOrBlank()
            )
        }
        verified
    }

    fun authDiagnosticSummary(): String = MangaBakaAuthDiagnostics.compactSummary(loadSavedToken())

    fun authDiagnosticReport(): String = MangaBakaAuthDiagnostics.fullReport(loadSavedToken())
}
