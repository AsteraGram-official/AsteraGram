/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.translator

import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig

import com.asteragram.messenger.translator.core.BaseTranslator
import com.asteragram.messenger.translator.providers.TelegramTranslator

object TranslationProviders {

    @JvmField
    val ALL: List<BaseTranslator> = listOf(
        TelegramTranslator.getInstance()
    )

    @JvmStatic
    val lastIndex: Int
        get() = ALL.size - 1

    @JvmStatic
    fun names(): Array<CharSequence> = Array(ALL.size) { ALL[it].displayName }

    @JvmStatic
    fun current(): BaseTranslator = ALL[0]

    @JvmStatic
    fun isTelegram(): Boolean = true

    @JvmStatic
    fun isAlternative(): Boolean = false

    @JvmStatic
    fun isChatTranslationUnlocked(currentAccount: Int, dialogId: Long): Boolean {
        if (isChatTranslationUnlocked(currentAccount)) {
            return true
        }
        val chat = MessagesController.getInstance(currentAccount).getChat(-dialogId)
        return chat != null && chat.autotranslation
    }

    @JvmStatic
    fun isChatTranslationUnlocked(currentAccount: Int): Boolean =
        UserConfig.getInstance(currentAccount).isPremium
}