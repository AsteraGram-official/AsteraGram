/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.utils

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import com.asteragram.messenger.ExteraFileHandler
import com.asteragram.messenger.components.SupporterBottomSheet
import com.asteragram.messenger.feed.ui.FeedActivity
import com.asteragram.messenger.plugins.PluginsController
import com.asteragram.messenger.pluginsEngine
import com.asteragram.messenger.pluginsSafeMode
import com.asteragram.messenger.preferences.utils.SettingsRegistry
import com.asteragram.messenger.utils.chats.ChatUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessageObject
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.AnimatedEmojiDrawable
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EmojiPacksAlert
import org.telegram.ui.LaunchActivity
import org.telegram.ui.LaunchActivity.getSafeLastFragment
import org.telegram.ui.ProfileActivity
import java.io.File
import java.util.Collections
import java.util.Locale

object IntentsController {
    const val SAFE_MODE_INTENT: String = "com.exteragram.plugins.safemode"
    const val PLUGIN_REPOSITORY_LINK: String = "exteraPluginRepo"
    const val PLUGIN_REPOSITORY_QUERY_KEY: String = "c"
    const val PLUGIN_REPOSITORY_GIT_QUERY_KEY: String = "git"
    private val VIEW_FILE_EXTENSIONS = setOf("plugin", "extera", "icons", "elyx", "eaf")

