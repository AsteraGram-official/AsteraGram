/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.utils.ui

import com.asteragram.messenger.DividerStyle
import com.asteragram.messenger.getApiBotInfo
import com.asteragram.messenger.dividerStyle
import com.asteragram.messenger.getSectionRadiusDp
import com.asteragram.messenger.sectionsSeparatedHeaders
import org.json.JSONObject
import org.telegram.tgnet.TLRPC

object WebAppSectionStyle {

    @JvmStatic
    fun apply(themeParams: JSONObject, botUser: TLRPC.User?) {
        if (botUser == null || botUser.id != getApiBotInfo().first) return
        themeParams.put("extera_divider_style", when (dividerStyle) {
            DividerStyle.HIDDEN -> "hidden"
            DividerStyle.LINE -> "line"
            DividerStyle.SEGMENTS -> "segments"
        })
        themeParams.put("extera_section_radius", getSectionRadiusDp())
        themeParams.put("extera_separated_headers", sectionsSeparatedHeaders)
    }
}
