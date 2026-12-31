package com.yehor.finora.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.ButtonTone
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.list.AccentCard
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.onAccent
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.ui.analytics.signedMoney
import com.yehor.finora.ui.common.ColorPalette

@Composable
internal fun AccountsEmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AccentCard(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(FinoraSpacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        ) {
            RoundIcon(
                icon,
                MaterialTheme.onAccent,
                size = FinoraSize.badgeXl,
                container = MaterialTheme.onAccent.copy(alpha = FinoraAlpha.SOFT),
            )
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.onAccent,
            )
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.onAccent,
            )
            PrimaryButton(actionLabel, onClick = onAction, fillWidth = false, tone = ButtonTone.OnAccent)
        }
    }
}

/** The account's own color, lifted for dark theme. */
@Composable
internal fun accountTint(account: Account): Color =
    MaterialTheme.finance.accent(ColorPalette.resolve(account.color, ColorPalette.ACCOUNT_DEFAULT))

/**
 * A balance with the decimals and the currency symbol small; negative in the negative color, all grey when [muted]. With a
 * [figure] it is the main number of the screen.
 */
@Composable
internal fun AccountBalanceAmount(
    balance: Balance,
    style: TextStyle,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
    figure: FigureSize? = null,
) {
    when (balance) {
        Balance.Overflow -> Text(
            stringResource(R.string.accounts_balance_overflow),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = modifier,
        )
        is Balance.Value -> {
            val money = balance.money
            val color = when {
                muted -> MaterialTheme.colorScheme.onSurfaceVariant
                money.amountMinor < 0 -> MaterialTheme.finance.negative
                else -> MaterialTheme.colorScheme.onSurface
            }
            MainFigure(money.toShownString(), figure, style, color, modifier, money.currency.symbol)
        }
    }
}

/** "+₴3,240" in the income color, "−₴120" in the negative color, a muted dash for no change. */
@Composable
internal fun AccountChangeText(change: Long?, currency: Currency, modifier: Modifier = Modifier) {
    val finance = MaterialTheme.finance
    val (text, color) = when {
        change == null || change == 0L -> "—" to MaterialTheme.colorScheme.onSurfaceVariant
        change > 0 -> signedMoney(Money(change, currency)) to finance.income
        else -> signedMoney(Money(change, currency)) to finance.negative
    }
    Text(text, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1, modifier = modifier)
}

// ---------------------------------------------------------------------------
// Previews
// ---------------------------------------------------------------------------

@Preview(showBackground = true)
@Composable
private fun AccountEmptyLightPreview() = AccountEmptyPreviewContent(dark = false)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412)
@Composable
private fun AccountEmptyDarkPreview() = AccountEmptyPreviewContent(dark = true)

@Composable
private fun AccountEmptyPreviewContent(dark: Boolean) {
    PreviewTheme(dark) {
        Column(Modifier.padding(FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            AccountsEmptyState(
                icon = AppIcons.Account,
                title = "Add your first account",
                body = "Accounts hold your balances.",
                actionLabel = "Add account",
                onAction = {},
            )
        }
    }
}
