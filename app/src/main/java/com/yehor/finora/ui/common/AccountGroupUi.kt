package com.yehor.finora.ui.common

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.Badge
import com.yehor.finora.designsystem.component.list.ExpandRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.AccountGroup

// Pieces shared by every list that shows accounts in groups.

@StringRes
fun AccountGroup.titleRes(): Int = when (this) {
    AccountGroup.ACCOUNTS -> R.string.account_group_accounts
    AccountGroup.DEBTS -> R.string.account_group_debts
}

/** Marks a person typed in the form who does not exist yet; it stands where a balance would. */
@Composable
fun NewAccountBadge(modifier: Modifier = Modifier) {
    Badge(stringResource(R.string.account_new_badge), tint = MaterialTheme.colorScheme.primary, modifier = modifier)
}

/** Neutral check mark of the row that stands for all settled debts. */
@Composable
fun SettledIcon(shape: Shape = CircleShape) {
    RoundIcon(
        AppIcons.Check,
        MaterialTheme.colorScheme.onSurfaceVariant,
        container = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = shape,
    )
}

/** How far the rows of settled debts are moved in under their shared row. */
val SettledIndent = FinoraSpacing.lg

/** "Settled · 3 accounts", the last row of the Debts card: opens [content] in place, indented; closed at first. */
@Composable
fun SettledFold(
    count: Int,
    modifier: Modifier = Modifier,
    iconShape: Shape = CircleShape,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val reduceMotion = rememberReduceMotion()
    Column(modifier) {
        ExpandRow(
            icon = { SettledIcon(iconShape) },
            title = stringResource(R.string.accounts_settled),
            subtitle = pluralStringResource(R.plurals.accounts_count, count, count),
            expanded = expanded,
            onToggle = { expanded = !expanded },
        )
        AnimatedVisibility(
            visible = expanded,
            enter = FinoraMotion.expandIn(reduceMotion),
            exit = FinoraMotion.collapseOut(reduceMotion),
        ) {
            Column(Modifier.padding(start = SettledIndent), content = content)
        }
    }
}
