package com.yehor.finora.ui.common

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.display.ErrorNote
import com.yehor.finora.designsystem.component.layout.PageScaffold
import com.yehor.finora.designsystem.component.list.GroupedCardShape
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.formGap
import com.yehor.finora.designsystem.theme.pageMargin

// Shared building blocks of the full-screen edit forms (account, category, recurring): Obsidian top bar,
// scrolling column of grouped cards and a pinned full-width mint CTA. Row styling reuses the editor's
// ShelfRow / ShelfIcon / FinoraDivider so every form reads like the transaction editor.

/**
 * Scaffold of an edit form: [TopBar], the scrolling [content] with `pageMargin`s and [bottomBar]
 * (normally a [FormCtaBar], which owns the bottom insets). [actions] are the bar's round buttons. Form routes hide the
 * floating nav bar.
 */
@Composable
internal fun FormScreen(
    title: String,
    onBack: () -> Unit,
    bottomBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    scroll: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    // TopBar applies the status-bar inset and its own margins.
    FormScaffold(topBar = { TopBar(title, onBack, actions = actions) }, bottomBar = bottomBar, modifier = modifier, scroll = scroll, content = content)
}

/**
 * [FormScreen] with a custom header row (the editor's close button and kind pill). The slot sits below the status
 * bar with the same 8dp and side margins the keypad screen gives its bar.
 */
@Composable
internal fun FormScreen(
    topBar: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    FormScaffold(
        topBar = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = pageMargin, end = pageMargin, top = FinoraSpacing.sm),
            ) { topBar() }
        },
        bottomBar = bottomBar,
        modifier = modifier,
        content = content,
    )
}

@Composable
private fun FormScaffold(
    topBar: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
    modifier: Modifier,
    scroll: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    PageScaffold(
        modifier = modifier.imePadding(),
        topBar = topBar,
        bottomBar = bottomBar,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scroll)
                .padding(start = pageMargin, end = pageMargin, top = FinoraSpacing.sm, bottom = FinoraSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(formGap),
            content = content,
        )
    }
}

/** Pinned bottom bar: an optional centered [error] line above the full-width pill CTA, with a round button [beside] it if there is one. */
@Composable
internal fun FormCtaBar(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    beside: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = pageMargin, end = pageMargin, top = FinoraSpacing.sm, bottom = FinoraSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
    ) {
        if (error != null) {
            ErrorNote(error, MaterialTheme.typography.bodyMedium, Modifier.fillMaxWidth())
        }
        if (beside == null) {
            PrimaryButton(text = label, onClick = onClick, enabled = enabled)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(WidgetGap), verticalAlignment = Alignment.CenterVertically) {
                PrimaryButton(label, onClick, Modifier.weight(1f), enabled = enabled)
                beside()
            }
        }
    }
}

/** Red outline over a [com.yehor.finora.designsystem.component.list.GroupedCard] holding an invalid field. */
@Composable
internal fun Modifier.errorOutline(isError: Boolean): Modifier =
    if (isError) border(FinoraSize.hairline, MaterialTheme.colorScheme.error, GroupedCardShape) else this

/** A validation or helper line under a field. */
@Composable
internal fun FieldNote(text: String, isError: Boolean, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