    private val deeplinkCallbacks: Map<String, (Uri) -> Unit> = mapOf(
        "feed" to {
            AndroidUtilities.runOnUIThread {
                FeedActivity.presentFeed(getSafeLastFragment())
            }
        },
        "support" to {
            getSafeLastFragment()?.let { fragment ->
                fragment.showDialog(SupporterBottomSheet(fragment, null, fragment.resourceProvider))
            }
        },
        "emoji" to { uri ->
            uri.getQueryParameter("id")?.toLongOrNull()?.let { emojiId ->
                getSafeLastFragment()?.let { fragment ->
                    AnimatedEmojiDrawable.findDocument(UserConfig.selectedAccount, emojiId)
                        ?.let { document ->
                            MessageObject.getInputStickerSet(document)?.let { inputStickerSet ->
                                fragment.showDialog(
                                    EmojiPacksAlert(
                                        fragment,
                                        fragment.parentActivity,
                                        fragment.resourceProvider,
                                        ArrayList(
                                            Collections.singletonList(inputStickerSet)
                                        )
                                    ).apply {
                                        setPreviewEmoji(document)
                                    })
                            }
                        }
                }
            }
        },
        "user" to { uri ->
            uri.getQueryParameter("id")?.toLongOrNull()?.let { userId ->
                getSafeLastFragment()?.let { currentFragment ->
                    val fragment = ProfileActivity(Bundle().apply {
                        putLong("user_id", userId)
                    })
                    val spinner = AlertDialog(
                        currentFragment.getParentActivity(),
                        AlertDialog.ALERT_TYPE_SPINNER
                    ).apply {
                        setCanCancel(false)
                        show()
                    }
                    ChatUtils.getInstance().searchUserById(userId) { user ->
                        spinner.dismiss()
                        if (user != null) {
                            AndroidUtilities.runOnUIThread {
                                LaunchActivity.instance.presentFragment(
                                    fragment,
                                    false,
                                    false
                                )
                            }
                            if (AndroidUtilities.isTablet()) {
                                LaunchActivity.instance.actionBarLayout.showLastFragment()
                                LaunchActivity.instance.rightActionBarLayout.showLastFragment()
                            }
                        } else {
                            LaunchActivity.instance.showBulletin { factory ->
                                factory.createErrorBulletin(
                                    LocaleController.getString(
                                        R.string.UserNotFound
                                    )
                                )
                            }
                        }
                    }
                }
            }
        },
        "chat" to { uri ->
            uri.getQueryParameter("id")?.toLongOrNull()?.let { chatId ->
                getSafeLastFragment()?.let { currentFragment ->
                    val fragment = ChatActivity(Bundle().apply {
                        putLong("chat_id", chatId)
                    })
                    val spinner = AlertDialog(
                        currentFragment.getParentActivity(),
                        AlertDialog.ALERT_TYPE_SPINNER
                    ).apply {
                        setCanCancel(false)
                        show()
                    }
                    ChatUtils.getInstance().searchChatById(chatId) { chat ->
                        spinner.dismiss()
                        if (chat != null) {
                            AndroidUtilities.runOnUIThread {
                                LaunchActivity.instance.presentFragment(
                                    fragment,
                                    false,
                                    false
                                )
                            }
                            if (AndroidUtilities.isTablet()) {
                                LaunchActivity.instance.actionBarLayout.showLastFragment()
                                LaunchActivity.instance.rightActionBarLayout.showLastFragment()
                            }
                        } else {
                            LaunchActivity.instance.showBulletin { factory ->
                                factory.createErrorBulletin(
                                    LocaleController.getString(
                                        R.string.ChatNotFound
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    )
    private val callbacks: Map<String, (Uri) -> Unit> = mapOf(
        PLUGIN_REPOSITORY_LINK to { uri ->
            val username = uri.getQueryParameter(PLUGIN_REPOSITORY_QUERY_KEY)
            val gitUrl = uri.getQueryParameter(PLUGIN_REPOSITORY_GIT_QUERY_KEY)
            val fragment = getSafeLastFragment()
            if (fragment != null) {
                if (!username.isNullOrEmpty()) {
                    PluginsController.getInstance().openRepositoryLink(fragment, username)
                } else if (!gitUrl.isNullOrEmpty()) {
                    PluginsController.getInstance().openGitRepositoryLink(fragment, gitUrl)
                }
            }
        }
    )
    private val actionCallbacks: Map<String, (Intent) -> Boolean> = mapOf(
        SAFE_MODE_INTENT to {
            pluginsSafeMode = true
            if (pluginsEngine && PluginsController.getInstance().isInitialized()) {
                PluginsController.getInstance().restart(true)
            }
            true
        },
        Intent.ACTION_VIEW to { intent ->
            val uri = intent.data
            val ext = uri?.let { getViewFileExtension(it) }
            val fragment = getSafeLastFragment()
            if (uri == null || ext == null || fragment == null || ext !in VIEW_FILE_EXTENSIONS || AndroidUtilities.isInternalUri(uri)) {
                false
            } else if (ext in setOf("elyx", "eaf") &&
                (uri.scheme != ContentResolver.SCHEME_CONTENT && uri.scheme != ContentResolver.SCHEME_FILE)) {
                false
            } else {
                val file = try {
                    getTempFileFromIntent(uri, ext)
                } catch (e: Exception) {
                    FileLog.e(e)
                    null
                }
                if (file == null) {
                    BulletinFactory.of(fragment).createErrorBulletin(LocaleController.getString(R.string.ErrorOccurred)).show()
                    true
                } else {
                    ExteraFileHandler.open(fragment, file, file.name, null)
                }
            }
        }
    )

    fun isArchiveViewIntent(intent: Intent?): Boolean {
        if (intent == null || intent.action != Intent.ACTION_VIEW) return false
        val uri = intent.data ?: return false
        if (uri.scheme != ContentResolver.SCHEME_CONTENT && uri.scheme != ContentResolver.SCHEME_FILE) return false
        return getViewFileExtension(uri) in setOf("elyx", "eaf")
    }

    private fun getViewFileExtension(uri: Uri): String? {
        val displayName = if (ContentResolver.SCHEME_CONTENT == uri.scheme) {
            try {
                ApplicationLoader.applicationContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            } catch (e: Exception) {
                FileLog.e(e)
                null
            }
        } else {
            null
        }
        return (displayName ?: uri.path)?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)
    }

    fun getTempFileFromIntent(uri: Uri, extension: String): File {
        val tempDir = File(ApplicationLoader.getFilesDirFixed(), "temp")
        if (!tempDir.exists()) {
            tempDir.mkdirs()
        }

        val tempFile = File(tempDir, "temp_file_${System.currentTimeMillis()}.$extension")
        try {
            val stream = ApplicationLoader.applicationContext.contentResolver.openInputStream(uri)
                ?: throw java.io.IOException("No input stream")
            stream.use { input ->
                tempFile.outputStream().use { output ->
                    if (extension == "elyx" || extension == "eaf") {
                        val buffer = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > ExteraFileHandler.MAX_ARCHIVE_BYTES) throw java.io.IOException("Archive too large")
                            output.write(buffer, 0, count)
                        }
                    } else {
                        input.copyTo(output)
                    }
                }
            }
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
        tempFile.deleteOnExit()
        return tempFile
    }

    private fun isRetiredSettingsLink(data: Uri): Boolean {
        return when (data.scheme?.lowercase(Locale.ROOT)) {
            "tg" -> data.host.equals("extera", ignoreCase = true) ||
                    (data.isOpaque && data.schemeSpecificPart
                        ?.substringBefore('?')
                        ?.equals("extera", ignoreCase = true) == true)
            "http", "https" -> when (data.host?.lowercase(Locale.ROOT)) {
                "t.me", "telegram.org", "telegram.me", "telegram.dog" ->
                    data.pathSegments.firstOrNull().equals(SettingsRegistry.deeplinkPrefix, ignoreCase = true)
                else -> false
            }
            else -> false
        }
    }

    fun handleIntent(intent: Intent): Boolean {
        intent.action?.run {
            if (this in actionCallbacks) {
                if (actionCallbacks[this]!!.invoke(intent)) return true
            }
        }
        val data = intent.data
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0 || data == null || data.scheme == null || intent.action != Intent.ACTION_VIEW) return false

        if (isRetiredSettingsLink(data)) {
            getSafeLastFragment()?.let { fragment ->
                BulletinFactory.of(fragment)
                    .createErrorBulletin(LocaleController.getString(R.string.NoSuchSetting))
                    .show()
            }
            return true
        }

        when (data.scheme) {
            "tg" -> {
                when (data.host) {
                    in deeplinkCallbacks -> {
                        deeplinkCallbacks[data.host]!!.invoke(data)
                        return true
                    }
                }
            }

            "https", "http" -> {
                when (data.host) {
                    "t.me", "telegram.org", "telegram.me", "telegram.dog" -> {
                        if (data.pathSegments.isNotEmpty()) {
                            when (val firstSegment = data.pathSegments[0]) {
                                in callbacks -> {
                                    callbacks[firstSegment]!!.invoke(data)
                                    return true
                                }
                            }
                        }
                    }
                }
            }
        }
        return false
    }
}