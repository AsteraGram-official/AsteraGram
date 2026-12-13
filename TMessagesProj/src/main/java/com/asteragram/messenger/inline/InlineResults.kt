/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.inline

import com.asteragram.messenger.AngleUnit
import com.asteragram.messenger.MeasureSystem
import com.asteragram.messenger.inline.math.MathOptions
import com.asteragram.messenger.inline.time.TimeZoneOptions
import com.asteragram.messenger.inlineAngleUnit
import com.asteragram.messenger.inlineCurrencyRates
import com.asteragram.messenger.inlineDigitGrouping
import com.asteragram.messenger.inlineMathResult
import com.asteragram.messenger.inlineMeasureSystem
import com.asteragram.messenger.inlineResults
import com.asteragram.messenger.inlineTimeZones
import com.asteragram.messenger.inlineUnitConversion

import org.telegram.messenger.LocaleController

import java.time.ZoneId

object InlineResults {

    private val imperialRegions = setOf("US", "LR", "MM")

    fun isImperial(): Boolean = when (inlineMeasureSystem) {
        MeasureSystem.AUTO -> LocaleController.getInstance().systemDefaultLocale?.country in imperialRegions
        MeasureSystem.METRIC -> false
        MeasureSystem.IMPERIAL -> true
    }

    fun isEnabled(): Boolean =
        inlineResults && (inlineMathResult || inlineCurrencyRates || inlineUnitConversion || inlineTimeZones)

    fun options(rates: InlineRates, decimalSeparator: Char, allFeatures: Boolean = false): MathOptions {
        val currencies = allFeatures || inlineCurrencyRates
        return MathOptions(
            decimalSeparator,
            if (currencies) rates else null,
            if (currencies) rates.localCurrency() else null,
            allFeatures || inlineMathResult,
            allFeatures || inlineUnitConversion,
            inlineAngleUnit == AngleUnit.DEGREES,
            inlineDigitGrouping,
            if (allFeatures || inlineTimeZones) TimeZoneOptions(ZoneId.systemDefault(), places = InlineZonePlaces::lookup) else null,
            isImperial()
        )
    }
}
