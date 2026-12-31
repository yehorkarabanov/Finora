package com.yehor.finora.designsystem.component.sheet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize

/**
 * Sheet title with an optional trailing action ("Clear", "Done").
 * The trailing slot is always laid out at 48dp minimum height, so the header never changes
 * height when [trailing] appears or disappears (the sheet does not jump).
 */
@Composable
fun SheetHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    /** Drawn instead of [title], in its style and color. It says the same to a screen reader. */
    titleContent: (@Composable () -> Unit)? = null,
    /** For a step of a sheet: an arrow before the title. */
    onBack: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = FinoraSize.touch),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            // The arrow is in line with what is under it; its target is wider.
            Box(Modifier.padding(end = FinoraSpacing.lg).width(IconSize.Default), Alignment.Center) {
                RoundIconButton(AppIcons.Back, stringResource(R.string.navigate_back), onBack, Modifier.requiredSize(FinoraSize.touch), contained = false)
            }
        }
        if (titleContent != null) {
            Box(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                // The style itself, not merged with the one around the header: it is the same text either way.
                CompositionLocalProvider(
                    LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                    LocalTextStyle provides MaterialTheme.typography.titleLarge,
                    content = titleContent,
                )
            }
        } else {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }
        Box(Modifier.heightIn(min = FinoraSize.touch), contentAlignment = Alignment.Center) { trailing?.invoke() }
    }
}
