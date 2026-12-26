package com.yehor.finora.ui.operations

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.SmallPill
import com.yehor.finora.designsystem.component.layout.PillFlow
import com.yehor.finora.designsystem.component.layout.countTargetAs
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.menu.MenuAction
import com.yehor.finora.designsystem.component.menu.MoreMenuButton
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.isUnsaved
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionDraftValidator
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.FormTextRow
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.NewAccountBadge
import com.yehor.finora.ui.common.PendingTagChip
import com.yehor.finora.ui.common.TagChip
import com.yehor.finora.ui.common.TagPicker
import com.yehor.finora.ui.common.rememberTimeFormatter
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// Building blocks shared by the Expense/Income and the Transfer modes of the unified editor.

internal const val FORM_MINUS = "−"

// ---------------------------------------------------------------------------
// Stage
// ---------------------------------------------------------------------------

/** The editor's two stages: typing the amount on the keypad, or the details shelf raised over it. */
enum class EditorStage { AMOUNT, DETAILS }

/** New operations start on the keypad; existing ones, and those with an amount already [filledIn], with the details shelf up. */
fun initialStage(isEdit: Boolean, filledIn: Boolean = false): EditorStage =
    if (isEdit || filledIn) EditorStage.DETAILS else EditorStage.AMOUNT

// ---------------------------------------------------------------------------
// Top bar
// ---------------------------------------------------------------------------

/**
 * Round ✕, the Expense | Income | Transfer pill and, when editing, the ⋯ menu (Duplicate, Delete).
 * In edit mode the kind is fixed, so taps on the other segments are ignored.
 */
@Composable
internal fun EditorTopBar(
    mode: EditorMode,
    isEdit: Boolean,
    onClose: () -> Unit,
    onModeChange: (EditorMode) -> Unit,
    onDuplicate: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    EditorHeaderRow(
        tabs = listOf(
            stringResource(R.string.transaction_kind_expense),
            stringResource(R.string.transaction_kind_income),
            stringResource(R.string.transaction_kind_transfer),
        ),
        selected = mode.ordinal,
        locked = isEdit,
        onSelect = { onModeChange(EditorMode.entries[it]) },
        onClose = onClose,
        menu = if (isEdit) {
            { EditorMoreMenu(onDuplicate = onDuplicate, onDelete = onDelete) }
        } else {
            null
        },
    )
}

/** The ⋯ button with its Duplicate / Delete menu. */
@Composable
internal fun EditorMoreMenu(onDuplicate: (() -> Unit)?, onDelete: () -> Unit) {
    MoreMenuButton(
        listOfNotNull(
            onDuplicate?.let { MenuAction(stringResource(R.string.transaction_form_duplicate), AppIcons.Duplicate, it) },
            MenuAction(stringResource(R.string.action_delete), AppIcons.Delete, onDelete, destructive = true),
        ),
    )
}

/** A longer account name is cut, so the balance beside it always fits. */
private val PillNameMaxWidth = 180.dp

/** Column of one recent category: its badge and a one-line name. */
private val RecentCategoryWidth = 68.dp

