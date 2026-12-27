package com.yehor.finora.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.NewMark
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing

/** Amounts at the end of a row, one line each, with an optional [note] under them. */
@Composable
private fun ColumnScope.RowMoney(amounts: List<String>, style: TextStyle, color: Color, note: String?, noteColor: Color, noteMark: Boolean = false) {
    amounts.forEach { AmountText(it, style, color.takeOrElse { MaterialTheme.colorScheme.onSurface }, animate = false) }
    if (note != null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            if (noteMark) NewMark()
            Text(
                note,
                style = MaterialTheme.typography.bodySmall,
                color = noteColor.takeOrElse { MaterialTheme.colorScheme.onSurfaceVariant },
            )
        }
    }
}

/**
 * A [ListRow] that ends with money: [amounts], one per currency, and a [note] under them ("2 not split"). From a large
 * text on they stand under the title instead, so neither the name nor a digit is lost. [details] take lines of their own
 * under all of it: how the amount came about. A [noteMark] stands before a note that waits for the user. [titleContent] is
 * drawn instead of [title] and says the same.
 */
@Composable
fun MoneyRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    amounts: List<String>,
    modifier: Modifier = Modifier,
    note: String? = null,
    amountStyle: TextStyle = AmountStyle,
    amountColor: Color = Color.Unspecified,
    noteColor: Color = Color.Unspecified,
    titleWeight: FontWeight? = null,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    details: String? = null,
    noteMark: Boolean = false,
    titleContent: (@Composable () -> Unit)? = null,
) {
    val money: @Composable ColumnScope.() -> Unit = { RowMoney(amounts, amountStyle, amountColor, note, noteColor, noteMark) }
    val large = isLargeText()
    ListRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        trailing = { if (!large) Column(horizontalAlignment = Alignment.End, content = money) },
        modifier = modifier,
        onClick = onClick,
        onClickLabel = onClickLabel,
        role = if (onClick != null) Role.Button else null,
        titleWeight = titleWeight,
        below = if (large || details != null) {
            {
                if (large) money()
                if (details != null) Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            null
        },
        titleContent = titleContent,
    )
}

/** A [MoneyRow] with a check box. */
@Composable
fun SelectableMoneyRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    amount: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    amountStyle: TextStyle = AmountStyle,
) {
    val money: @Composable ColumnScope.() -> Unit = { RowMoney(listOf(amount), amountStyle, Color.Unspecified, null, Color.Unspecified) }
    val large = isLargeText()
    SelectableRow(
        title = title,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        subtitle = subtitle,
        value = if (large) null else ({ Column(content = money) }),
        below = money.takeIf { large },
    )
}
