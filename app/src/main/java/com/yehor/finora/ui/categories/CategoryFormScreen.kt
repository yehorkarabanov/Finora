package com.yehor.finora.ui.categories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.TintedBadge
import com.yehor.finora.designsystem.component.input.FormTextRow
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.ShelfIcon
import com.yehor.finora.designsystem.component.list.ShelfRow
import com.yehor.finora.designsystem.component.list.ShelfValue
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconKeys
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryRules.ParentCheck
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.common.CategoryTreePicker
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.ColorPicker
import com.yehor.finora.ui.common.FieldNote
import com.yehor.finora.ui.common.FormCtaBar
import com.yehor.finora.ui.common.FormScreen
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.IconPicker
import com.yehor.finora.ui.common.PickerMode
import com.yehor.finora.ui.common.errorOutline

@Composable
fun CategoryEditScreen(
    onBack: () -> Unit,
    onCreated: ((Long) -> Unit)? = null,
    viewModel: CategoryEditViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) {
            val id = state.createdCategoryId
            if (id != null && onCreated != null) onCreated(id) else onBack()
        }
    }
    var pickParent by rememberSaveable { mutableStateOf(false) }

    CategoryFormContent(
        state = state,
        onBack = onBack,
        onName = viewModel::onName,
        onIcon = viewModel::onIcon,
        onColor = viewModel::onColor,
        onPickParent = { pickParent = true },
        onSave = viewModel::save,
    )

    if (pickParent) {
        FinoraSheet(onDismiss = { pickParent = false }) {
            CategoryTreePicker(
                type = state.type,
                mode = PickerMode.Parent(movingId = state.categoryId),
                selectedId = state.parentId,
                onSelect = { viewModel.onParent(it); pickParent = false },
                modifier = Modifier.padding(bottom = FinoraSpacing.lg),
            )
        }
    }
}

@Composable
internal fun CategoryFormContent(
    state: CategoryFormState,
    onBack: () -> Unit,
    onName: (String) -> Unit,
    onIcon: (String) -> Unit,
    onColor: (Long) -> Unit,
    onPickParent: () -> Unit,
    onSave: () -> Unit,
) {
    val rejection = state.parentRejected ?: state.parentCheck.takeIf { it != ParentCheck.OK }
    val parentName = state.parentId?.let { state.tree.category(it)?.name }
    val cta = CategoryFormLogic.ctaState(state.isEdit, state.nameError, state.parentCheck)
    val ctaLabel = stringResource(
        when (cta) {
            CategoryFormLogic.CtaState.CREATE -> R.string.category_cta_create
            CategoryFormLogic.CtaState.SAVE -> R.string.transaction_form_cta_save
            CategoryFormLogic.CtaState.NAME_MISSING -> R.string.category_cta_name_missing
            CategoryFormLogic.CtaState.NAME_TOO_LONG -> R.string.category_cta_name_long
            CategoryFormLogic.CtaState.PARENT_INVALID -> R.string.category_cta_parent_invalid
        },
    )

    val parentError = rejection?.let {
        stringResource(
            when (it) {
                ParentCheck.SELF -> R.string.category_form_error_self
                ParentCheck.CYCLE -> R.string.category_form_error_cycle
                ParentCheck.TYPE_MISMATCH -> R.string.category_form_error_type
                ParentCheck.TOO_DEEP -> R.string.category_form_error_deep
                ParentCheck.OK -> R.string.category_form_error_generic
            },
        )
    }

    FormScreen(
        title = stringResource(if (state.isEdit) R.string.category_form_edit_title else R.string.category_form_new_title),
        onBack = onBack,
        bottomBar = {
            FormCtaBar(
                label = ctaLabel,
                enabled = state.canSave,
                onClick = onSave,
                error = if (state.saveFailed) stringResource(R.string.category_form_error_generic) else null,
            )
        },
    ) {
        if (MaterialTheme.widgets) {
            CategoryFace(state, parentError, onName, onIcon, onColor, onPickParent)
            return@FormScreen
        }
        NameGroup(state, onName)

        GroupedCard(Modifier.fillMaxWidth().padding(top = FinoraSpacing.sm).errorOutline(rejection != null)) {
            val parent = state.parentId?.let { state.tree.category(it) }
            ShelfRow(
                icon = {
                    if (parent != null) {
                        IconBadge(parent.icon, parent.color, ColorPalette.defaultFor(parent.type))
                    } else {
                        ShelfIcon(AppIcons.Category)
                    }
                },
                label = stringResource(R.string.category_form_parent_title),
                onClick = onPickParent,
                supporting = parentError,
                supportingIsError = true,
                trailing = {
                    ShelfValue(parentName ?: stringResource(R.string.picker_no_parent), muted = parentName == null)
                    Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                },
            )
        }

        TitledSection(stringResource(R.string.picker_icon) + " · " + stringResource(R.string.picker_color), Modifier.padding(top = FinoraSpacing.sm)) {
            GroupedCard(Modifier.fillMaxWidth()) {
                IconPicker(IconKeys.categoryGroups, state.icon, state.color, ColorPalette.defaultFor(state.type), onIcon)
                FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                Column(Modifier.padding(ListRowInset)) {
                    Text(
                        stringResource(R.string.picker_color),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = FinoraSpacing.md).semantics { heading() },
                    )
                    ColorPicker(state.color, onColor)
                }
            }
        }
    }
}