/** The account pill under the amount: icon, name, balance and ⇅; tapping it opens the account picker or the payment sheet. */
@Composable
internal fun AccountSelectorPill(
    account: Account?,
    balance: Money?,
    symbols: DecimalFormatSymbols,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** "2 accounts" in place of one account and its balance. */
    several: String? = null,
    /** Shown while there is no [account]. */
    placeholder: String = stringResource(R.string.transaction_form_account),
    onClickLabel: String = stringResource(R.string.transaction_form_change_account),
) {
    val name = several ?: account?.name ?: placeholder
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
        modifier = modifier
            .heightIn(min = FinoraSize.touch)
            .pressScale(interaction)
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, PillShape)
            .border(hairline(MaterialTheme.finance.isDark), PillShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = onClickLabel,
                onClick = onClick,
            )
            .padding(start = FinoraSpacing.sm, end = FinoraSpacing.md, top = FinoraSpacing.sm, bottom = FinoraSpacing.sm),
    ) {
        if (several != null) {
            RoundIcon(AppIcons.Linked, MaterialTheme.colorScheme.primary, size = FinoraSize.badgeSm)
        } else {
            IconBadge(account?.icon, account?.color, ColorPalette.ACCOUNT_DEFAULT, size = FinoraSize.badgeSm)
        }
        NameAndBalance(
            name = {
                Text(
                    name,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (account == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = PillNameMaxWidth),
                )
            },
            balance = {
                if (several != null) {
                    Unit
                } else if (account?.isUnsaved == true) {
                    NewAccountBadge()
                } else if (balance != null) {
                    Text(
                        formatMoney(balance, symbols),
                        style = AmountSmallStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.shrinkToFit(),
                    )
                }
            },
            // Measured last, in what the icons leave.
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(AppIcons.SwapVertical, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(IconSize.Small))
    }
}

/**
 * The pill's two texts. When both do not fit, the name is cut to what the balance leaves but keeps at least half of the
 * width, and the balance is scaled down into the rest: the account stays recognizable and no digit is lost.
 */
@Composable
private fun NameAndBalance(name: @Composable () -> Unit, balance: @Composable () -> Unit, modifier: Modifier = Modifier) {
    Layout(contents = listOf(name, balance), modifier = modifier) { (names, balances), constraints ->
        val gap = if (balances.isEmpty()) 0 else FinoraSpacing.sm.roundToPx()
        val room = (constraints.maxWidth - gap).coerceAtLeast(0)
        val wanted = balances.sumOf { it.maxIntrinsicWidth(constraints.maxHeight) }
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val nameText = names.single().measure(loose.copy(maxWidth = if (wanted == 0) room else maxOf(room - wanted, room / 2)))
        val balanceText = balances.singleOrNull()?.measure(loose.copy(maxWidth = room - nameText.width))
        val height = maxOf(nameText.height, balanceText?.height ?: 0)
        layout(nameText.width + gap + (balanceText?.width ?: 0), height) {
            nameText.placeRelative(0, (height - nameText.height) / 2)
            balanceText?.placeRelative(nameText.width + gap, (height - balanceText.height) / 2)
        }
    }
}

/**
 * The +10/+25/+50 quick-add pills and the clear pill while an amount is typed (both only with [showAmountPills]),
 * then an optional [trailing] pill (the calculator toggle, which keeps its place while the calculator is open).
 */
@Composable
internal fun QuickAmountRow(
    amountText: String,
    currencySymbol: String,
    onAmountChange: (String) -> Unit,
    showAmountPills: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
        if (showAmountPills) {
            listOf(10, 25, 50).forEach { inc ->
                SmallPill(label = quickAmountLabel(inc, currencySymbol), onClick = { onAmountChange(AmountKeypad.add(amountText, inc)) })
            }
        }
        if (showAmountPills && amountText.isNotEmpty()) {
            val clear = stringResource(R.string.transaction_form_clear_amount)
            SmallPill(label = null, onClick = { onAmountChange("") }, modifier = Modifier.semantics { contentDescription = clear }, icon = AppIcons.Close)
        }
        trailing?.invoke()
    }
}

// ---------------------------------------------------------------------------
// Shelf rows (one GroupedCard)
// ---------------------------------------------------------------------------

/**
 * One row of the details card: round icon, muted [label], [trailing] value at the end; [supporting] is a
 * second line (red when [supportingIsError]); [below] holds extra controls under the row. A control in a 48dp target
 * at the end does not make the row taller.
 */
