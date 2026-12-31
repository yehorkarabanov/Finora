package com.yehor.finora.ui.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.DialogProperties
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.ButtonTone
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.dialog.DialogHeader
import com.yehor.finora.designsystem.component.dialog.DialogSurface
import com.yehor.finora.designsystem.component.dialog.FinoraDialogFrame
import com.yehor.finora.designsystem.component.display.FinoraProgress
import com.yehor.finora.designsystem.component.display.StatusBanner
import com.yehor.finora.designsystem.component.layout.pageBackground
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.dataio.DataSummary
import com.yehor.finora.domain.money.withThousands
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Shared frame for every restore step. An outside tap never dismisses; Back dismisses only when
 * [dismissible]. Keeps the full-width card, capped at [Dimens.Data.DialogMaxWidth].
 */
@Composable
private fun RestoreDialog(
    onDismiss: () -> Unit,
    dismissible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    FinoraDialogFrame(
        onDismiss = onDismiss,
        modifier = Modifier
            .padding(horizontal = FinoraSpacing.xl, vertical = FinoraSpacing.xxl)
            .widthIn(max = Dimens.Data.DialogMaxWidth)
            .fillMaxWidth(),
        properties = DialogProperties(
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
        content = content,
    )
}

@Composable
internal fun RestoreProgressDialog(title: String, note: String?, onCancel: (() -> Unit)?) {
    RestoreDialog(onDismiss = { onCancel?.invoke() }, dismissible = onCancel != null) {
        RestoreProgressBody(title, note, onCancel)
    }
}

@Composable
private fun ColumnScope.RestoreProgressBody(title: String, note: String?, onCancel: (() -> Unit)?) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FinoraProgress()
        Spacer(Modifier.height(FinoraSpacing.xl))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        if (note != null) {
            Spacer(Modifier.height(FinoraSpacing.sm))
            Text(
                note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (onCancel != null) {
            Spacer(Modifier.height(FinoraSpacing.lg))
            TextAction(stringResource(R.string.action_cancel), onCancel)
        }
    }
}

@Composable
internal fun RestoreRejectedDialog(
    headline: String,
    problems: List<String>,
    onChooseAnother: () -> Unit,
    onClose: () -> Unit,
) {
    RestoreDialog(onDismiss = onClose) {
        RestoreRejectedBody(headline, problems, onChooseAnother, onClose)
    }
}

@Composable
private fun ColumnScope.RestoreRejectedBody(
    headline: String,
    problems: List<String>,
    onChooseAnother: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState()),
    ) {
        DialogHeader(stringResource(R.string.data_restore_reject_title), AppIcons.Error, destructive = true)
        Spacer(Modifier.height(FinoraSpacing.md))
        Text(headline, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (problems.isNotEmpty()) {
            Spacer(Modifier.height(FinoraSpacing.lg))
            GroupedCard(Modifier.fillMaxWidth()) {
                SelectionContainer {
                    Column(
                        Modifier.padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
                    ) {
                        problems.forEach { line ->
                            Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(FinoraSpacing.xxl))
    PrimaryButton(stringResource(R.string.data_restore_reject_choose_another), onChooseAnother)
    Spacer(Modifier.height(FinoraSpacing.sm))
    DialogTextButton(stringResource(R.string.data_restore_reject_close), onClose)
}

@Composable
internal fun RestorePreviewDialog(
    current: DataSummary?,
    incoming: DataSummary,
    upgradedFrom: Int?,
    backedUpFirst: Boolean,
    onBackUpFirst: () -> Unit,
    onReplace: () -> Unit,
    onCancel: () -> Unit,
) {
    RestoreDialog(onDismiss = onCancel) {
        RestorePreviewBody(current, incoming, upgradedFrom, backedUpFirst, onBackUpFirst, onReplace, onCancel)
    }
}

@Composable
internal fun ColumnScope.RestorePreviewBody(
    current: DataSummary?,
    incoming: DataSummary,
    upgradedFrom: Int?,
    backedUpFirst: Boolean,
    onBackUpFirst: () -> Unit,
    onReplace: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState()),
    ) {
        DialogHeader(stringResource(R.string.data_restore_preview_title), AppIcons.Warning, destructive = true)
        Spacer(Modifier.height(FinoraSpacing.md))
        Text(
            stringResource(R.string.data_restore_preview_warning),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (upgradedFrom != null) {
            Spacer(Modifier.height(FinoraSpacing.md))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(IconSize.Small))
                Spacer(Modifier.width(FinoraSpacing.xs))
                Text(
                    stringResource(R.string.data_restore_preview_upgrade_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(FinoraSpacing.lg))
        ComparisonTable(current, incoming, upgradedFrom)
    }

    Spacer(Modifier.height(FinoraSpacing.xxl))
    if (backedUpFirst) {
        StatusBanner(stringResource(R.string.data_restore_action_backed_up), icon = AppIcons.Success)
    } else {
        SecondaryButton(
            stringResource(R.string.data_restore_action_backup_first),
            onBackUpFirst,
            Modifier.fillMaxWidth(),
            icon = AppIcons.Export,
        )
    }
    Spacer(Modifier.height(FinoraSpacing.sm))
    PrimaryButton(stringResource(R.string.data_restore_action_replace), onReplace, tone = ButtonTone.Destructive)
    Spacer(Modifier.height(FinoraSpacing.sm))
    DialogTextButton(stringResource(R.string.action_cancel), onCancel)
}

@Composable
private fun DialogTextButton(text: String, onClick: () -> Unit) {
    TextAction(text, onClick, Modifier.fillMaxWidth())
}

@Composable
private fun ComparisonTable(current: DataSummary?, incoming: DataSummary, upgradedFrom: Int?) {
    fun count(value: Int?) = value?.toString()?.withThousands() ?: "—"
    val version = if (upgradedFrom != null) "$upgradedFrom → ${incoming.schemaVersion}" else incoming.schemaVersion.toString()

    val rows = listOf(
        Triple(stringResource(R.string.data_accounts), count(current?.accounts), count(incoming.accounts)),
        Triple(stringResource(R.string.data_transactions), count(current?.transactions), count(incoming.transactions)),
        Triple(stringResource(R.string.data_transfers), count(current?.transfers), count(incoming.transfers)),
        Triple(stringResource(R.string.data_categories), count(current?.categories), count(incoming.categories)),
        Triple(stringResource(R.string.data_tags), count(current?.tags), count(incoming.tags)),
        Triple(stringResource(R.string.data_schedules), count(current?.schedules), count(incoming.schedules)),
        Triple(stringResource(R.string.data_period), period(current), period(incoming)),
        Triple(stringResource(R.string.data_schema_version), current?.schemaVersion?.toString() ?: "—", version),
    )

    GroupedCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = FinoraSpacing.md, end = FinoraSpacing.md, top = FinoraSpacing.md, bottom = FinoraSpacing.sm),
            verticalAlignment = Alignment.Bottom,
        ) {
            Spacer(Modifier.weight(LabelWeight))
            ColumnLabel(stringResource(R.string.data_restore_preview_current_col), Modifier.weight(ValueWeight))
            ColumnLabel(stringResource(R.string.data_restore_preview_backup_col), Modifier.weight(ValueWeight))
        }
        rows.forEach { (label, now, backup) ->
            FinoraDivider(start = ListRowInset, end = ListRowInset)
            ComparisonRow(label, now, backup)
        }
    }
}

private const val LabelWeight = 1.3f
private const val ValueWeight = 1f

@Composable
private fun ColumnLabel(text: String, modifier: Modifier) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.End,
    )
}

