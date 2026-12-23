package com.yehor.finora.domain.account

/** Which account types count in the total on the Accounts tab. */
object TotalTypes {
    /** Money that is actually available: no investments and no debts. */
    val DEFAULT: Set<AccountType> = setOf(AccountType.BANK, AccountType.CASH, AccountType.SAVINGS, AccountType.OTHER)

    /** Unknown names are ignored; nothing usable means [DEFAULT]. */
    fun fromStorage(value: String?): Set<AccountType> {
        val names = value.orEmpty().split(',').toSet()
        return AccountType.entries.filter { it.name in names }.toSet().ifEmpty { DEFAULT }
    }

    fun store(types: Set<AccountType>): String = types.sorted().joinToString(",") { it.name }
}
