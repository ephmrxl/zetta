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

    /** Refresh proactively when the access token has less than 5 minutes remaining. */
    private const val EXPIRY_LEEWAY_MS = 5L * 60L * 1000L

    /** Threshold above which `expiresIn` is already an epoch millisecond timestamp. */
    private const val EPOCH_MS_THRESHOLD = 1_000_000_000_000L

    private const val LOG_TAG = "MangaBakaAuth"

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
        /** The refresh endpoint definitively returned invalid_grant / revoked token. */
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

    fun isTokenNearExpiry(expiresAtMs: Long = currentExpiresAt()): Boolean {
        if (expiresAtMs <= 0L) return true
        return System.currentTimeMillis() + EXPIRY_LEEWAY_MS >= expiresAtMs
    }

    fun currentExpiresAt(): Long {
        val explicit = PrefManager.getVal(PrefName.MangaBakaExpiresAt, 0L)
        if (explicit > 0L) return explicit
        return loadSavedToken()?.expiresIn ?: 0L
    }

    /**
     * Reads saved credentials from explicit primitive SharedPreferences keys,
     * migrating transparently from the legacy serialized [PrefName.MangaBakaToken] if needed.
     */
    fun loadSavedToken(): MangaBakaToken? {
        val access = PrefManager.getVal(PrefName.MangaBakaAccessToken, null as String?)
        if (!access.isNullOrBlank()) {
            val refresh = PrefManager.getVal(PrefName.MangaBakaRefreshToken, null as String?)
                ?.takeIf { it.isNotBlank() }
            val expiresAt = PrefManager.getVal(PrefName.MangaBakaExpiresAt, 0L)
            val scope = PrefManager.getVal(PrefName.MangaBakaScope, null as String?)
                ?.takeIf { it.isNotBlank() }
            return MangaBakaToken(
                accessToken = access,
                tokenType = "Bearer",
                expiresIn = expiresAt,
                refreshToken = refresh,
                scope = scope
            )
        }

        // One-time migration from legacy Java-serialized token blob.
        val legacy = PrefManager.getNullableVal<MangaBakaToken>(PrefName.MangaBakaToken, null)
            ?: return null
        if (legacy.accessToken.isBlank()) return null
        saveResponse(legacy)
        return legacy
    }

    /**
     * Refreshes the access token. Refresh tokens rotate and a reused one revokes the whole grant,
     * so only one refresh runs at a time via double-checked locking on [refreshLock].
     *
     * Never clears credentials on normal API 401s, network errors, timeouts, 429, 5xx, or non-revocation 4xx.
     * Only clears credentials when the refresh endpoint itself explicitly returns `invalid_grant`,
     * `invalid_token`, or `unauthorized_client`.
     */
    fun refreshTokenBlocking(
        staleAccessToken: String? = null,
        force: Boolean = false
    ): RefreshResult {
        val accessTokenUsed = staleAccessToken ?: token
        return refreshLock.withLock {
            val savedToken = loadSavedToken() ?: return@withLock RefreshResult.Revoked
            val hasRefresh = !savedToken.refreshToken.isNullOrBlank()

            // Double-checked locking: if another thread/coroutine already rotated the token, reuse it.
            if (accessTokenUsed != null &&
                savedToken.accessToken != accessTokenUsed &&
                !isTokenNearExpiry(savedToken.expiresIn)
            ) {
                token = savedToken.accessToken
                return@withLock RefreshResult.Success(savedToken)
            }

            if (!force && !isTokenNearExpiry(savedToken.expiresIn)) {
                token = savedToken.accessToken
                return@withLock RefreshResult.Success(savedToken)
            }

            val refreshTok = savedToken.refreshToken?.takeIf { it.isNotBlank() }
            if (refreshTok == null) {
                android.util.Log.w(
                    LOG_TAG,
                    "refresh skipped: hasRefreshToken=false expiresAt=${savedToken.expiresIn}"
                )
                Logger.log("MangaBaka refresh skipped: hasRefreshToken=false expiresAt=${savedToken.expiresIn}")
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
                                android.util.Log.w(
                                    LOG_TAG,
                                    "refresh parse failed: http=$code hasRefreshToken=$hasRefresh expiresAt=${savedToken.expiresIn}"
                                )
                                Logger.log("MangaBaka token refresh parse failed (http=$code)")
                                return@withLock RefreshResult.TransientError
                            }
                            // Preserve old refresh token and scope if server omitted them.
                            val merged = parsed.copy(
                                refreshToken = parsed.refreshToken?.takeIf { it.isNotBlank() } ?: refreshTok,
                                scope = parsed.scope?.takeIf { it.isNotBlank() } ?: savedToken.scope
                            )
                            // Persist synchronously BEFORE releasing refreshLock so concurrent callers never reuse an old token.
                            saveResponse(merged)
                            RefreshResult.Success(merged)
                        }
                        code == 400 || code == 401 -> {
                            val errorCode = parseOAuthErrorCode(bodyText)
                            val isDefinitiveRevocation = errorCode == "invalid_grant" ||
                                errorCode == "invalid_token" ||
                                errorCode == "unauthorized_client"
                            if (isDefinitiveRevocation) {
                                android.util.Log.w(
                                    LOG_TAG,
                                    "refresh revoked: http=$code error=$errorCode hasRefreshToken=$hasRefresh expiresAt=${savedToken.expiresIn}; clearing session"
                                )
                                Logger.log("MangaBaka refresh revoked (http=$code error=$errorCode); clearing session")
                                removeSavedToken()
                                RefreshResult.Revoked
                            } else {
                                android.util.Log.w(
                                    LOG_TAG,
                                    "refresh non-revocation error: http=$code error=${errorCode ?: "unknown"} hasRefreshToken=$hasRefresh expiresAt=${savedToken.expiresIn}; keeping session"
                                )
                                Logger.log("MangaBaka refresh non-revocation error (http=$code error=${errorCode ?: "unknown"}); keeping session")
                                RefreshResult.TransientError
                            }
                        }
                        else -> {
                            android.util.Log.w(
                                LOG_TAG,
                                "refresh transient failure: http=$code hasRefreshToken=$hasRefresh expiresAt=${savedToken.expiresIn}"
                            )
                            Logger.log("MangaBaka token refresh transient failure (http=$code)")
                            RefreshResult.TransientError
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w(
                    LOG_TAG,
                    "refresh exception: type=${e.javaClass.simpleName} hasRefreshToken=$hasRefresh expiresAt=${savedToken.expiresIn}"
                )
                Logger.log("MangaBaka token refresh error: ${e.javaClass.simpleName}")
                RefreshResult.TransientError
            }
        }
    }

    private fun parseOAuthErrorCode(bodyText: String): String? = runCatching {
        val obj = Mapper.json.parseToJsonElement(bodyText) as? kotlinx.serialization.json.JsonObject
        (obj?.get("error") as? kotlinx.serialization.json.JsonPrimitive)
            ?.takeIf { it.isString }
            ?.content
            ?.trim()
            ?.lowercase()
    }.getOrNull()

    suspend fun refreshToken(
        staleAccessToken: String? = token,
        force: Boolean = false
    ): MangaBakaToken? = withContext(Dispatchers.IO) {
        when (val result = refreshTokenBlocking(staleAccessToken = staleAccessToken, force = force)) {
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

        if (isTokenNearExpiry(saved.expiresIn)) {
            val result = withContext(Dispatchers.IO) {
                refreshTokenBlocking(staleAccessToken = saved.accessToken, force = false)
            }
            if (result is RefreshResult.Revoked) {
                return false
            }
            // On TransientError, keep saved credentials & in-memory token so the user stays logged in.
        }
        return token != null
    }

    /** Everything the app asks for. Stacks need stack.read / stack.write, added later than the rest. */
    private const val SCOPES = "openid profile library.read library.write stack.read stack.write offline_access"

    /**
     * Whether the saved login was granted [scope]. Logins from before Stacks lack the stack scopes;
     * the app then asks the user to log in again instead of sending requests that would fail.
     * A token that does not list its scopes is assumed to have them.
     */
    fun hasScope(scope: String): Boolean {
        val granted = loadSavedToken()?.scope ?: return token != null
        return granted.split(' ').contains(scope)
    }

    fun removeSavedToken() {
        token = null
        username = null
        avatar = null
        userId = null
        chaptersRead = null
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

    fun saveResponse(res: MangaBakaToken) {
        val expiresAt = when {
            res.expiresIn > EPOCH_MS_THRESHOLD -> res.expiresIn
            res.expiresIn > 0L -> System.currentTimeMillis() + (res.expiresIn * 1000L)
            else -> System.currentTimeMillis() + (3600L * 1000L)
        }
        res.expiresIn = expiresAt
        val stored = res.copy(expiresIn = expiresAt)
        val encoded = PrefManager.encodeSerializable(stored)
        PrefManager.commitProtected {
            putString(PrefName.MangaBakaAccessToken.name, stored.accessToken)
            if (!stored.refreshToken.isNullOrBlank()) {
                putString(PrefName.MangaBakaRefreshToken.name, stored.refreshToken)
            } else {
                remove(PrefName.MangaBakaRefreshToken.name)
            }
            putLong(PrefName.MangaBakaExpiresAt.name, expiresAt)
            if (!stored.scope.isNullOrBlank()) {
                putString(PrefName.MangaBakaScope.name, stored.scope)
            } else {
                remove(PrefName.MangaBakaScope.name)
            }
            if (encoded != null) {
                putString(PrefName.MangaBakaToken.name, encoded)
            }
        }
        token = stored.accessToken
    }
}