@Composable
internal fun ShelfRow(
    icon: @Composable () -> Unit,
    label: String,
    onClick: (() -> Unit)?,
    supporting: String? = null,
    supportingIsError: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
    below: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val clickModifier = if (onClick != null) {
        Modifier
            .pressScale(interaction, PressScale.ROW)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
    } else {
        Modifier
    }
    Column(
        Modifier
            .fillMaxWidth()
            .then(clickModifier)
            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.md),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = FinoraSize.badge),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        ) {
            icon()
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Row(
                Modifier.weight(1f).countTargetAs(FinoraSize.badge),
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                content = trailing,
            )
        }
        if (supporting != null) {
            Text(
                supporting,
                style = MaterialTheme.typography.bodySmall,
                color = if (supportingIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = ShelfContentInset, top = FinoraSpacing.xs),
            )
        }
        below?.invoke()
    }
}

/** The bold value at the end of a [ShelfRow]. */
@Composable
internal fun RowScope.ShelfValue(text: String, muted: Boolean = false, color: Color? = null) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = color ?: if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.End,
        modifier = Modifier.weight(1f, fill = false),
    )
}

/** Start inset of content under a field row's label: the shelf icon plus the icon ↔ label gap. */
internal val ShelfContentInset = FinoraSize.badge + FinoraSpacing.md

