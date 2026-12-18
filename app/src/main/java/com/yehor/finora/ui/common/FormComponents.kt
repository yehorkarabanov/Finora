package com.yehor.finora.ui.common

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.list.GroupedCardShape
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSpacing

// Shared building blocks of the full-screen edit forms (account, category, recurring): Obsidian top bar,
// scrolling column of grouped cards and a pinned full-width mint CTA. Row styling reuses the editor's
// ShelfRow / ShelfIcon / FinoraDivider so every form reads like the transaction editor.

/**
 * Scaffold of an edit form: [TopBar], the scrolling [content] with `FinoraSpacing.xl` margins and [bottomBar]
 * (normally a [FormCtaBar], which owns the bottom insets). Form routes hide the floating nav bar.
 */
@Composable
internal fun FormScreen(
    title: String,
    onBack: () -> Unit,
    bottomBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // TopBar applies the status-bar inset and its own margins.
    FormScaffold(topBar = { TopBar(title, onBack) }, bottomBar = bottomBar, modifier = modifier, content = content)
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
                    .padding(start = FinoraSpacing.xl, end = FinoraSpacing.xl, top = FinoraSpacing.sm),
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
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        modifier = modifier.imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = topBar,
        bottomBar = bottomBar,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = FinoraSpacing.xl, end = FinoraSpacing.xl, top = FinoraSpacing.xs, bottom = FinoraSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
            content = content,
        )
    }
}

/** Pinned bottom bar: an optional centered [error] line above the full-width pill CTA. */
@Composable
internal fun FormCtaBar(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
) {
    Column(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = FinoraSpacing.xl, end = FinoraSpacing.xl, top = FinoraSpacing.sm, bottom = FinoraSpacing.md),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
    ) {
        if (error != null) {
            Text(
                error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        PrimaryButton(text = label, onClick = onClick, enabled = enabled)
    }
}

/** Red outline over a [com.yehor.finora.designsystem.component.list.GroupedCard] holding an invalid field. */
@Composable
internal fun Modifier.errorOutline(isError: Boolean): Modifier =
    if (isError) border(1.dp, MaterialTheme.colorScheme.error, GroupedCardShape) else this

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

/**
 * A card row with a leading [icon], a muted [label] and an inline text field; [notes] holds the
 * validation lines below the field.
 */
@Composable
internal fun FormTextRow(
    icon: @Composable () -> Unit,
    label: String?,
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    textStyle: TextStyle = MaterialTheme.typography.titleMedium,
    keyboardOptions: KeyboardOptions = KeyboardOptions(
        capitalization = KeyboardCapitalization.Sentences,
        imeAction = ImeAction.Done,
    ),
    trailing: (@Composable () -> Unit)? = null,
    notes: @Composable ColumnScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Column(Modifier.weight(1f)) {
            if (label != null) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                maxLines = maxLines,
                textStyle = textStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = keyboardOptions,
                modifier = Modifier.fillMaxWidth().padding(top = FinoraSpacing.xs),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) {
                            Text(hint, style = textStyle, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = FinoraAlpha.MUTED))
                        }
                        inner()
                    }
                },
            )
            notes()
        }
        trailing?.invoke()
    }
}
