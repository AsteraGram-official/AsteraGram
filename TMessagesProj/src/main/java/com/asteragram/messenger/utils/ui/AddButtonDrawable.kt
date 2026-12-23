/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.utils.ui

import android.content.Context
import android.graphics.ColorFilter
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.asteragram.messenger.ExteraConfig
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.CombinedDrawable

class AddButtonDrawable private constructor(
    private val circle: Drawable,
    private val plus: Drawable
) : CombinedDrawable(circle, plus) {

    constructor(context: Context) : this(
        requireNotNull(ContextCompat.getDrawable(context, R.drawable.poll_add_circle)).mutate(),
        requireNotNull(ContextCompat.getDrawable(context, R.drawable.poll_add_plus)).mutate()
    )

    init {
        translateX = dp(2f).toFloat()
    }

    fun updateColors(resourcesProvider: Theme.ResourcesProvider?) {
        if (ExteraConfig.getAsteraDesignMode() == 1) {
            // AsteraGram: Material 3 — monochrome add button. Black circle with a white plus on a
            // light surface, white circle with a dark plus on a dark one, so there is no accent hue.
            val light = ColorUtils.calculateLuminance(
                Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider) or 0xFF000000.toInt()
            ) > 0.5
            val circleColor = if (light) 0xFF1A1A1A.toInt() else 0xFFECECEC.toInt()
            val plusColor = if (light) 0xFFFFFFFF.toInt() else 0xFF151515.toInt()
            circle.colorFilter = PorterDuffColorFilter(circleColor, PorterDuff.Mode.SRC_IN)
            plus.colorFilter = PorterDuffColorFilter(plusColor, PorterDuff.Mode.SRC_IN)
            return
        }
        circle.colorFilter = PorterDuffColorFilter(Theme.getColor(Theme.key_switchTrackChecked, resourcesProvider), PorterDuff.Mode.MULTIPLY)
        plus.colorFilter = PorterDuffColorFilter(Theme.getColor(Theme.key_checkboxCheck, resourcesProvider), PorterDuff.Mode.MULTIPLY)
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {}
}
