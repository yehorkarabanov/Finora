package com.yehor.finora.designsystem.component.sheet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.list.BareRows
import com.yehor.finora.designsystem.theme.FinoraSpacing

/**
 * The inside of a sheet in which several things are chosen, in a look with dots: the title, a quiet "Reset" while there is
 * something to take back ([onReset] is not null), the [content] on the sheet itself, and one "Done". With [onBack] it is a
 * step of a larger sheet. [content] scrolls itself: give it `Modifier.weight(1f, fill = false)`.
 */
@Composable
fun ChoicePage(
    title: String,
    onDone: () -> Unit,
    onReset: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    doneEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) = Column(modifier.fillMaxWidth().padding(bottom = FinoraSpacing.lg)) {
    SheetHeader(
        title,
        Modifier.padding(bottom = FinoraSpacing.sm),
        trailing = { if (onReset != null) SheetAction(stringResource(R.string.filter_reset), onReset, quiet = true) },
        onBack = onBack,
    )
    BareRows { content() }
    PrimaryButton(stringResource(R.string.selector_done), onDone, enabled = doneEnabled, modifier = Modifier.padding(top = FinoraSpacing.md))
}