@Composable
private fun ComparisonRow(label: String, current: String, incoming: String) {
    // A full date is wider than any number of the table, and would break in the middle.
    val style = if ('\n' in incoming) MaterialTheme.typography.bodySmall else AmountSmallStyle
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            modifier = Modifier.weight(LabelWeight),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            current,
            Modifier.weight(ValueWeight),
            style = style,
            textAlign = TextAlign.End,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            incoming,
            Modifier.weight(ValueWeight),
            style = style,
            textAlign = TextAlign.End,
            // What changes stands out; identical values stay quiet.
            color = if (incoming != current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** First and last operation dates, one under the other. */
private fun period(summary: DataSummary?): String {
    val first = summary?.firstOperationAt ?: return "—"
    val last = summary.lastOperationAt ?: return "—"
    val fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
    val zone = ZoneId.systemDefault()
    fun date(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().format(fmt)
    return "${date(first)}\n${date(last)}"
}

// --- Previews ---

private val PreviewCurrent = DataSummary(
    accounts = 9, activeAccounts = 8, categories = 31, tags = 12, transactions = 4874, transfers = 124,
    schedules = 8, firstOperationAt = 1_698_883_200_000, lastOperationAt = 1_794_441_600_000,
    databaseBytes = 2_400_000, schemaVersion = 3,
)
private val PreviewIncoming = PreviewCurrent.copy(transactions = 4612, tags = 10, lastOperationAt = 1_788_000_000_000)

@Composable
private fun RestorePreviewSample(dark: Boolean, backedUp: Boolean) {
    PreviewTheme(dark = dark) {
        Column(Modifier
            .pageBackground()
            .padding(FinoraSpacing.xl)) {
            DialogSurface {
                RestorePreviewBody(PreviewCurrent, PreviewIncoming, upgradedFrom = if (backedUp) null else 2, backedUp, {}, {}, {})
            }
        }
    }
}

@Preview(name = "Restore preview light", heightDp = 900)
@Composable
internal fun RestorePreviewLight() = RestorePreviewSample(dark = false, backedUp = false)

@Preview(name = "Restore preview dark", heightDp = 900)
@Composable
private fun RestorePreviewDark() = RestorePreviewSample(dark = true, backedUp = true)

@Composable
private fun RestoreRejectedSample(dark: Boolean) {
    PreviewTheme(dark = dark) {
        Column(Modifier
            .pageBackground()
            .padding(FinoraSpacing.xl)) {
            DialogSurface {
                RestoreRejectedBody(
                    "This file is not a Finora backup.",
                    listOf("transactions #12: account missing", "transactions #40: account missing"),
                    {},
                    {},
                )
            }
        }
    }
}

@Preview(name = "Restore rejected light")
@Composable
internal fun RestoreRejectedLight() = RestoreRejectedSample(dark = false)

@Preview(name = "Restore rejected dark")
@Composable
private fun RestoreRejectedDark() = RestoreRejectedSample(dark = true)

@Composable
private fun RestoreProgressSample(dark: Boolean) {
    PreviewTheme(dark = dark) {
        Column(Modifier
            .pageBackground()
            .padding(FinoraSpacing.xl)) {
            DialogSurface { RestoreProgressBody("Checking structure", null, onCancel = {}) }
        }
    }
}

@Preview(name = "Restore progress light")
@Composable
internal fun RestoreProgressLight() = RestoreProgressSample(dark = false)

@Preview(name = "Restore progress dark")
@Composable
private fun RestoreProgressDark() = RestoreProgressSample(dark = true)
