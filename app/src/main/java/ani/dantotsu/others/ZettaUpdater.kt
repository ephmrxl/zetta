package ani.dantotsu.others

import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import ani.dantotsu.BuildConfig
import ani.dantotsu.Mapper
import ani.dantotsu.client
import ani.dantotsu.openLinkInBrowser
import ani.dantotsu.settings.saving.PrefManager
import ani.dantotsu.settings.saving.PrefName
import ani.dantotsu.toast
import ani.dantotsu.util.Logger
import ani.dantotsu.util.VersionUtil
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class ZettaReleaseInfo(
    val tagName: String,
    val normalizedVersion: String,
    val notes: String,
    val downloadUrl: String,
)

/**
 * In-app update checker backed by public GitHub Releases API for `ephmrxl/zetta`.
 * No authentication token is required.
 */
object ZettaUpdater {
    const val REPO_URL = "https://github.com/ephmrxl/zetta"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/ephmrxl/zetta/releases/latest"
    private const val AUTO_CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L // 12 hours

    fun checkForUpdates(activity: FragmentActivity, manual: Boolean) {
        if (!manual) {
            val lastCheck = PrefManager.getVal(PrefName.ZettaLastUpdateCheckMs, 0L)
            if (System.currentTimeMillis() - lastCheck < AUTO_CHECK_INTERVAL_MS) return
        }

        activity.lifecycleScope.launch(Dispatchers.IO) {
            val result = fetchLatestRelease()
            val release = result.getOrNull()

            if (release == null) {
                if (manual) {
                    withContext(Dispatchers.Main) {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            toast("Could not check for updates")
                        }
                    }
                }
                return@launch
            }

            PrefManager.setVal(PrefName.ZettaLastUpdateCheckMs, System.currentTimeMillis())

            val hasUpdate = VersionUtil.isNewerSemver(release.tagName, BuildConfig.VERSION_NAME)
            val skippedVersion = PrefManager.getVal(PrefName.ZettaSkippedUpdateVersion, "")

            withContext(Dispatchers.Main) {
                if (activity.isFinishing || activity.isDestroyed) return@withContext
                when {
                    !hasUpdate -> {
                        if (manual) toast("You're on the latest version (${BuildConfig.VERSION_NAME})")
                    }
                    !manual && skippedVersion == release.normalizedVersion -> Unit
                    else -> showUpdateDialog(activity, release)
                }
            }
        }
    }

    private suspend fun fetchLatestRelease(): Result<ZettaReleaseInfo> = runCatching {
        val response = client.get(
            LATEST_RELEASE_API,
            headers = mapOf("Accept" to "application/vnd.github+json")
        )
        check(response.code in 200..299) { "GitHub API returned HTTP ${response.code}" }

        val json = Mapper.json.parseToJsonElement(response.text).jsonObject
        val tagName = json["tag_name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: error("Missing tag_name in release response")
        val htmlUrl = json["html_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: "$REPO_URL/releases/latest"
        val body = json["body"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "No release notes provided."

        val downloadUrl = pickApkAssetUrl(json["assets"] as? JsonArray) ?: htmlUrl

        ZettaReleaseInfo(
            tagName = tagName,
            normalizedVersion = VersionUtil.normalizeSemver(tagName),
            notes = body,
            downloadUrl = downloadUrl,
        )
    }.onFailure {
        Logger.log("ZettaUpdater check failed: ${it.javaClass.simpleName}: ${it.message}")
    }

    private fun pickApkAssetUrl(assets: JsonArray?): String? {
        if (assets == null) return null
        val apkUrls = assets.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val url = obj["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            if (name.endsWith(".apk", ignoreCase = true)) name to url else null
        }
        if (apkUrls.isEmpty()) return null
        return apkUrls.firstOrNull { (name, _) -> name.contains("release", ignoreCase = true) }?.second
            ?: apkUrls.first().second
    }

    fun showUpdateDialog(activity: FragmentActivity, release: ZettaReleaseInfo) {
        val density = activity.resources.displayMetrics.density
        val padH = (24 * density).toInt()
        val padV = (12 * density).toInt()

        val messageView = ScrollView(activity).apply {
            addView(
                TextView(activity).apply {
                    text = release.notes
                    textSize = 14f
                    setPadding(padH, padV, padH, padV)
                }
            )
        }

        MaterialAlertDialogBuilder(activity)
            .setTitle("Update Available: v${release.normalizedVersion}")
            .setView(messageView)
            .setPositiveButton("Download") { _, _ ->
                openLinkInBrowser(release.downloadUrl)
            }
            .setNeutralButton("Skip version") { _, _ ->
                PrefManager.setVal(PrefName.ZettaSkippedUpdateVersion, release.normalizedVersion)
                toast("Skipped v${release.normalizedVersion}")
            }
            .setNegativeButton("Later", null)
            .show()
    }
}