/** Name with the live icon badge and its counter, then the fixed type row. */
@Composable
private fun NameGroup(state: CategoryFormState, onName: (String) -> Unit) {
    GroupedCard(Modifier.fillMaxWidth().errorOutline(state.showsNameError)) {
        FormTextRow(
            icon = { IconBadge(state.icon, state.color, ColorPalette.defaultFor(state.type)) },
            label = stringResource(R.string.category_form_name),
            value = state.name,
            onValueChange = onName,
            hint = stringResource(R.string.category_form_name),
            textStyle = MaterialTheme.typography.titleMedium,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            notes = { NameNotes(state) },
        )
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        ShelfRow(
            icon = { ShelfIcon(AppIcons.Tag) },
            label = stringResource(R.string.account_form_type),
            onClick = null,
            trailing = { TintedBadge(stringResource(state.type.labelRes()), state.type.kindColor()) },
        )
    }
}

/** A new category is not wrong yet for having no name. */
private val CategoryFormState.showsNameError: Boolean
    get() = nameError == CategoryFormLogic.NameError.TOO_LONG || (nameError == CategoryFormLogic.NameError.EMPTY && name.isNotEmpty())

/** Under the name: what is wrong with it, and how long it is. */
@Composable
internal fun NameNotes(state: CategoryFormState) {
    val tooLong = state.nameError == CategoryFormLogic.NameError.TOO_LONG
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        FieldNote(
            when {
                tooLong -> stringResource(R.string.category_form_error_name_long)
                state.showsNameError -> stringResource(R.string.category_form_error_name_empty)
                else -> ""
            },
            isError = true,
            modifier = Modifier.weight(1f),
        )
        FieldNote(stringResource(R.string.category_form_name_counter, state.name.trim().length, CategoryFormLogic.NAME_MAX), isError = tooLong)
    }
}

// ---- Previews ----

internal fun previewFormState(name: String, parentId: Long? = 1L, saveFailed: Boolean = false) = CategoryFormState(
    categoryId = null,
    loaded = true,
    name = name,
    type = CategoryType.EXPENSE,
    icon = "coffee",
    color = ColorPalette.colors[4],
    parentId = parentId,
    tree = CategoryTree(listOf(Category(1, "Food", "restaurant", null, CategoryType.EXPENSE, null, 0))),
    saveFailed = saveFailed,
)

@Composable
private fun FormPreview(dark: Boolean, state: CategoryFormState) {
    PreviewTheme(dark) {
        CategoryFormContent(state, {}, {}, {}, {}, {}, {})
    }
}

@Preview(showBackground = true, heightDp = 800, name = "Category form light")
@Composable
internal fun FormPreviewLight() = FormPreview(dark = false, state = previewFormState("Cafes"))

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 800, name = "Category form dark")
@Composable
private fun FormPreviewDark() = FormPreview(dark = true, state = previewFormState("Cafes", saveFailed = true))

@Preview(showBackground = true, heightDp = 800, name = "Category form empty light")
@Composable
internal fun FormEmptyPreviewLight() = FormPreview(dark = false, state = previewFormState("", parentId = null))

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 800, name = "Category form too long dark")
@Composable
private fun FormLongPreviewDark() = FormPreview(dark = true, state = previewFormState("x".repeat(55)))
