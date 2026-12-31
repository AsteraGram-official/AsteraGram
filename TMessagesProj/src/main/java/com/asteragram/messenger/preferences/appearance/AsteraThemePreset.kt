package com.asteragram.messenger.preferences.appearance

import android.view.View
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import java.io.File

/** AsteraGram: the usual Telegram theme and the bundled black and white ones, for every page that switches them. */
internal enum class AsteraThemePreset(val asset: String?, val themeName: String?, val title: Int) {
    TELEGRAM(null, null, R.string.AsteraThemePickerTelegram),
    NOIR("asteragram_noir.attheme", "AsteraGram Noir", R.string.AsteraThemePickerNoir),
    CLOUD("asteragram_cloud.attheme", "AsteraGram Cloud", R.string.AsteraThemePickerCloud);

    private val themeKey: String? get() = themeName?.let { "$it.attheme" }

    /** Switches the app to this theme; the new colors spread from the view. False if it could not be done. */
    fun apply(fragment: BaseFragment, from: View): Boolean {
        val context = fragment.context ?: return false
        try {
            val themeInfo = if (asset == null) {
                Theme.getTheme("Blue")
            } else {
                val tmp = File(context.cacheDir, asset)
                context.assets.open("astera_themes/$asset").use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
                Theme.installBundledThemeFile(tmp, themeName!!)
            }
            if (themeInfo != null) {
                if (asset != null) {
                    Theme.turnOffAutoNight(fragment)
                }
                if (themeInfo != Theme.getActiveTheme()) {
                    Theme.switchThemeWithReveal(themeInfo, false, -1, from)
                }
                return true
            }
        } catch (e: Exception) {
            FileLog.e(e)
        }
        BulletinFactory.of(fragment).createErrorBulletin(getString(R.string.AsteraThemePickerError)).show()
        return false
    }

    companion object {
        fun selected(): AsteraThemePreset {
            val key = Theme.getActiveTheme()?.getKey()
            return entries.firstOrNull { it.themeKey != null && it.themeKey == key } ?: TELEGRAM
        }
    }
}
