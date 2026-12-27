package com.yehor.finora.ui.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.TintedBadge
import com.yehor.finora.designsystem.component.input.HeadlineField
import com.yehor.finora.designsystem.component.input.SmallPill
import com.yehor.finora.designsystem.component.layout.PillFlow
import com.yehor.finora.designsystem.dots.DotCloud
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.icon.IconKeys
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.ColorStrip
import com.yehor.finora.ui.common.FieldNote
import com.yehor.finora.ui.common.IconStrip

/** The circle of a category that the form is about. */
private val FaceSize = 74.dp

/** The icon on it. */
private val FaceIcon = 32.dp

/**
 * The form as the category itself: its icon in its colour, the name in large letters, what it belongs to, and strips of icons
 * and colours. [parentError] says what is wrong with the parent.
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
    val fallback = ColorPalette.defaultFor(state.type)
    val finance = MaterialTheme.finance
    val color = finance.accent(ColorPalette.resolve(state.color, fallback))
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(FinoraSpacing.xs), Alignment.CenterHorizontally) {
        DotCloud(color) {
            Box(Modifier.size(FaceSize).background(color, CircleShape), Alignment.Center) {
                Icon(IconCatalog.get(state.icon), contentDescription = null, Modifier.size(FaceIcon), tint = finance.inkOn(color))
            }
        }
        HeadlineField(state.name, onName, stringResource(R.string.category_form_name))
        NameNotes(state)
        PillFlow {
            TintedBadge(stringResource(state.type.labelRes()), state.type.kindColor(), Modifier.align(Alignment.CenterVertically))
            val title = stringResource(R.string.category_form_parent_title)
            val parent = state.parentId?.let { state.tree.category(it)?.name }
            val label = parent?.let { stringResource(R.string.category_form_in_parent, it) } ?: stringResource(R.string.picker_no_parent)
            SmallPill(label, onPickParent, Modifier.semantics { contentDescription = title }, icon = AppIcons.Expand)
        }
        if (parentError != null) FieldNote(parentError, isError = true)
    }
    IconStrip(IconKeys.categoryGroups, state.icon, state.color, fallback, onIcon, Modifier.padding(top = FinoraSpacing.sm))
    ColorStrip(state.color, onColor, Modifier.padding(top = FinoraSpacing.sm))
}
