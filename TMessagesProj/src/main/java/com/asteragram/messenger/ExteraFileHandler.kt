/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger

import com.asteragram.messenger.backup.PreferencesUtils
import com.asteragram.messenger.plugins.PluginsConstants
import com.asteragram.messenger.plugins.PluginsController
import com.asteragram.messenger.utils.chats.ChatUtils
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

    // Only the explicit tap handler for downloaded plugin documents uses the installer.
    @JvmStatic
    fun openChatPlugin(fragment: BaseFragment, messageObject: MessageObject): Boolean {
        if (messageObject.document == null ||
            messageObject.documentName?.endsWith(PluginsConstants.PLUGINS_EXT, ignoreCase = true) != true ||
            !PluginsController.isPluginEngineSupported()
        ) return false

        val path = ChatUtils.getInstance().getPathToMessage(messageObject)
        if (path.isNullOrEmpty()) return false
        val file = File(path)
        if (!file.isFile || !PluginsController.isPlugin(file, messageObject)) return false

        // Preserve message provenance and the existing unknown-source checks.
        PluginsController.getInstance().showInstallDialog(fragment, messageObject, file.absolutePath)
        return true
    }

    // Keep the previous public entry points for binary plugins.
    @JvmStatic
    @Suppress("UNUSED_PARAMETER")
    fun open(fragment: BaseFragment, messageObject: MessageObject?): Boolean = false

    @JvmStatic
    @Suppress("UNUSED_PARAMETER")
    fun open(fragment: BaseFragment, file: File, fileName: String?, source: MessageObject?): Boolean = false
}
