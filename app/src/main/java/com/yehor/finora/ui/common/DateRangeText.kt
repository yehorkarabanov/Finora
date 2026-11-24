package com.yehor.finora.ui.common

private const val NBSP = ' '

/** A date (or month, "Неделя с 9 нояб.") as one unit: "13 окт. 2025 г." never splits across lines. */
fun String.unbreakable(): String = replace(' ', NBSP)

/**
 * "13 окт. 2025 г. – 5 нояб. 2025 г." that may wrap only after the dash, never inside a date:
 * "13 окт. 2025 г. –" / "5 нояб. 2025 г.".
 */
fun dateRange(from: String, to: String): String = "${from.unbreakable()}$NBSP– ${to.unbreakable()}"