/** Neutral round icon for the field rows. */
@Composable
internal fun ShelfIcon(icon: ImageVector) {
    RoundIcon(
        icon,
        MaterialTheme.colorScheme.onSurfaceVariant,
        container = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

/** An account row: name and balance at the end; [supporting] carries the "after saving" line or an error. */
@Composable
internal fun AccountShelfRow(
    label: String,
    account: Account?,
    balance: Money?,
    symbols: DecimalFormatSymbols,
    supporting: String?,
    supportingIsError: Boolean,
    onClick: () -> Unit,
    extraTrailing: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
) {
    ShelfRow(
        icon = { IconBadge(account?.icon, account?.color, ColorPalette.ACCOUNT_DEFAULT) },
        label = label,
        onClick = onClick,
        supporting = supporting,
        supportingIsError = supportingIsError,
        trailing = {
            if (account == null) {
                Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                ShelfValue(account.name)
                if (account.isUnsaved) {
                    NewAccountBadge()
                } else if (balance != null) {
                    Text(
                        "· " + formatMoney(balance, symbols),
                        style = AmountSmallStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            extraTrailing?.invoke()
        },
        below = below,
    )
}

/** "Balance → after saving" or the archived note for an account row, with the red flag for a negative result. */
@Composable
internal fun accountSupporting(archived: Boolean, balance: Money?, balanceAfter: Money?, symbols: DecimalFormatSymbols): Pair<String?, Boolean> = when {
    archived -> stringResource(R.string.account_detail_archived_banner) to false
    balance != null && balanceAfter != null -> stringResource(
        R.string.transaction_form_balance_after,
        formatMoney(balance, symbols),
        formatMoney(balanceAfter, symbols),
    ) to (balanceAfter.amountMinor < 0)
    else -> null to false
}

@Composable
internal fun CategoryShelfRow(
    tree: CategoryTree,
    categoryType: CategoryType,
    selectedCategoryId: Long?,
    /** Editing an operation that had no category: show "Uncategorized" instead of the empty prompt. */
    showUncategorized: Boolean,
    showError: Boolean,
    onClick: () -> Unit,
) {
    val category = selectedCategoryId?.let { tree.category(it) }
    // Resolve composable values unconditionally so the composition shape does not depend on the selection.
    val uncategorizedLabel = stringResource(R.string.picker_uncategorized)
    val categoryName = category?.name ?: if (showUncategorized) uncategorizedLabel else null
    val parentPath = remember(category, tree) {
        generateSequence(category?.parentId?.let { tree.category(it) }) { c -> c.parentId?.let { tree.category(it) } }
            .toList()
            .asReversed()
            .joinToString(" › ") { it.name }
            .ifEmpty { null }
    }
    val errorText = stringResource(R.string.transaction_form_error_category_missing)
    val parentText = parentPath?.let { stringResource(R.string.transaction_form_in_parent, it) }
    ShelfRow(
        icon = { IconBadge(category?.icon, category?.color, ColorPalette.defaultFor(categoryType)) },
        label = stringResource(R.string.transaction_form_category),
        onClick = onClick,
        supporting = if (showError) errorText else parentText,
        supportingIsError = showError,
        trailing = {
            if (categoryName != null) {
                ShelfValue(categoryName)
            } else {
                Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

/**
 * Recent-category shortcuts as round icons under the card, plus "Create category" when the kind has none yet.
 * Renders nothing when there is nothing to offer.
 */
@Composable
internal fun RecentCategoriesRow(
    tree: CategoryTree,
    categoryType: CategoryType,
    selectedCategoryId: Long?,
    recentCategoryIds: List<Long>,
    onSelectRecent: (Long) -> Unit,
    onCreateCategory: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val hasCategoriesOfKind = remember(tree, categoryType) { tree.rootsOf(categoryType).isNotEmpty() }
    val recents = recentCategoryIds.mapNotNull { tree.category(it) }.take(6)
    val offerCreate = !hasCategoriesOfKind && onCreateCategory != null
    if (recents.isEmpty() && !offerCreate) return
    Column(modifier.fillMaxWidth()) {
        if (recents.isNotEmpty()) {
            Text(
                stringResource(R.string.transaction_form_recent),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = FinoraSpacing.xs, bottom = FinoraSpacing.sm),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            recents.forEach { recent ->
                val selected = recent.id == selectedCategoryId
                val interaction = remember { MutableInteractionSource() }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(RecentCategoryWidth)
                        .pressScale(interaction)
                        .clip(FinoraShape.lg)
                        .clickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                            role = Role.Button
                        ) { onSelectRecent(recent.id) }
                        .padding(vertical = FinoraSpacing.sm)
                        .semantics(mergeDescendants = true) { this.selected = selected },
                ) {
                    val ring = if (selected) Modifier.border(FinoraSize.ring, MaterialTheme.colorScheme.primary, CircleShape) else Modifier
                    Box(ring.padding(FinoraSpacing.xs)) {
                        IconBadge(recent.icon, recent.color, ColorPalette.defaultFor(categoryType))
                    }
                    Text(
                        recent.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = FinoraSpacing.xs),
                    )
                }
            }
            if (offerCreate) {
                FilterPill(
                    label = stringResource(R.string.transaction_form_create_category),
                    active = false,
                    onClick = onCreateCategory,
                )
            }
        }
    }
}

@Composable
internal fun DateShelfRow(
    date: LocalDate,
    time: LocalTime,
    isFuture: Boolean,
    onOpenPicker: () -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onTimeChange: (LocalTime) -> Unit,
) {
    val today = LocalDate.now()
    val value = shortDateLabel(date, today) + ", " + time.format(rememberTimeFormatter())
    ShelfRow(
        icon = { ShelfIcon(AppIcons.Calendar) },
        label = stringResource(R.string.transaction_form_date),
        onClick = onOpenPicker,
        supporting = if (isFuture) stringResource(R.string.transaction_form_error_future_date) else null,
        supportingIsError = isFuture,
        trailing = { ShelfValue(value, color = if (isFuture) MaterialTheme.colorScheme.error else null) },
        below = {
            PillFlow(Modifier.padding(start = ShelfContentInset, top = FinoraSpacing.sm)) {
                listOf(
                    today to R.string.transactions_day_today,
                    today.minusDays(1) to R.string.transactions_day_yesterday,
                ).forEach { (day, label) ->
                    FilterPill(
                        label = stringResource(label),
                        active = date == day,
                        onClick = {
                            onDateChange(day)
                            // Picking "today" after a later time was chosen for yesterday must not land in the future.
                            if (day == today && time.isAfter(LocalTime.now())) {
                                onTimeChange(LocalTime.now().withSecond(0).withNano(0))
                            }
                        },
                    )
                }
            }
        },
    )
}

/** The note/description row: an inline text field with its validation lines. */
@Composable
internal fun NoteShelfRow(
    label: String,
    hint: String,
    description: String,
    isTooLong: Boolean,
    onChange: (String) -> Unit,
) {
    FormTextRow(
        icon = { ShelfIcon(AppIcons.Edit) },
        label = label,
        value = description,
        onValueChange = onChange,
        hint = hint,
        singleLine = false,
        maxLines = 3,
        textStyle = MaterialTheme.typography.titleSmall,
        notes = {
            // The counter only appears when the limit is getting close.
            if (isTooLong) {
                Text(
                    stringResource(R.string.transaction_form_error_description_long),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } else if (description.length > TransactionDraftValidator.DESCRIPTION_MAX - 100) {
                Text(
                    "${description.length}/${TransactionDraftValidator.DESCRIPTION_MAX}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagsShelfRow(
    allTags: List<Tag>,
    selectedTagIds: Set<Long>,
    pendingTagNames: List<String>,
    onToggleTag: (Long) -> Unit,
    onAddPendingTag: (String) -> Unit,
    onRemovePendingTag: (String) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val selected = allTags.filter { it.id in selectedTagIds }
    ShelfRow(
        icon = { ShelfIcon(AppIcons.Tag) },
        label = stringResource(R.string.transaction_form_tags),
        onClick = if (editing) null else ({ editing = true }),
        trailing = {
            if (editing) {
                TextAction(stringResource(R.string.transaction_form_tags_done), onClick = { editing = false })
            } else if (selected.isEmpty() && pendingTagNames.isEmpty()) {
                ShelfValue(stringResource(R.string.transaction_form_add_tag), color = MaterialTheme.colorScheme.primary)
            } else {
                Icon(AppIcons.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(IconSize.Small))
            }
        },
        below = {
            if (editing) {
                TagPicker(
                    allTags = allTags,
                    selectedTagIds = selectedTagIds,
                    pendingTagNames = pendingTagNames,
                    onToggleTag = onToggleTag,
                    onAddPendingTag = onAddPendingTag,
                    onRemovePendingTag = onRemovePendingTag,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = FinoraSpacing.sm),
                )
            } else if (selected.isNotEmpty() || pendingTagNames.isNotEmpty()) {
                PillFlow(Modifier.padding(start = ShelfContentInset, top = FinoraSpacing.sm)) {
                    selected.forEach { tag -> TagChip(tag = tag, onRemove = { onToggleTag(tag.id) }) }
                    pendingTagNames.forEach { name ->
                        PendingTagChip(name) { onRemovePendingTag(name) }
                    }
                }
            }
        },
    )
}

/** The "Add another after saving" switch under the details card. */
@Composable
internal fun AddAnotherRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    SwitchRow(stringResource(R.string.editor_add_another), checked, onCheckedChange)
}

// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------

@Composable
internal fun shortDateLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.transactions_day_today)
    today.minusDays(1) -> stringResource(R.string.transactions_day_yesterday)
    else -> date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
}

/** Money with locale digit grouping and the symbol after it ("−1 234.50 $"), matching the amount hero. */
internal fun formatMoney(money: Money, symbols: DecimalFormatSymbols): String {
    val plain = money.toPlainString()
    val negative = plain.startsWith("-")
    val body = AmountKeypad.format(plain.removePrefix("-"), symbols.groupingSeparator, symbols.decimalSeparator)
    return (if (negative) FORM_MINUS else "") + body + " " + money.currency.symbol
}

/**
 * The big amount's text without its sign: the typed number with locale grouping, a space and the symbol
 * ("1 234.50 $"). The number is a prefix, so [AmountKeypad.rawToDisplay] offsets index it directly.
 */
internal fun editorAmountDisplay(amountText: String, currencySymbol: String, symbols: DecimalFormatSymbols): String =
    AmountKeypad.format(amountText, symbols.groupingSeparator, symbols.decimalSeparator) + " " + currencySymbol

/** A quick-add pill's label: the increment, then the symbol ("+10 $"). */
internal fun quickAmountLabel(increment: Int, currencySymbol: String): String = "+$increment $currencySymbol"
