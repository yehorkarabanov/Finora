package com.yehor.finora.ui.operations

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.SmallPill
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionDraftValidator
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.PendingTagChip
import com.yehor.finora.ui.common.TagChip
import com.yehor.finora.ui.common.TagPicker
import com.yehor.finora.ui.common.rememberTimeFormatter
import kotlinx.coroutines.delay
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

/** New operations start on the keypad; existing ones open with the details shelf up. */
fun initialStage(isEdit: Boolean): EditorStage = if (isEdit) EditorStage.DETAILS else EditorStage.AMOUNT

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
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        RoundIconButton(AppIcons.More, stringResource(R.string.action_more_options), { menuOpen = true })
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            if (onDuplicate != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.transaction_form_duplicate)) },
                    onClick = {
                        menuOpen = false
                        onDuplicate()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_delete)) },
                onClick = {
                    menuOpen = false
                    onDelete()
                },
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Amount block
// ---------------------------------------------------------------------------

/** Big-amount size that keeps long numbers on one line, capped at [max]. */
private fun amountFontSize(length: Int, max: TextUnit): TextUnit {
    val step = when {
        length <= 8 -> 56.sp
        length <= 11 -> 46.sp
        length <= 14 -> 38.sp
        else -> 30.sp
    }
    return if (step.value > max.value) max else step
}

/**
 * The huge amount: a muted sign, the typed number with its decimals dimmed, then the symbol ("−1 234.50 $").
 * [label] is an optional caption above it (the transfer's "They receive"). With a [caret] (the keypad screen),
 * tapping the number places the keypad's caret at the nearest character boundary and draws it there. While the
 * [calculator] is open, its expression is shown on one line above the amount and carries the caret instead
 * (tap to place, same look); the amount then only shows the live result.
 */
