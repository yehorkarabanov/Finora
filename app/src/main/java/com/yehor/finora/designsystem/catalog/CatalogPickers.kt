package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.designsystem.component.sheet.CurrencyPickerContent
import com.yehor.finora.designsystem.component.sheet.FinoraSheetBody
import com.yehor.finora.designsystem.component.sheet.FinoraSheetShape
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.money.CurrencyRegistry

// The sheets for choosing as a look with dots has them: their rows lie on the sheet itself.

/** [content] on a sheet of the second look, without its window. */
@Composable
internal fun DotsSheetPreview(dark: Boolean, content: @Composable ColumnScope.() -> Unit) = PreviewTheme(dark, StyleId.NOTHING) {
    Surface(shape = FinoraSheetShape, color = MaterialTheme.colorScheme.surfaceContainer) { FinoraSheetBody(content) }
}

@Composable
private fun CurrencyPreview(dark: Boolean) = DotsSheetPreview(dark) {
    CurrencyPickerContent(
        selected = CurrencyRegistry.get("PLN"),
        onSelect = {},
        title = "Currency",
        currencies = CurrencyRegistry.all,
        modifier = Modifier.fillMaxHeight(),
        recent = listOf("EUR", "USD", "UAH").map(CurrencyRegistry::get),
    )
}

@Preview(widthDp = 360, heightDp = 720, name = "Currencies on the sheet, dark")
@Composable
private fun CurrencySheetDarkPreview() = CurrencyPreview(dark = true)

@Preview(widthDp = 360, heightDp = 720, name = "Currencies on the sheet, light")
@Composable
private fun CurrencySheetLightPreview() = CurrencyPreview(dark = false)
