package com.yehor.finora.ui.operations

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.input.FieldHead
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.FormTextRow
import com.yehor.finora.designsystem.component.input.Shortcut
import com.yehor.finora.designsystem.component.input.ShortcutRow
import com.yehor.finora.designsystem.component.input.SmallPill
import com.yehor.finora.designsystem.component.layout.PillFlow
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.component.list.OnReceipt
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.RowOutcome
import com.yehor.finora.designsystem.component.list.ShelfAside
import com.yehor.finora.designsystem.component.list.ShelfContentInset
import com.yehor.finora.designsystem.component.list.ShelfIcon
import com.yehor.finora.designsystem.component.list.ShelfRow
import com.yehor.finora.designsystem.component.list.ShelfSign
import com.yehor.finora.designsystem.component.list.ShelfValue
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.list.controlSurface
import com.yehor.finora.designsystem.component.menu.MenuAction
import com.yehor.finora.designsystem.component.menu.MoreMenuButton
import com.yehor.finora.designsystem.component.receipt.DetailsField
import com.yehor.finora.designsystem.component.receipt.DetailsKind
import com.yehor.finora.designsystem.component.receipt.FieldButton
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.isUnsaved
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionDraftValidator
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.NewAccountBadge
import com.yehor.finora.ui.common.PendingTagChip
import com.yehor.finora.ui.common.TagChip
import com.yehor.finora.ui.common.TagPicker
import com.yehor.finora.ui.common.categoryTint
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
            .controlSurface(color = MaterialTheme.colorScheme.surfaceContainerLow)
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
                    modifier = Modifier.widthIn(max = Dimens.Editor.PillNameMaxWidth),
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
 * An account row: name and balance at the end, and under them the [error], that the account is archived, or what it has
 * once the operation is saved ([balanceAfter]).
 */
@Composable
internal fun AccountShelfRow(
    label: String,
    account: Account?,
    balance: Money?,
    symbols: DecimalFormatSymbols,
    balanceAfter: Money?,
    onClick: () -> Unit,
    error: String? = null,
    extraTrailing: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
) {
    ShelfRow(
        icon = { IconBadge(account?.icon, account?.color, ColorPalette.ACCOUNT_DEFAULT) },
        label = label,
        onClick = onClick,
        supporting = error ?: if (account?.status == AccountStatus.ARCHIVED) stringResource(R.string.account_detail_archived_banner) else null,
        supportingIsError = error != null,
        outcome = accountOutcome(account, balance, balanceAfter, symbols),
        trailing = {
            if (account == null) {
                ShelfSign()
            } else {
                ShelfValue(account.name)
                if (account.isUnsaved) {
                    NewAccountBadge()
                } else if (balance != null) {
                    ShelfAside(formatMoney(balance, symbols))
                }
            }
            extraTrailing?.invoke()
        },
        below = below,
    )
}

/** What saving does to an [account], when it is known. A debt is no store of money: it has no strip of what is left. */
@Composable
private fun accountOutcome(account: Account?, balance: Money?, after: Money?, symbols: DecimalFormatSymbols): RowOutcome? {
    if (account == null || balance == null || after == null) return null
    val change = after.amountMinor - balance.amountMinor
    val value = formatMoney(after, symbols)
    return RowOutcome(
        line = stringResource(R.string.transaction_form_balance_after, formatMoney(balance, symbols), value),
        label = stringResource(if (change > 0) R.string.details_becomes else R.string.details_left),
        value = value,
        belowZero = after.amountMinor < 0,
        before = balance.amountMinor,
        change = change,
        strip = account.type != AccountType.DEBT,
    )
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
        tint = category?.let { categoryTint(it, categoryType) },
        trailing = {
            if (categoryName != null) {
                ShelfValue(categoryName)
            } else {
                ShelfSign()
            }
        },
    )
}

