/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger

import com.asteragram.messenger.backup.PreferencesUtils
import com.asteragram.messenger.plugins.PluginsController
import org.telegram.messenger.MessageObject
import org.telegram.ui.Components.MediaActionDrawable
import org.telegram.ui.ActionBar.BaseFragment
import java.io.File
import java.util.Locale

object ExteraFileHandler {

    @JvmStatic
    fun getFileIcon(file: File?, fileName: String?, fileMessage: MessageObject?): Int {
        val name = fileName?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT) ?: return MediaActionDrawable.ICON_FILE
        return when {
            PreferencesUtils.isBackupFile(name) || name.endsWith(".plugin") ||
                name.endsWith(".extraplugin") || name.endsWith(".exteraplugin") ||
                file != null && PluginsController.isPlugin(file, fileMessage) -> MediaActionDrawable.ICON_FILE
            else -> PluginsController.getFileIconId(fileName)
                .takeIf { it != PluginsController.PLUGIN_FILE_ICON_NONE } ?: MediaActionDrawable.ICON_FILE
        }
    }

    // Keep the previous public entry points for binary plugins; attachments follow Telegram's normal path.
    @JvmStatic
    @Suppress("UNUSED_PARAMETER")
    fun open(fragment: BaseFragment, messageObject: MessageObject?): Boolean = false

    @JvmStatic
    @Suppress("UNUSED_PARAMETER")
    fun open(fragment: BaseFragment, file: File, fileName: String?, source: MessageObject?): Boolean = false
}
