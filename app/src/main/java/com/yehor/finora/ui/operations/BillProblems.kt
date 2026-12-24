package com.yehor.finora.ui.operations

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.WarningLine
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.ui.common.shortWithSymbol

/** Under a form's row for a divided bill: what stops the save, then what deserves a look. Nothing when all is well. */
@Composable
internal fun BillProblems(errors: List<String>, warnings: List<String>, modifier: Modifier = Modifier) {
    if (errors.isEmpty() && warnings.isEmpty()) return
    Column(modifier.padding(start = ShelfContentInset, top = FinoraSpacing.xs), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
        errors.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        warnings.forEach { WarningLine(it) }
    }
}

/** What stops the save: [tooMuch] with the excess, or [missing] with the name of who needs an amount. */
@Composable
internal fun billErrors(split: ResolvedSplit, names: Map<Long, String>, @StringRes tooMuch: Int, @StringRes missing: Int): List<String> = buildList {
    split.excess?.let { add(stringResource(tooMuch, it.format())) }
    split.missingAmount?.let { add(stringResource(missing, names[it.accountId].orEmpty())) }
}

/** What was typed by hand and is out of date; [first] is the name of the first part. */
@Composable
internal fun billWarnings(split: ResolvedSplit, first: String, names: Map<Long, String>): List<String> = buildList {
    if (split.mineStale) add(stringResource(R.string.split_not_recalculated, first, shortWithSymbol(split.mine)))
    split.people.forEach { share ->
        val name = names[share.accountId].orEmpty()
        if (share.shareStale) add(stringResource(R.string.split_not_recalculated, name, shortWithSymbol(share.share)))
        val recorded = share.recorded
        if (share.recordedStale && recorded != null) add(stringResource(R.string.split_not_recalculated, name, shortWithSymbol(recorded)))
    }
}
