package com.yehor.finora.ui.common

import com.yehor.finora.designsystem.theme.Palette
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.CategoryType

/**
 * 28 ARGB colors ordered by hue (reds, oranges/yellows, greens, teals/cyans, blues, indigos/violets,
 * purples/pinks, browns, neutrals). Each keeps >= 3:1 against a white check mark and stays visible
 * through `finance.accent()` on dark surfaces. A stored color outside the palette still renders;
 * null falls back to a default.
 */
object ColorPalette {
    val colors: List<Long> = Palette.Tones.all.map { it.stored }

    val ACCOUNT_DEFAULT = Palette.Tones.blue.stored
    private val EXPENSE_DEFAULT = Palette.Tones.red.stored
    private val INCOME_DEFAULT = Palette.Tones.green.stored
    private val TRANSFER_DEFAULT = Palette.Tones.slate.stored

    fun defaultFor(type: CategoryType): Long = when (type) {
        CategoryType.EXPENSE -> EXPENSE_DEFAULT
        CategoryType.INCOME -> INCOME_DEFAULT
        CategoryType.TRANSFER -> TRANSFER_DEFAULT
    }

    /** The color that stands for all accounts of a type. */
    fun forType(type: AccountType): Long = when (type) {
        AccountType.BANK -> ACCOUNT_DEFAULT
        AccountType.CASH -> Palette.Tones.green.stored
        AccountType.SAVINGS -> Palette.Tones.teal.stored
        AccountType.INVESTMENT -> Palette.Tones.purple.stored
        AccountType.DEBT -> Palette.Tones.orange.stored
        AccountType.OTHER -> Palette.Tones.slate.stored
    }

    /**
     * The color of a person added by name: always the same for a name, and none of [used] (the accounts' colors) while
     * there is a free one.
     */
    fun forNewPerson(name: String, used: Collection<Long?>): Long {
        val start = name.hashCode().mod(colors.size)
        val fromStart = List(colors.size) { colors[(start + it) % colors.size] }
        return fromStart.firstOrNull { it !in used } ?: fromStart.first()
    }

    /** The stored color, or [fallback] when null. Out-of-palette values are returned unchanged. */
    fun resolve(color: Long?, fallback: Long): Long = color ?: fallback
}
