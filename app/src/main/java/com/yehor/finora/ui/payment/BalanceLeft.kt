package com.yehor.finora.ui.payment

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.domain.money.Money

/**
 * What a payment leaves on one of its accounts: "5500.00 zł left", or "below zero: -200.00 zł" in red. [part] goes before
 * it ("Parents 3000 · 5500.00 zł left") and stands alone while [left] is not known.
 */
@Composable
internal fun BalanceLeft(left: Money?, part: String? = null) {
    val belowZero = left != null && left.amountMinor < 0
    val rest = left?.let { stringResource(if (belowZero) R.string.payment_below_zero else R.string.payment_left, it.format()) }
    Text(
        listOfNotNull(part, rest).joinToString(" · "),
        style = MaterialTheme.typography.bodySmall,
        color = if (belowZero) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
