package ani.dantotsu.widgets.zetta

import android.content.Context
import ani.dantotsu.FeatureFlags
import ani.dantotsu.media.Media
import ani.dantotsu.media.manga.Manga
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Available content sources for each Zetta 2x3 home screen widget instance.
 * Strictly Manga & Novel only (zero anime when [FeatureFlags.ANIME_ENABLED] is false).
 */
enum class ZettaWidgetSource(val id: String, val label: String, val shortLabel: String) {
    CONTINUE_READING("continue_reading", "Continue Reading", "Continue Reading"),
    NEW_UPDATES("new_updates", "New Updates (Library)", "New Updates"),
    SAVED_LIBRARY("saved_library", "Saved Library", "Saved Library"),
    TRENDING("trending", "Trending Manga / Novel", "Trending");

    companion object {
        fun fromId(id: String?): ZettaWidgetSource =
            entries.firstOrNull { it.id == id } ?: CONTINUE_READING
    }
}

/**
 * Auto-scroll interval options for each Zetta 2x3 home screen widget instance.
 */
enum class ZettaWidgetInterval(val ms: Int, val label: String) {
    OFF(0, "Off"),
    FOUR_SEC(4_000, "4s"),
    SIX_SEC(6_000, "6s"),
    TEN_SEC(10_000, "10s");

    companion object {
        fun fromMs(ms: Int): ZettaWidgetInterval =
            entries.firstOrNull { it.ms == ms } ?: SIX_SEC
    }
}

/**
 * Supported Zetta liquid-glass home screen widget size variants.
 */
enum class ZettaWidgetVariant(
    val id: String,
    val label: String,
    val shortLabel: String,
) {
    HORIZONTAL_2X1("2x1", "2×1 Horizontal", "2×1"),
    VERTICAL_2X3("2x3", "2×3 Vertical", "2×3");

    companion object {
        fun fromId(id: String?): ZettaWidgetVariant =
            entries.firstOrNull { it.id == id } ?: VERTICAL_2X3
    }
}

data class ZettaWidgetConfig(
    val source: ZettaWidgetSource = ZettaWidgetSource.CONTINUE_READING,
    val interval: ZettaWidgetInterval = ZettaWidgetInterval.SIX_SEC,
)

/**
 * Lightweight serializable snapshot of a Manga/Novel item cached for fast widget rendering.
 */
data class ZettaWidgetItem(
    val id: Int,
    val idMal: Int?,
    val idAnilist: Int?,
    val origin: String?,
    val title: String,
    val coverUrl: String?,
    val format: String?,
    val countryOfOrigin: String?,
    val status: String?,
    val userProgress: Int?,
    val totalChapters: Int?,
    val isNewUpdate: Boolean = false,
) {
    val isReleasing: Boolean
        get() {
            val s = status?.uppercase(Locale.US) ?: return false
            return s == "RELEASING" || s == "PUBLISHING" || s == "CURRENTLY_PUBLISHING" || s == "ONGOING"
        }

    val formatLabel: String
        get() {
            val fmt = format?.uppercase(Locale.US)
            val country = countryOfOrigin?.uppercase(Locale.US)
            return when {
                fmt == "NOVEL" || fmt == "LIGHT_NOVEL" -> "NOVEL"
                fmt == "MANHWA" || country == "KR" -> "MANHWA"
                fmt == "MANHUA" || country == "CN" || country == "TW" -> "MANHUA"
                else -> "MANGA"
            }
        }

    fun progressText(source: ZettaWidgetSource): String {
        val read = userProgress?.takeIf { it > 0 }
        val total = totalChapters?.takeIf { it > 0 }
        return when {
            isNewUpdate && source == ZettaWidgetSource.NEW_UPDATES -> {
                if (read != null && total != null) "NEW • Ch. $read / $total"
                else if (total != null) "NEW • $total Ch."
                else "NEW"
            }
            read != null && total != null -> "Ch. $read / $total"
            read != null -> "Ch. $read"
            total != null -> "$total Chapters"
            isReleasing -> "Ongoing"
            else -> "Ready to read"
        }
    }

    fun toLightweightMedia(): Media = Media(
        id = id,
        idMAL = idMal,
        idAnilist = idAnilist,
        origin = origin,
        name = title,
        nameRomaji = title,
        userPreferredName = title,
        cover = coverUrl,
        isAdult = false,
        status = status,
        format = format,
        countryOfOrigin = countryOfOrigin,
        userProgress = userProgress,
        manga = Manga(totalChapters = totalChapters),
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        if (idMal != null) put("idMal", idMal)
        if (idAnilist != null) put("idAnilist", idAnilist)
        if (origin != null) put("origin", origin)
        put("title", title)
        if (coverUrl != null) put("coverUrl", coverUrl)
        if (format != null) put("format", format)
        if (countryOfOrigin != null) put("countryOfOrigin", countryOfOrigin)
        if (status != null) put("status", status)
        if (userProgress != null) put("userProgress", userProgress)
        if (totalChapters != null) put("totalChapters", totalChapters)
        put("isNewUpdate", isNewUpdate)
    }

    companion object {
        fun fromMedia(media: Media, isNewUpdate: Boolean = false): ZettaWidgetItem? {
            if (media.isSkeleton) return null
            if (!FeatureFlags.ANIME_ENABLED && media.manga == null) return null
            return ZettaWidgetItem(
                id = media.id,
                idMal = media.idMAL,
                idAnilist = media.idAnilist,
                origin = media.origin,
                title = media.userPreferredName.ifBlank { media.name ?: media.nameRomaji },
                coverUrl = media.cover,
                format = media.format,
                countryOfOrigin = media.countryOfOrigin,
                status = media.status,
                userProgress = media.userProgress,
                totalChapters = media.manga?.totalChapters,
                isNewUpdate = isNewUpdate,
            )
        }

        fun fromJson(obj: JSONObject): ZettaWidgetItem? {
            val id = obj.optInt("id", 0)
            val title = obj.optString("title", "").trim()
            if (id == 0 || title.isEmpty()) return null
            return ZettaWidgetItem(
                id = id,
                idMal = obj.takeIf { it.has("idMal") }?.optInt("idMal"),
                idAnilist = obj.takeIf { it.has("idAnilist") }?.optInt("idAnilist"),
                origin = obj.takeIf { it.has("origin") }?.optString("origin"),
                title = title,
                coverUrl = obj.takeIf { it.has("coverUrl") }?.optString("coverUrl"),
                format = obj.takeIf { it.has("format") }?.optString("format"),
                countryOfOrigin = obj.takeIf { it.has("countryOfOrigin") }?.optString("countryOfOrigin"),
                status = obj.takeIf { it.has("status") }?.optString("status"),
                userProgress = obj.takeIf { it.has("userProgress") }?.optInt("userProgress"),
                totalChapters = obj.takeIf { it.has("totalChapters") }?.optInt("totalChapters"),
                isNewUpdate = obj.optBoolean("isNewUpdate", false),
            )
        }
    }
}

