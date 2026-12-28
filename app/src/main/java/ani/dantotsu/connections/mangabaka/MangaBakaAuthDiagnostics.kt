package ani.dantotsu.connections.mangabaka

import android.util.Log
import ani.dantotsu.settings.saving.PrefManager
import ani.dantotsu.util.Logger
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Non-sensitive structured diagnostics for MangaBaka OAuth/session events.
 * NEVER records raw access tokens, refresh tokens, auth codes, or PKCE verifiers.
 */
internal object MangaBakaAuthDiagnostics {
    const val LOG_TAG = "MangaBakaAuth"
    private const val MAX_EVENTS = 25

    private const val KEY_LAST_EVENT = "mb_diag_last_event"
    private const val KEY_LAST_CALLER = "mb_diag_last_caller"
    private const val KEY_LAST_HTTP = "mb_diag_last_http"
    private const val KEY_LAST_ERROR = "mb_diag_last_error"
    private const val KEY_LAST_ERROR_DETAIL = "mb_diag_last_error_detail"
    private const val KEY_LAST_AT_MS = "mb_diag_last_at_ms"
    private const val KEY_LAST_REFRESH_OK_MS = "mb_diag_last_refresh_ok_ms"
    private const val KEY_LAST_LIFETIME_MS = "mb_diag_last_lifetime_ms"
    private const val KEY_LAST_CLEAR_REASON = "mb_diag_last_clear_reason"
    private const val KEY_LAST_CLEAR_AT_MS = "mb_diag_last_clear_at_ms"
    private const val KEY_REFRESH_OK_COUNT = "mb_diag_refresh_ok_count"
    private const val KEY_REFRESH_FAIL_COUNT = "mb_diag_refresh_fail_count"

    data class Event(
        val timestampMs: Long,
        val event: String,
        val caller: String,
        val httpStatus: Int? = null,
        val errorCode: String? = null,
        val errorDetail: String? = null,
        val hasAccessToken: Boolean = false,
        val hasRefreshToken: Boolean = false,
        val refreshRotated: Boolean? = null,
        val expiresAtMs: Long = 0L,
        val hasOfflineAccess: Boolean? = null,
        val persistedOk: Boolean? = null,
        val note: String? = null
    ) {
        fun formatLine(): String = buildString {
            append(formatUtc(timestampMs))
            append(" event=").append(event)
            append(" caller=").append(caller)
            httpStatus?.let { append(" http=").append(it) }
            errorCode?.let { append(" error=").append(it) }
            errorDetail?.let { append(" detail=\"").append(it).append('"') }
            append(" hasAccess=").append(hasAccessToken)
            append(" hasRefresh=").append(hasRefreshToken)
            refreshRotated?.let { append(" rotated=").append(it) }
            if (expiresAtMs > 0L) append(" expiresAtMs=").append(expiresAtMs)
            hasOfflineAccess?.let { append(" offlineAccess=").append(it) }
            persistedOk?.let { append(" persistedOk=").append(it) }
            note?.let { append(" note=").append(MangaBakaAuthPolicy.sanitizeDiagnosticText(it)) }
        }
    }

    private val lock = Any()
    private val events = ArrayDeque<Event>(MAX_EVENTS)

    fun lastRefreshOkAtMs(): Long = runCatching {
        PrefManager.getCustomVal(KEY_LAST_REFRESH_OK_MS, 0L)
    }.getOrDefault(0L)

    fun lastLifetimeMs(): Long = runCatching {
        PrefManager.getCustomVal(KEY_LAST_LIFETIME_MS, 0L)
    }.getOrDefault(0L)

