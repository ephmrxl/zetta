package eu.kanade.tachiyomi.network.interceptor

import ani.dantotsu.connections.mangabaka.MangaBaka
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/**
 * Synchronized OkHttp Authenticator that refreshes the MangaBaka access token
 * on HTTP 401 Unauthorized responses and retries the failed request once with the new token.
 */
class MangaBakaAuthenticator : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.code != 401) return null
        val request = response.request
        if (!request.isAuthenticatedMangaBakaRequest()) return null
        if (responseCount(response) >= 2) return null

        val failedBearer = request.bearerToken()
        return when (
            val result = MangaBaka.refreshTokenBlocking(
                staleAccessToken = failedBearer,
                force = true,
                caller = "authenticator_401"
            )
        ) {
            is MangaBaka.RefreshResult.Success -> request.newBuilder()
                .header("Authorization", "Bearer ${result.token.accessToken}")
                .build()
            MangaBaka.RefreshResult.Revoked, MangaBaka.RefreshResult.TransientError -> null
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}
