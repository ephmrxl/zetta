package ani.dantotsu.ui.navigation

import androidx.annotation.DrawableRes
import ani.dantotsu.R

/**
 * The 4 top-level destinations of Zetta's floating navigation bar.
 *
 * Order matches the product specification: Home · Search · Library · Settings.
 * Anime destinations do not exist when `FeatureFlags.ANIME_ENABLED == false`.
 */
enum class MainTab(
    val route: String,
    val label: String,
    @DrawableRes val iconRes: Int,
) {
    HOME(
        route = "home",
        label = "Home",
        iconRes = R.drawable.ic_round_home_24,
    ),
    SEARCH(
        route = "search",
        label = "Search",
        iconRes = R.drawable.ic_round_search_24,
    ),
    LIBRARY(
        route = "library",
        label = "Library",
        iconRes = R.drawable.ic_round_library_books_24,
    ),
    SETTINGS(
        route = "settings",
        label = "Settings",
        iconRes = R.drawable.ic_round_settings_24,
    );

    companion object {
        /** Ordered list of tabs rendered by the floating pill nav bar. */
        val ordered: List<MainTab> = listOf(HOME, SEARCH, LIBRARY, SETTINGS)

        /**
         * Maps a legacy Dantotsu startup / shortcut tab index (`0..2` or new `0..3`) to a [MainTab].
         *
         * Legacy indices (3-tab layout):
         * - `0` (legacy Anime/Manga slot) -> [LIBRARY] when [legacyThreeTab] is true, else [HOME]
         * - `1` (legacy Home slot) -> [HOME] when [legacyThreeTab] is true, else [SEARCH]
         * - `2` (legacy Manga/Novel slot) -> [LIBRARY]
         *
         * Out-of-range values fall back safely to [HOME].
         */
        fun fromLegacyIndex(index: Int, legacyThreeTab: Boolean = true): MainTab {
            if (!legacyThreeTab) {
                return ordered.getOrElse(index) { HOME }
            }
            return when (index) {
                0 -> LIBRARY
                1 -> HOME
                2 -> LIBRARY
                else -> HOME
            }
        }

        /**
         * Maps a legacy fragment class name (from intents or saved state) to a [MainTab].
         */
        fun fromLegacyFragmentName(className: String?): MainTab {
            if (className.isNullOrBlank()) return HOME
            val simple = className.substringAfterLast('.')
            return when (simple) {
                "HomeFragment" -> HOME
                "MangaFragment", "NovelFragment", "LibraryFragment" -> LIBRARY
                "SearchFragment", "SearchActivity" -> SEARCH
                "SettingsFragment", "SettingsActivity", "SettingsDialogFragment" -> SETTINGS
                "AnimeFragment" -> HOME // Anime is disabled; route safely to Home
                else -> HOME
            }
        }

        /**
         * Maps a string route, shortcut key, or deep-link path/host token to a [MainTab].
         *
         * Accepts case-insensitive values such as `"home"`, `"search"`, `"discover"`,
         * `"library"`, `"manga"`, `"novel"`, `"settings"`, `"preferences"`, and ignores
         * anime-only links by routing them safely to [HOME].
         */
        fun fromRouteOrDeepLink(raw: String?): MainTab {
            val normalized = raw
                ?.trim()
                ?.lowercase()
                ?.substringAfter("://")
                ?.substringBefore('?')
                ?.substringBefore('#')
                ?.trim('/')
                ?.substringAfterLast('/')
                .orEmpty()

            return when (normalized) {
                "", "home", "continue", "trending", "anime" -> HOME
                "search", "discover", "browse", "explore" -> SEARCH
                "library", "saved", "cloud", "collection", "manga", "manhwa", "manhua", "novel", "books" -> LIBRARY
                "settings", "setting", "preferences", "appearance", "about" -> SETTINGS
                else -> HOME
            }
        }

        /**
         * Resolves the initial [MainTab] from optional intent extras or preferences.
         */
        fun resolveInitial(
            shortcutTab: Int? = null,
            goToHome: Boolean = false,
            fragmentName: String? = null,
            route: String? = null,
            defaultStartUpTab: Int = 1,
            legacyThreeTab: Boolean = true,
        ): MainTab {
            if (goToHome) return HOME
            if (!route.isNullOrBlank()) return fromRouteOrDeepLink(route)
            if (shortcutTab != null && shortcutTab >= 0) {
                return fromLegacyIndex(shortcutTab, legacyThreeTab = legacyThreeTab)
            }
            if (!fragmentName.isNullOrBlank()) return fromLegacyFragmentName(fragmentName)
            return fromLegacyIndex(defaultStartUpTab, legacyThreeTab = legacyThreeTab)
        }
    }
}
