package com.yehor.finora.ui.operations

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.input.SmallPill
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import java.text.DecimalFormatSymbols

/**
 * Header of the details sheet: "Details" and the kind with the ⋯ menu, then the amount (tap to edit) and an
 * "Edit amount" pill. A transfer passes its sent side. Static: no number animation.
 */
@Composable
internal fun DetailsAmountHeader(
    kindLabel: String,
    sign: String,
    amountText: String,
    currencySymbol: String,
    isError: Boolean,
    onEditAmount: () -> Unit,
    onDuplicate: (() -> Unit)?,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val symbols = remember { DecimalFormatSymbols.getInstance() }
    val editAmount = stringResource(R.string.editor_edit_amount)
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.editor_details),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                kindLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(start = 10.dp),
            )
            EditorMoreMenu(onDuplicate = onDuplicate, onDelete = onDelete)
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 8.dp),
        ) {
            val interaction = remember { MutableInteractionSource() }
            Column(
                Modifier
                    .pressScale(interaction)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClickLabel = editAmount,
                        onClick = onEditAmount,
                    )
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                EditorAmount(
                    sign = sign,
                    amountText = amountText,
                    currencySymbol = currencySymbol,
                    symbols = symbols,
                    isError = isError,
                    maxFontSize = 44.sp,
                )
            }
            SmallPill(label = editAmount, onClick = onEditAmount)
        }
    }
}

@Composable
private fun HeaderPreview(dark: Boolean, kind: String, sign: String, amount: String, symbol: String, isError: Boolean = false) {
    PreviewTheme(dark) {
        androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            DetailsAmountHeader(
                kindLabel = kind,
                sign = sign,
                amountText = amount,
                currencySymbol = symbol,
                isError = isError,
                onEditAmount = {},
                onDuplicate = {},
                onDelete = {},
                modifier = Modifier.padding(horizontal = FinoraSpacing.screen, vertical = 12.dp),
            )
        }
    }
}

@Preview(name = "Header expense · light", showBackground = true, widthDp = 380)
@Composable
private fun HeaderExpenseLightPreview() = HeaderPreview(false, "Expense", FORM_MINUS, "1234.50", "$")

@Preview(name = "Header expense · dark", showBackground = true, widthDp = 380)
@Composable
private fun HeaderExpenseDarkPreview() = HeaderPreview(true, "Expense", FORM_MINUS, "1234.50", "$")

@Preview(name = "Header transfer · light", showBackground = true, widthDp = 380)
@Composable
private fun HeaderTransferLightPreview() = HeaderPreview(false, "Transfer", FORM_MINUS, "250", "€")

@Preview(name = "Header transfer · dark", showBackground = true, widthDp = 380)
@Composable
private fun HeaderTransferDarkPreview() = HeaderPreview(true, "Transfer", FORM_MINUS, "250", "€")