/**
 * Recent categories as shortcuts under the card, plus "Create category" when the kind has none yet.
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
    ShortcutRow(
        title = stringResource(R.string.transaction_form_recent),
        shortcuts = recents.map { recent ->
            Shortcut(
                label = recent.name,
                glyph = IconCatalog.get(recent.icon),
                tint = categoryTint(recent, categoryType),
                selected = recent.id == selectedCategoryId,
                onClick = { onSelectRecent(recent.id) },
            )
        },
        modifier = modifier,
        more = if (offerCreate) {
            { FilterPill(label = stringResource(R.string.transaction_form_create_category), active = false, onClick = onCreateCategory) }
        } else {
            null
        },
    )
}

/** The picture of what an entry is for, at the head of its receipt. */
@Composable
internal fun CategoryBadge(category: Category?, type: CategoryType) {
    if (category == null) ShelfIcon(AppIcons.Category) else IconBadge(category.icon, category.color, ColorPalette.defaultFor(type))
}

/** What the note of an entry is the head of: its category and when it happened. */
@Composable
internal fun entryHead(category: Category?, type: CategoryType, date: LocalDate, time: LocalTime) =
    FieldHead(dateTimeLabel(date, time)) { CategoryBadge(category, type) }

/** "Today, 9:41 AM". */
@Composable
private fun dateTimeLabel(date: LocalDate, time: LocalTime): String = shortDateLabel(date, LocalDate.now()) + ", " + time.format(rememberTimeFormatter())

/** When it happened. A receipt says it in its head ([entryHead]) and has a pill for another day here. */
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
    val value = dateTimeLabel(date, time)
    ShelfRow(
        icon = { ShelfIcon(AppIcons.Calendar) },
        label = stringResource(R.string.transaction_form_date),
        onClick = onOpenPicker,
        supporting = if (isFuture) stringResource(R.string.transaction_form_error_future_date) else null,
        supportingIsError = isFuture,
        headed = true,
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
                OnReceipt { FilterPill(stringResource(R.string.transactions_day_other), active = date < today.minusDays(1) || date > today, onClick = onOpenPicker) }
            }
        },
    )
}

/** The note/description row: an inline text field with its validation lines, and the [head] of a receipt. */
@Composable
internal fun NoteShelfRow(
    label: String,
    hint: String,
    description: String,
    isTooLong: Boolean,
    onChange: (String) -> Unit,
    head: FieldHead? = null,
) {
    FormTextRow(
        head = head,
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

/** The tags of an entry as a field of the form: a receipt has a button until there is a tag or one is being chosen. */
@Composable
internal fun tagsField(hasTags: Boolean, editing: Boolean, onEditingChange: (Boolean) -> Unit, row: @Composable () -> Unit) = DetailsField(
    DetailsKind.EXTRA,
    button = FieldButton(stringResource(R.string.transaction_form_tags), AppIcons.Tag) { onEditingChange(true) }.takeIf { !hasTags && !editing },
    content = row,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagsShelfRow(
    allTags: List<Tag>,
    selectedTagIds: Set<Long>,
    pendingTagNames: List<String>,
    onToggleTag: (Long) -> Unit,
    onAddPendingTag: (String) -> Unit,
    onRemovePendingTag: (String) -> Unit,
    /** Whether the tags are being chosen, right in the row. */
    editing: Boolean,
    onEditingChange: (Boolean) -> Unit,
) {
    val selected = allTags.filter { it.id in selectedTagIds }
    ShelfRow(
        icon = { ShelfIcon(AppIcons.Tag) },
        label = stringResource(R.string.transaction_form_tags),
        onClick = if (editing) null else ({ onEditingChange(true) }),
        trailing = {
            if (editing) {
                TextAction(stringResource(R.string.transaction_form_tags_done), onClick = { onEditingChange(false) })
            } else if (selected.isEmpty() && pendingTagNames.isEmpty()) {
                ShelfValue(stringResource(R.string.transaction_form_add_tag), color = MaterialTheme.colorScheme.primary)
            } else {
                ShelfSign(AppIcons.Add, MaterialTheme.colorScheme.primary, IconSize.Small)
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
