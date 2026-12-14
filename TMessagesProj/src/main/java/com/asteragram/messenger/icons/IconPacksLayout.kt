/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

@file:JvmName("IconPacksLayout")

package com.asteragram.messenger.icons

import com.asteragram.messenger.GSON
import com.asteragram.messenger.IconPackType
import com.asteragram.messenger.editor
import com.asteragram.messenger.iconPack
import com.asteragram.messenger.preferences
import com.google.gson.reflect.TypeToken

private val BASE_PACK_IDS = arrayOf(IconPack.ID_DEFAULT, IconPack.ID_SOLAR, IconPack.ID_REMIX)

private fun IconPackType.basePackId(): String = when (this) {
    IconPackType.DEFAULT -> IconPack.ID_DEFAULT
    IconPackType.SOLAR -> IconPack.ID_SOLAR
    IconPackType.REMIX -> IconPack.ID_REMIX
}

var iconPacksLayout = ArrayList<String>()
var iconPacksHidden = ArrayList<String>()

internal fun loadIconPacksLayout() {
    iconPacksLayout = arrayListOf(IconPack.ID_DEFAULT)
    iconPacksHidden = arrayListOf(IconPack.ID_SOLAR, IconPack.ID_REMIX)
}

fun saveIconPacksLayout() {
    iconPack = when (iconPacksLayout.firstOrNull { it.startsWith(IconPack.PREFIX_BASE) }) {
        IconPack.ID_SOLAR -> IconPackType.SOLAR
        IconPack.ID_REMIX -> IconPackType.REMIX
        else -> IconPackType.DEFAULT
    }
    editor.putString("iconPacksLayout", GSON.toJson(iconPacksLayout))
        .putString("iconPacksHidden", GSON.toJson(iconPacksHidden))
        .apply()
}