    fun record(
        event: String,
        caller: String,
        httpStatus: Int? = null,
        errorCode: String? = null,
        errorDetail: String? = null,
        hasAccessToken: Boolean = false,
        hasRefreshToken: Boolean = false,
        refreshRotated: Boolean? = null,
        expiresAtMs: Long = 0L,
        lifetimeMs: Long? = null,
        hasOfflineAccess: Boolean? = null,
        persistedOk: Boolean? = null,
        clearReason: String? = null,
        note: String? = null,
        warn: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        val entry = Event(
            timestampMs = now,
            event = event,
            caller = caller,
            httpStatus = httpStatus,
            errorCode = errorCode,
            errorDetail = errorDetail?.let(MangaBakaAuthPolicy::sanitizeDiagnosticText),
            hasAccessToken = hasAccessToken,
            hasRefreshToken = hasRefreshToken,
            refreshRotated = refreshRotated,
            expiresAtMs = expiresAtMs,
            hasOfflineAccess = hasOfflineAccess,
            persistedOk = persistedOk,
            note = note
        )

        synchronized(lock) {
            if (events.size >= MAX_EVENTS) events.removeFirst()
            events.addLast(entry)
        }

        val line = entry.formatLine()
        runCatching {
            if (warn) Log.w(LOG_TAG, line) else Log.i(LOG_TAG, line)
        }
        runCatching {
            Logger.log("[$LOG_TAG] $line")
        }

        runCatching {
            PrefManager.setCustomVal(KEY_LAST_EVENT, event)
            PrefManager.setCustomVal(KEY_LAST_CALLER, caller)
            PrefManager.setCustomVal(KEY_LAST_HTTP, httpStatus ?: -1)
            PrefManager.setCustomVal(KEY_LAST_ERROR, errorCode ?: "")
            PrefManager.setCustomVal(KEY_LAST_ERROR_DETAIL, entry.errorDetail ?: "")
            PrefManager.setCustomVal(KEY_LAST_AT_MS, now)
            if (event == "REFRESH_SUCCESS") {
                PrefManager.setCustomVal(KEY_LAST_REFRESH_OK_MS, now)
                val count = PrefManager.getCustomVal(KEY_REFRESH_OK_COUNT, 0)
                PrefManager.setCustomVal(KEY_REFRESH_OK_COUNT, count + 1)
            } else if (event == "REFRESH_TRANSIENT" || event == "REFRESH_REVOKED" || event == "REFRESH_SKIPPED") {
                val count = PrefManager.getCustomVal(KEY_REFRESH_FAIL_COUNT, 0)
                PrefManager.setCustomVal(KEY_REFRESH_FAIL_COUNT, count + 1)
            }
            if (lifetimeMs != null && lifetimeMs > 0L) {
                PrefManager.setCustomVal(KEY_LAST_LIFETIME_MS, lifetimeMs)
            }
            if (clearReason != null) {
                PrefManager.setCustomVal(KEY_LAST_CLEAR_REASON, clearReason)
                PrefManager.setCustomVal(KEY_LAST_CLEAR_AT_MS, now)
            }
        }
    }

    fun recentEvents(): List<Event> = synchronized(lock) { events.toList() }

    fun compactSummary(saved: MangaBakaToken?): String {
        val now = System.currentTimeMillis()
        val hasAccess = !saved?.accessToken.isNullOrBlank()
        val hasRefresh = !saved?.refreshToken.isNullOrBlank()
        val exp = saved?.expiresIn ?: 0L
        val ttlPart = if (exp > 0L) {
            val mins = (exp - now) / 60_000L
            if (mins >= 0) "exp=${mins}m" else "expired=${-mins}m"
        } else {
            "exp=none"
        }
        val lastEvent = runCatching { PrefManager.getCustomVal(KEY_LAST_EVENT, "none") }.getOrDefault("none")
        val lastHttp = runCatching { PrefManager.getCustomVal(KEY_LAST_HTTP, -1) }.getOrDefault(-1)
        val lastErr = runCatching { PrefManager.getCustomVal(KEY_LAST_ERROR, "") }.getOrDefault("")
        return buildString {
            append("A:").append(if (hasAccess) "yes" else "no")
            append(" R:").append(if (hasRefresh) "yes" else "no")
            append(" · ").append(ttlPart)
            append(" · last=").append(lastEvent)
            if (lastHttp > 0) append("($lastHttp)")
            if (lastErr.isNotBlank()) append(" [$lastErr]")
        }
    }

    fun fullReport(saved: MangaBakaToken?): String = buildString {
        val now = System.currentTimeMillis()
        appendLine("MangaBaka Auth Diagnostics (no secrets)")
        appendLine("time=${formatUtc(now)} ($now)")
        appendLine("access=${MangaBakaAuthPolicy.redactPresence(saved?.accessToken)}")
        appendLine("refresh=${MangaBakaAuthPolicy.redactPresence(saved?.refreshToken)}")
        appendLine("expiresAtMs=${saved?.expiresIn ?: 0L}")
        appendLine("offlineAccess=${MangaBakaAuthPolicy.hasOfflineAccess(saved?.scope)}")
        appendLine("scope=${saved?.scope ?: "missing"}")
        runCatching {
            appendLine("lastEvent=${PrefManager.getCustomVal(KEY_LAST_EVENT, "none")} caller=${PrefManager.getCustomVal(KEY_LAST_CALLER, "none")} at=${PrefManager.getCustomVal(KEY_LAST_AT_MS, 0L)}")
            appendLine("lastHttp=${PrefManager.getCustomVal(KEY_LAST_HTTP, -1)} error=${PrefManager.getCustomVal(KEY_LAST_ERROR, "")} detail=${PrefManager.getCustomVal(KEY_LAST_ERROR_DETAIL, "")}")
            appendLine("lastRefreshOkMs=${PrefManager.getCustomVal(KEY_LAST_REFRESH_OK_MS, 0L)} okCount=${PrefManager.getCustomVal(KEY_REFRESH_OK_COUNT, 0)} failCount=${PrefManager.getCustomVal(KEY_REFRESH_FAIL_COUNT, 0)}")
            appendLine("lastClearReason=${PrefManager.getCustomVal(KEY_LAST_CLEAR_REASON, "none")} at=${PrefManager.getCustomVal(KEY_LAST_CLEAR_AT_MS, 0L)}")
        }
        appendLine("--- Recent Events ---")
        recentEvents().forEach { appendLine(it.formatLine()) }
    }

    private fun formatUtc(ms: Long): String = runCatching {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }.format(Date(ms))
    }.getOrDefault(ms.toString())
}
