package ani.dantotsu.settings.screens

import ani.dantotsu.FeatureFlags
import ani.dantotsu.settings.rows.SettingsScreen

/** Every settings group drawn from rows, in the order of the settings home list. Search reads this. */
object SettingsScreens {
    val all: List<SettingsScreen> get() = buildList {
        add(ani.dantotsu.settings.AccountsScreen)
        add(ani.dantotsu.settings.NotificationScreen)
        if (FeatureFlags.ANIME_ENABLED) {
            add(ani.dantotsu.settings.AnimeScreen)
        }
        add(ani.dantotsu.settings.MangaScreen)
        add(ani.dantotsu.settings.ExtensionsScreen)
        if (FeatureFlags.ANIME_ENABLED) {
            add(ani.dantotsu.settings.TorrentScreen)
        }
        add(ani.dantotsu.settings.ThemeScreen)
        add(ani.dantotsu.settings.UserInterfaceScreen)
        add(ani.dantotsu.settings.ReaderScreen)
        add(ani.dantotsu.settings.CommonScreen)
        add(ani.dantotsu.settings.data.DataScreen)
        add(ani.dantotsu.settings.AboutScreen)
        if (FeatureFlags.ANIME_ENABLED) {
            add(ani.dantotsu.settings.PlayerHubScreen)
            add(ani.dantotsu.settings.PlayerInternalScreen)
            add(ani.dantotsu.settings.PlayerGesturesScreen)
            add(ani.dantotsu.settings.PlayerDecoderScreen)
            add(ani.dantotsu.settings.PlayerSubtitlesScreen)
            add(ani.dantotsu.settings.PlayerAudioScreen)
            add(ani.dantotsu.settings.PlayerCustomButtonsScreen)
            add(ani.dantotsu.settings.PlayerScriptEditorScreen)
            add(ani.dantotsu.settings.PlayerAdvancedScreen)
        }
    }
}

