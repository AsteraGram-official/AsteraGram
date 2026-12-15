/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

@file:JvmName("ExteraServices")

package com.asteragram.messenger

import com.asteragram.messenger.adblock.backend.AdBlockManager
import com.asteragram.messenger.api.ApiController
import com.asteragram.messenger.icons.IconManager
import com.asteragram.messenger.plugins.PluginsConstants
import com.asteragram.messenger.plugins.PluginsController
import com.asteragram.messenger.utils.network.RemoteUtils
import org.telegram.messenger.ApplicationLoader
import java.util.concurrent.atomic.AtomicBoolean

private val servicesStarted = AtomicBoolean(false)

internal fun startServices() {
    if (!servicesStarted.compareAndSet(false, true)) return
    ApiController.init()
    RemoteUtils.init()
    PluginsController.getInstance().init(pluginsSafeMode) {
        PluginsController.getInstance().executeOnAppEvent(PluginsConstants.APP_START)
        if (!ApplicationLoader.mainInterfacePaused) {
            PluginsController.getInstance().executeOnAppEvent(PluginsConstants.APP_RESUME)
        }
    }
    AdBlockManager.preload()
    IconManager.prefetchCustomPacks()
}
