package com.yehor.finora.ui.categories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.Badge
import com.yehor.finora.designsystem.component.input.HeadlineField
import com.yehor.finora.designsystem.component.input.SmallPill
import com.yehor.finora.designsystem.component.layout.PillFlow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconKeys
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.FieldNote
import com.yehor.finora.ui.common.IconColorEmblem

/**
 * The form as the category itself: its icon in its colour, the name in large letters, and what it belongs to. The icon
 * opens the sheet for both. [parentError] says what is wrong with the parent.
 */
@Composable
internal fun CategoryFace(
    state: CategoryFormState,
    parentError: String?,
    onName: (String) -> Unit,
    onIcon: (String) -> Unit,
    onColor: (Long) -> Unit,
    onPickParent: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(FinoraSpacing.xs), Alignment.CenterHorizontally) {
        IconColorEmblem(IconKeys.categoryGroups, state.icon, state.color, ColorPalette.defaultFor(state.type), onIcon, onColor)
        HeadlineField(state.name, onName, stringResource(R.string.category_form_name))
        NameNotes(state)
        PillFlow {
            Badge(stringResource(state.type.labelRes()), tint = state.type.kindColor(), modifier = Modifier.align(Alignment.CenterVertically))
            val title = stringResource(R.string.category_form_parent_title)
            val parent = state.parentId?.let { state.tree.category(it)?.name }
            val label = parent?.let { stringResource(R.string.category_form_in_parent, it) } ?: stringResource(R.string.picker_no_parent)
            SmallPill(label, onPickParent, Modifier.semantics { contentDescription = title }, icon = AppIcons.Expand)
        }
        if (parentError != null) FieldNote(parentError, isError = true)
    }
}
