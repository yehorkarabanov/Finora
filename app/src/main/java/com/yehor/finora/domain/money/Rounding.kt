package com.yehor.finora.domain.money

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How a converted amount is shown: it is an estimate, so either it says so or it has its decimals, never both. */
enum class Rounding(val storageValue: String) {
    /** "≈ 4 108". */
    WHOLE("whole"),

    /** "4 107.73". */
    CENTS("cents"),
    ;

    companion object {
        fun fromStorage(value: String?): Rounding = entries.firstOrNull { it.storageValue == value } ?: WHOLE
    }
}

/**
 * What the user chose in Settings, for every converted amount of the app; `SettingsViewModel` keeps it up to date. A Compose state, so
 * that the amounts on the screen follow it.
 */
var convertedRounding: Rounding by mutableStateOf(Rounding.WHOLE)

/** "≈ " before the sums of a line that were converted, nothing where converted amounts go without it. */
fun convertedMark(converted: Boolean, rounding: Rounding = convertedRounding): String = if (converted && rounding == Rounding.WHOLE) "≈ " else ""