@Composable
internal fun EditorAmount(
    sign: String,
    amountText: String,
    currencySymbol: String,
    symbols: DecimalFormatSymbols,
    isError: Boolean,
    label: String? = null,
    maxFontSize: TextUnit = 56.sp,
    caret: AmountCaret? = null,
    calculator: AmountCalculatorState? = null,
) {
    val formatted = editorAmountDisplay(amountText, currencySymbol, symbols)
    // The space before the symbol does not count towards the size steps.
    val size = amountFontSize(sign.length + formatted.length - 1, maxFontSize)
    val style = MaterialTheme.typography.displayLarge.copy(fontSize = size, lineHeight = size * 1.1f)
    val color = when {
        isError -> MaterialTheme.colorScheme.error
        amountText.isEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (label != null) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val calculating = calculator?.active == true
        if (calculator != null && !calculating) {
            // The expression line keeps its height while the calculator is closed, so opening it never moves the
            // amount or the account pill below it (#96).
            ExpressionLineSpacer()
        }
        if (calculator != null && calculating) {
            val expression = calculator.expression
            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
            Text(
                AmountExpression.format(expression, symbols.groupingSeparator, symbols.decimalSeparator),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                onTextLayout = { layout = it },
                modifier = Modifier
                    .endClipped()
                    .textCaret(
                        shown = calculator.caretShown,
                        displayOffset = AmountExpression.rawToDisplay(
                            expression,
                            calculator.caret,
                            symbols.groupingSeparator
                        ),
                        onTap = {
                            calculator.place(
                                AmountExpression.displayToRaw(
                                    expression,
                                    it,
                                    symbols.groupingSeparator
                                )
                            )
                        },
                    ) { layout },
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            if (sign.isNotEmpty()) Text(sign, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (caret == null || calculating) {
                AmountText(formatted, style = style, color = color, animate = false)
            } else {
                var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
                AmountText(
                    formatted,
                    style = style,
                    color = color,
                    animate = false,
                    onTextLayout = { layout = it },
                    modifier = Modifier.textCaret(
                        shown = caret.shown,
                        displayOffset = AmountKeypad.rawToDisplay(amountText, caret.indexIn(amountText)),
                        onTap = { caret.place(amountText, AmountKeypad.displayToRaw(amountText, it)) },
                    ) { layout },
                )
            }
        }
    }
}

/** One-line content that stays centred while it fits and shows its end (clipping the start) once it does not. */
private fun Modifier.endClipped(): Modifier = this
    .clipToBounds()
    .layout { measurable, constraints ->
        val placeable =
            measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
        val width = placeable.width.coerceAtMost(constraints.maxWidth)
        layout(width, placeable.height) { placeable.place(width - placeable.width, 0) }
    }

/**
 * Tap-to-place and drawing of a keypad caret on one line of text (the amount, or the calculator's expression).
 * [displayOffset] is the caret's offset in the laid-out text; [onTap] gets the display offset nearest to a tap and
 * maps it back to the caller's raw text. The caret is a 2dp primary bar, drawn only while [shown], that blinks
 * (static with reduce motion) and stays solid for a moment after each move.
 */
@Composable
private fun Modifier.textCaret(
    shown: Boolean,
    displayOffset: Int,
    onTap: (Int) -> Unit,
    layout: () -> TextLayoutResult?,
): Modifier {
    val tap by rememberUpdatedState(onTap)
    val reduceMotion = rememberReduceMotion()
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(shown, reduceMotion, displayOffset) {
        visible = true
        if (!shown || reduceMotion) return@LaunchedEffect
        while (true) {
            delay(CaretBlinkMillis)
            visible = !visible
        }
    }
    val color = MaterialTheme.colorScheme.primary
    return this
        .pointerInput(Unit) {
            detectTapGestures { position ->
                val result = layout() ?: return@detectTapGestures
                tap(result.getOffsetForPosition(position))
            }
        }
        .drawWithContent {
            drawContent()
            val result = layout()
            if (!shown || !visible || result == null) return@drawWithContent
            val rect =
                result.getCursorRect(displayOffset.coerceIn(0, result.layoutInput.text.length))
            val width = CaretWidth.toPx()
            drawRect(
                color,
                topLeft = Offset(rect.left - width / 2, rect.top),
                size = Size(width, rect.height)
            )
        }
}

private const val CaretBlinkMillis = 530L
private val CaretWidth = 2.dp

/** The account pill under the amount: icon, name, balance and ⇅; tapping it opens the account picker. */
@Composable
internal fun AccountSelectorPill(
    account: Account?,
    balance: Money?,
    symbols: DecimalFormatSymbols,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = account?.name ?: stringResource(R.string.transaction_form_account)
    val changeAccount = stringResource(R.string.transaction_form_change_account)
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
        modifier = modifier
            .heightIn(min = 48.dp)
            .pressScale(interaction)
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, PillShape)
            .border(hairline(MaterialTheme.finance.isDark), PillShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = changeAccount,
                onClick = onClick,
            )
            .padding(start = FinoraSpacing.sm, end = FinoraSpacing.md, top = FinoraSpacing.sm, bottom = FinoraSpacing.sm),
    ) {
        IconBadge(account?.icon, account?.color, ColorPalette.ACCOUNT_DEFAULT, size = 32)
        Text(
            name,
            style = MaterialTheme.typography.labelLarge,
            color = if (account == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp),
        )
        if (balance != null) {
            Text(formatMoney(balance, symbols), style = AmountStyle.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Icon(AppIcons.SwapVertical, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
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
 * second line (red when [supportingIsError]); [below] holds extra controls under the row.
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
                .heightIn(min = 36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        ) {
            icon()
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Row(
                Modifier.weight(1f),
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
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (muted) FontWeight.Medium else FontWeight.SemiBold,
        color = color ?: if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.End,
        modifier = Modifier.weight(1f, fill = false),
    )
}

private val ShelfIconSize = 34.dp

/** Start inset of content under a field row's label: the shelf icon plus the icon ↔ label gap. */
internal val ShelfContentInset = ShelfIconSize + FinoraSpacing.md

/** Empty stand-in for the calculator's expression line: one `bodyLarge` line tall. */
@Composable
private fun ExpressionLineSpacer() {
    val lineHeight = with(LocalDensity.current) { MaterialTheme.typography.bodyLarge.lineHeight.toDp() }
    Spacer(Modifier.height(lineHeight))
}

/** Neutral 34dp round icon for the field rows. */
@Composable
internal fun ShelfIcon(icon: ImageVector) {
    RoundIcon(
        icon,
        MaterialTheme.colorScheme.onSurfaceVariant,
        size = ShelfIconSize,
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
        icon = { IconBadge(account?.icon, account?.color, ColorPalette.ACCOUNT_DEFAULT, size = 34) },
        label = label,
        onClick = onClick,
        supporting = supporting,
        supportingIsError = supportingIsError,
        trailing = {
            if (account == null) {
                Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                ShelfValue(account.name)
                if (balance != null) {
                    Text(
                        "· " + formatMoney(balance, symbols),
                        style = AmountStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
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
        icon = { IconBadge(category?.icon, category?.color, ColorPalette.defaultFor(categoryType), size = 34) },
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
) {
    val hasCategoriesOfKind = remember(tree, categoryType) { tree.rootsOf(categoryType).isNotEmpty() }
    val recents = recentCategoryIds.mapNotNull { tree.category(it) }.take(6)
    val offerCreate = !hasCategoriesOfKind && onCreateCategory != null
    if (recents.isEmpty() && !offerCreate) return
    Column(Modifier
        .fillMaxWidth()
        .padding(top = FinoraSpacing.md)) {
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
                        .width(68.dp)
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
                    val ring = if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier
                    Box(ring.padding(FinoraSpacing.xs)) {
                        IconBadge(recent.icon, recent.color, ColorPalette.defaultFor(categoryType), size = 40)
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
            Row(Modifier.padding(start = ShelfContentInset), horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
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
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.offset(y = 1.dp)) { ShelfIcon(AppIcons.Edit) }
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            BasicTextField(
                value = description,
                onValueChange = onChange,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = FinoraSpacing.xs),
                decorationBox = { inner ->
                    Box {
                        if (description.isEmpty()) {
                            Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        inner()
                    }
                },
            )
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
        }
    }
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
                FlowRow(
                    Modifier.padding(start = ShelfContentInset),
                    horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
                ) {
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
