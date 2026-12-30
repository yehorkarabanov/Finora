package com.yehor.finora.ui.tags

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.catalog.DotsSheetPreview
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.display.CloudEmblem
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.input.HeadlineField
import com.yehor.finora.designsystem.component.input.PickerStrip
import com.yehor.finora.designsystem.component.layout.bleed
import com.yehor.finora.designsystem.component.list.TitleRow
import com.yehor.finora.designsystem.component.sheet.SheetAction
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.ui.common.ColorGrid
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.ColorSwatch
import com.yehor.finora.ui.common.FieldNote
import com.yehor.finora.ui.common.NoColorSwatch

/**
 * The sheet of a tag as the tag itself: its sign in its colour, the name in large letters, and the palette. While somebody is
 * [typing] the palette is one line, and "no colour" is the first circle of it.
 */
@Composable
internal fun TagFace(
    state: TagDialogState,
    name: String,
    color: Long?,
    onNameChange: (String) -> Unit,
    onColorChange: (Long?) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    nameFocusRequester: FocusRequester? = null,
    typing: Boolean = false,
) {
    val action = TagFormLogic.action(name, state.isEdit)
    val enabled = TagFormLogic.isEnabled(action)
    Column(modifier.padding(bottom = FinoraSpacing.lg)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            CloudEmblem(color?.let { MaterialTheme.finance.accent(it) } ?: MaterialTheme.colorScheme.onSurfaceVariant, "#")
            HeadlineField(
                name,
                onNameChange,
                stringResource(R.string.tag_face_name),
                if (nameFocusRequester != null) Modifier.focusRequester(nameFocusRequester) else Modifier,
                onImeAction = { if (enabled) onSave() },
            )
            val error = tagNameError(state) ?: if (action == TagFormAction.NAME_TOO_LONG) stringResource(R.string.tag_form_error_too_long) else null
            error?.let { FieldNote(it, isError = true) }
            if (typing) {
                PickerStrip(listOf<Long?>(null) + ColorPalette.colors, color, { it ?: "none" }, Modifier.bleed(FinoraSpacing.xl), inset = FinoraSpacing.xl) { argb, chosen ->
                    if (argb == null) NoColorSwatch(stringResource(R.string.tag_form_no_color), chosen) { onColorChange(null) }
                    else ColorSwatch(argb, chosen, onColorChange)
                }
            } else {
                TitleRow({ Overline(stringResource(R.string.picker_color), it.padding(start = FinoraSpacing.xs).semantics { heading() }, quiet = true) }, Modifier.padding(top = FinoraSpacing.md)) {
                    // The title stays where it is when the action goes.
                    Spacer(Modifier.height(FinoraSize.touch))
                    if (color != null) SheetAction(stringResource(R.string.tag_form_no_color), onClick = { onColorChange(null) }, quiet = true)
                }
                ColorGrid(color, onColorChange, Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.sm))
            }
        }
        PrimaryButton(stringResource(if (state.isEdit) R.string.action_save else R.string.tag_face_create), onSave, enabled = enabled, modifier = Modifier.padding(top = FinoraSpacing.sm))
    }
}

@Composable
private fun FacePreview(dark: Boolean, name: String, color: Long?, typing: Boolean) = DotsSheetPreview(dark) {
    TagFace(TagDialogState(isEdit = !typing, tagId = 1, name = name, color = color), name, color, {}, {}, {}, typing = typing)
}

@Preview(widthDp = 360, heightDp = 640, name = "Tag, edited")
@Composable
private fun TagFaceEditPreview() = FacePreview(dark = true, "vacation", ColorPalette.colors[13], typing = false)

@Preview(widthDp = 360, heightDp = 640, name = "Tag without a colour")
@Composable
private fun TagFaceNoColorPreview() = FacePreview(dark = false, "vacation", null, typing = false)

@Preview(widthDp = 360, heightDp = 460, name = "Tag, new, over the keyboard")
@Composable
private fun TagFaceTypingPreview() = FacePreview(dark = true, "", null, typing = true)
