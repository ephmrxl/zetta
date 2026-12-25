package ani.dantotsu.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class MainTabTest {

    @Test
    fun orderedContainsFourTabsInSpecOrder() {
        assertEquals(
            listOf(MainTab.HOME, MainTab.SEARCH, MainTab.LIBRARY, MainTab.SETTINGS),
            MainTab.ordered,
        )
    }

    @Test
    fun legacyThreeTabIndicesMapCorrectly() {
        assertEquals(MainTab.LIBRARY, MainTab.fromLegacyIndex(0, legacyThreeTab = true))
        assertEquals(MainTab.HOME, MainTab.fromLegacyIndex(1, legacyThreeTab = true))
        assertEquals(MainTab.LIBRARY, MainTab.fromLegacyIndex(2, legacyThreeTab = true))
        assertEquals(MainTab.HOME, MainTab.fromLegacyIndex(-1, legacyThreeTab = true))
        assertEquals(MainTab.HOME, MainTab.fromLegacyIndex(99, legacyThreeTab = true))
    }

    @Test
    fun fourTabIndicesMapDirectly() {
        assertEquals(MainTab.HOME, MainTab.fromLegacyIndex(0, legacyThreeTab = false))
        assertEquals(MainTab.SEARCH, MainTab.fromLegacyIndex(1, legacyThreeTab = false))
        assertEquals(MainTab.LIBRARY, MainTab.fromLegacyIndex(2, legacyThreeTab = false))
        assertEquals(MainTab.SETTINGS, MainTab.fromLegacyIndex(3, legacyThreeTab = false))
        assertEquals(MainTab.HOME, MainTab.fromLegacyIndex(4, legacyThreeTab = false))
    }

    @Test
    fun legacyFragmentNamesMapCorrectly() {
        assertEquals(MainTab.HOME, MainTab.fromLegacyFragmentName("ani.dantotsu.home.HomeFragment"))
        assertEquals(MainTab.HOME, MainTab.fromLegacyFragmentName("ani.dantotsu.home.AnimeFragment"))
        assertEquals(MainTab.LIBRARY, MainTab.fromLegacyFragmentName("ani.dantotsu.home.MangaFragment"))
        assertEquals(MainTab.LIBRARY, MainTab.fromLegacyFragmentName("NovelFragment"))
        assertEquals(MainTab.SEARCH, MainTab.fromLegacyFragmentName("ani.dantotsu.media.SearchActivity"))
        assertEquals(MainTab.SETTINGS, MainTab.fromLegacyFragmentName("ani.dantotsu.settings.SettingsDialogFragment"))
        assertEquals(MainTab.HOME, MainTab.fromLegacyFragmentName(null))
        assertEquals(MainTab.HOME, MainTab.fromLegacyFragmentName("UnknownFragment"))
    }

    @Test
    fun routeAndDeepLinkTokensMapCorrectly() {
        assertEquals(MainTab.HOME, MainTab.fromRouteOrDeepLink("home"))
        assertEquals(MainTab.HOME, MainTab.fromRouteOrDeepLink("zetta://anime"))
        assertEquals(MainTab.SEARCH, MainTab.fromRouteOrDeepLink("zetta://discover?q=solo"))
        assertEquals(MainTab.LIBRARY, MainTab.fromRouteOrDeepLink("zetta://library/saved"))
        assertEquals(MainTab.LIBRARY, MainTab.fromRouteOrDeepLink("manga"))
        assertEquals(MainTab.LIBRARY, MainTab.fromRouteOrDeepLink("novel"))
        assertEquals(MainTab.SETTINGS, MainTab.fromRouteOrDeepLink("zetta://settings/appearance"))
        assertEquals(MainTab.HOME, MainTab.fromRouteOrDeepLink("something-unknown"))
    }

    @Test
    fun resolveInitialHonorsPrecedence() {
        assertEquals(
            MainTab.HOME,
            MainTab.resolveInitial(
                shortcutTab = 2,
                goToHome = true,
                fragmentName = "MangaFragment",
                route = "settings",
            ),
        )
        assertEquals(
            MainTab.SETTINGS,
            MainTab.resolveInitial(
                shortcutTab = 2,
                goToHome = false,
                fragmentName = "MangaFragment",
                route = "settings",
            ),
        )
        assertEquals(
            MainTab.LIBRARY,
            MainTab.resolveInitial(
                shortcutTab = 2,
                defaultStartUpTab = 1,
            ),
        )
        assertEquals(
            MainTab.HOME,
            MainTab.resolveInitial(
                defaultStartUpTab = 1,
            ),
        )
    }
}