object ZettaWidgetPrefs {
    private const val PREFS_CONFIG = "zetta_widget_config_prefs"
    private const val PREFS_DATA = "zetta_widget_data_prefs"
    private const val MAX_ITEMS = 16

    private fun sourceKey(appWidgetId: Int) = "widget_${appWidgetId}_source"
    private fun intervalKey(appWidgetId: Int) = "widget_${appWidgetId}_interval"
    private fun dataKey(source: ZettaWidgetSource) = "cache_${source.id}"

    fun saveConfig(context: Context, appWidgetId: Int, config: ZettaWidgetConfig) {
        context.getSharedPreferences(PREFS_CONFIG, Context.MODE_PRIVATE).edit()
            .putString(sourceKey(appWidgetId), config.source.id)
            .putInt(intervalKey(appWidgetId), config.interval.ms)
            .apply()
    }

    fun loadConfig(context: Context, appWidgetId: Int): ZettaWidgetConfig {
        val prefs = context.getSharedPreferences(PREFS_CONFIG, Context.MODE_PRIVATE)
        val source = ZettaWidgetSource.fromId(prefs.getString(sourceKey(appWidgetId), null))
        val interval = ZettaWidgetInterval.fromMs(prefs.getInt(intervalKey(appWidgetId), ZettaWidgetInterval.SIX_SEC.ms))
        return ZettaWidgetConfig(source = source, interval = interval)
    }

    fun deleteConfig(context: Context, appWidgetId: Int) {
        context.getSharedPreferences(PREFS_CONFIG, Context.MODE_PRIVATE).edit()
            .remove(sourceKey(appWidgetId))
            .remove(intervalKey(appWidgetId))
            .apply()
    }

    fun saveItems(context: Context, source: ZettaWidgetSource, items: List<ZettaWidgetItem>) {
        val arr = JSONArray()
        items.distinctBy { it.id }.take(MAX_ITEMS).forEach { arr.put(it.toJson()) }
        context.getSharedPreferences(PREFS_DATA, Context.MODE_PRIVATE).edit()
            .putString(dataKey(source), arr.toString())
            .apply()
    }

    fun cacheMediaList(
        context: Context,
        source: ZettaWidgetSource,
        mediaList: List<Media>,
        isNewUpdate: Boolean = false,
        notifyWidgets: Boolean = true,
    ) {
        val items = mediaList.mapNotNull { ZettaWidgetItem.fromMedia(it, isNewUpdate = isNewUpdate) }
        saveItems(context, source, items)
        if (notifyWidgets) {
            ZettaWidgetProvider.notifyDataChanged(context)
        }
    }

    fun loadItems(context: Context, source: ZettaWidgetSource): List<ZettaWidgetItem> {
        val prefs = context.getSharedPreferences(PREFS_DATA, Context.MODE_PRIVATE)
        val primary = parseItems(prefs.getString(dataKey(source), null))
        if (primary.isNotEmpty()) return primary
        // Graceful fallback to another cached manga/novel list so newly added widgets aren't blank
        val fallbackOrder = listOf(
            ZettaWidgetSource.CONTINUE_READING,
            ZettaWidgetSource.TRENDING,
            ZettaWidgetSource.NEW_UPDATES,
            ZettaWidgetSource.SAVED_LIBRARY,
        )
        for (fallback in fallbackOrder) {
            if (fallback == source) continue
            val items = parseItems(prefs.getString(dataKey(fallback), null))
            if (items.isNotEmpty()) return items
        }
        return emptyList()
    }

    fun findItemById(
        context: Context,
        id: Int,
        preferredSourceId: String? = null,
    ): ZettaWidgetItem? {
        val prefs = context.getSharedPreferences(PREFS_DATA, Context.MODE_PRIVATE)
        val orderedSources = buildList {
            preferredSourceId?.let { add(ZettaWidgetSource.fromId(it)) }
            ZettaWidgetSource.entries.forEach { if (it !in this) add(it) }
        }
        for (source in orderedSources) {
            val match = parseItems(prefs.getString(dataKey(source), null)).firstOrNull { it.id == id }
            if (match != null) return match
        }
        return null
    }

    private fun parseItems(raw: String?): List<ZettaWidgetItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    ZettaWidgetItem.fromJson(obj)?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }
}
