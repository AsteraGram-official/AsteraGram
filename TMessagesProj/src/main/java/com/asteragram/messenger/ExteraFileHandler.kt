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
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.MediaActionDrawable
import org.telegram.ui.ActionBar.BaseFragment
import java.io.File
import java.util.Locale

object ExteraFileHandler {

    const val MAX_ARCHIVE_BYTES = 32L * 1024 * 1024

    @JvmStatic
    fun isPluginArchiveName(name: String?): Boolean =
        name?.lowercase(Locale.ROOT)?.let { it.endsWith(".elyx") } == true

    private fun openArchive(fragment: BaseFragment, file: File, source: MessageObject?): Boolean {
        if (!PluginsController.isPluginEngineSupported()) {
            BulletinFactory.of(fragment).createErrorBulletin(LocaleController.getString(R.string.PluginsNotSupported)).show()
            return true
        }
        // Do not install opaque executable bundles or unsafe archive paths.
        if (!AsteraPluginArchive.isSourceArchive(file)) {
            BulletinFactory.of(fragment).createErrorBulletin(LocaleController.getString(R.string.AsteraPluginArchiveUnsupported)).show()
            return true
        }
        if (pluginsSafeMode || (pluginsEngine && !PluginsController.isPlugin(file, null))) {
            BulletinFactory.of(fragment).createErrorBulletin(LocaleController.getString(R.string.AsteraPluginArchiveEngineUnavailable)).show()
            return true
        }
        if (source != null) {
            PluginsController.getInstance().showInstallDialog(fragment, source, file.absolutePath)
        } else {
            // External files never inherit trusted chat provenance.
            PluginsController.getInstance().showInstallDialog(fragment, file.absolutePath, false)
        }
        return true
    }

    @JvmStatic
    fun getFileIcon(file: File?, fileName: String?, fileMessage: MessageObject?): Int {
        val name = fileName?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT) ?: return MediaActionDrawable.ICON_FILE
        if (name.endsWith(".eaf")) return MediaActionDrawable.ICON_FILE
        return when {
            PreferencesUtils.isBackupFile(name) || name.endsWith(".plugin") ||
                name.endsWith(".extraplugin") || name.endsWith(".exteraplugin") || isPluginArchiveName(name) ||
                file != null && PluginsController.isPlugin(file, fileMessage) -> MediaActionDrawable.ICON_FILE
            else -> PluginsController.getFileIconId(fileName)
                .takeIf { it != PluginsController.PLUGIN_FILE_ICON_NONE } ?: MediaActionDrawable.ICON_FILE
        }
    }

    // Only the explicit tap handler for downloaded plugin documents uses the installer.
    @JvmStatic
    fun openChatPlugin(fragment: BaseFragment, messageObject: MessageObject): Boolean {
        val name = messageObject.documentName
        val archive = isPluginArchiveName(name)
        if (messageObject.document == null ||
            (!archive && name?.endsWith(PluginsConstants.PLUGINS_EXT, ignoreCase = true) != true)
        ) return false
        if (!archive && !PluginsController.isPluginEngineSupported()) return false

        val path = ChatUtils.getInstance().getPathToMessage(messageObject)
        if (path.isNullOrEmpty()) return false
        val file = File(path)
        if (!file.isFile) return false
        if (archive) return openArchive(fragment, file, messageObject)
        if (!PluginsController.isPlugin(file, messageObject)) return false

        // Preserve message provenance and the existing unknown-source checks.
        PluginsController.getInstance().showInstallDialog(fragment, messageObject, file.absolutePath)
        return true
    }

    // Keep the previous public entry points for binary plugins.
    @JvmStatic
    @Suppress("UNUSED_PARAMETER")
    fun open(fragment: BaseFragment, messageObject: MessageObject?): Boolean = false

    @JvmStatic
    fun open(fragment: BaseFragment, file: File, fileName: String?, source: MessageObject?): Boolean {
        if (!isPluginArchiveName(fileName) || !file.isFile) return false
        return openArchive(fragment, file, source)
    }
}
