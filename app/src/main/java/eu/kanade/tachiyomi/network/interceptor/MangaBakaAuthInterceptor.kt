package eu.kanade.tachiyomi.network.interceptor

import ani.dantotsu.connections.mangabaka.MangaBaka
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

internal fun Request.isAuthenticatedMangaBakaRequest(): Boolean {
    val host = url.host.lowercase()
    val path = url.encodedPath
    if (path.startsWith("/auth/oauth2/token") || path.startsWith("/auth/oauth2/authorize")) {
        return false
    }
    val isMangaBakaTarget = host == "api.mangabaka.org" ||
        (host == "mangabaka.org" && path.startsWith("/auth/oauth2/userinfo"))
    if (!isMangaBakaTarget) return false
    val auth = header("Authorization")
    return !auth.isNullOrBlank() && auth.startsWith("Bearer ", ignoreCase = true)
}

internal fun Request.bearerToken(): String? {
    val auth = header("Authorization") ?: return null
    if (!auth.startsWith("Bearer ", ignoreCase = true)) return null
    return auth.substring(7).trim().takeIf { it.isNotEmpty() }
}

/**
 * Proactively refreshes the MangaBaka access token when it is near expiry
 * before sending an authenticated API request. Unauthenticated public catalog
 * requests are left untouched so MangaBaka's CDN caching continues to work.
 */
class MangaBakaAuthInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (!original.isAuthenticatedMangaBakaRequest()) {
            return chain.proceed(original)
        }

        val currentBearer = original.bearerToken()
        val requestToSend = if (MangaBaka.isTokenNearExpiry()) {
            when (
                val result = MangaBaka.refreshTokenBlocking(
                    staleAccessToken = currentBearer,
                    force = false,
                    caller = "interceptor"
                )
            ) {
                is MangaBaka.RefreshResult.Success -> original.newBuilder()
                    .header("Authorization", "Bearer ${result.token.accessToken}")
                    .build()
                MangaBaka.RefreshResult.Revoked, MangaBaka.RefreshResult.TransientError -> original
            }
        } else {
            val latest = MangaBaka.currentAccessToken()?.takeIf { it.isNotBlank() }
            if (latest != null && latest != currentBearer) {
                original.newBuilder()
                    .header("Authorization", "Bearer $latest")
                    .build()
            } else {
                original
            }
        }

        return chain.proceed(requestToSend)
    }
}
