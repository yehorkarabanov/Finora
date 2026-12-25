package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.list.sliceShape
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.ui.common.CategoryTreePickerContent
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.PickerMode
import com.yehor.finora.ui.guide.stage.Beat
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.operations.DetailsAmountHeader
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.operations.FORM_MINUS
import com.yehor.finora.ui.operations.FilterSheetFooter
import java.time.LocalDate
import java.time.LocalTime

private const val FILTER_ROW = "filter:row"
private const val FILTER_DONE = "filter:done"
private const val RIGHT_CATEGORY = "right category"
private const val SAVE = "save"
private const val MORE = "more"
private const val DUPLICATE = "duplicate"
private const val SAVE_COPY = "save copy"

private const val STEP_FIND = 0
private const val STEP_FIX = 1
private const val STEP_AGAIN = 2

/** Finding an entry, correcting it, and entering it once more. */
internal val HistoryChapter = GuideChapter(
    topic = GuideTopic.HISTORY,
    title = R.string.guide_history_title,
    summary = R.string.guide_history_summary,
    icon = AppIcons.Receipt,
    steps = listOf(
        GuideStep(
            R.string.guide_history_1_title,
            R.string.guide_history_1_text,
            beats = listOf(
                tap(HISTORY_SEARCH_ANCHOR),
                wait(2_200),
                // The cross at the end of the field.
                Beat.Tap(HISTORY_SEARCH_ANCHOR, x = 0.92f),
                tap(HISTORY_CATEGORIES_ANCHOR),
                tap(FILTER_ROW),
                tap(FILTER_DONE),
            ),
        ),
        GuideStep(
            R.string.guide_history_2_title,
            R.string.guide_history_2_text,
            beats = listOf(tap(HISTORY_FIRST_ANCHOR), tap(EXPENSE_CATEGORY_ANCHOR), tap(RIGHT_CATEGORY), tap(SAVE), wait(900)),
        ),
        GuideStep(
            R.string.guide_history_3_title,
            R.string.guide_history_3_text,
            labels = listOf(R.string.transaction_form_duplicate),
            beats = listOf(
                tap(HISTORY_YESTERDAY_ANCHOR),
                tap(MORE),
                tap(DUPLICATE),
                tap(EDITOR_NEXT_ANCHOR),
                tap(SAVE_COPY),
                wait(900),
            ),
        ),
    ),
    action = GuideAction.HISTORY,
    picture = { HistoryPicture() },
)

@Composable
private fun GuideScene.HistoryPicture() {
    val accounts = sampleAccounts()
    FoundEntries(accounts)
    SceneSheet(open = during(STEP_FIND, 4) && !reached(STEP_FIND, 6)) { CategoryFilter() }
    SceneSheet(open = during(STEP_FIX, 1) && !reached(STEP_FIX, 4)) { WrongEntry(accounts) }
    SceneSheet(open = during(STEP_FIX, 2) && !reached(STEP_FIX, 3)) { CategoryChoice() }
    SceneSheet(open = during(STEP_AGAIN, 1) && !reached(STEP_AGAIN, 3)) { EntryWithMenu(accounts) }
    Over(during(STEP_AGAIN, 3) && !reached(STEP_AGAIN, 5)) {
        AmountStage(EditorMode.EXPENSE, COFFEE_PRICE, accounts.card, money("1240"))
    }
    SceneSheet(open = during(STEP_AGAIN, 4) && !reached(STEP_AGAIN, 5), title = stringResource(R.string.editor_details)) {
        Copy(accounts)
    }
}

/** What the coffee costs, yesterday as today. */
private const val COFFEE_PRICE = "3.50"

/** When yesterday's coffee was bought. */
private val CoffeeTime = LocalTime.of(16, 10)

/** When the ticket was bought. */
private val TicketTime = LocalTime.of(8, 50)

/** The History tab, narrowed by what is typed or chosen just as the app does it: the search looks at descriptions only. */
@Composable
private fun GuideScene.FoundEntries(accounts: SampleAccounts) {
    val taxi = sampleCategory("taxi")
    val cafe = sampleCategory("restaurants_cafes")
    val coffee = stringResource(R.string.guide_sample_coffee)
    val ticket = sampleEntry(
        1,
        stringResource(R.string.guide_sample_ticket),
        // Entered with the wrong category; the second step puts it right.
        if (reached(STEP_FIX, 4)) sampleCategory("entertainment") else taxi,
        accounts.card,
        "12",
        TicketTime.hour,
        TicketTime.minute,
    )
    val copy = sampleEntry(9, coffee, cafe, accounts.card, COFFEE_PRICE, PhoneTime.hour, PhoneTime.minute)
    val today = listOfNotNull(
        copy.takeIf { reached(STEP_AGAIN, 5) },
        ticket,
        sampleEntry(2, stringResource(R.string.guide_sample_supermarket), sampleCategory("groceries"), accounts.card, "42", 8, 20),
    )
    val yesterday = listOf(
        sampleEntry(3, coffee, cafe, accounts.card, COFFEE_PRICE, CoffeeTime.hour, CoffeeTime.minute),
        sampleEntry(4, null, taxi, accounts.cash, "11", 13, 20),
        sampleEntry(5, coffee, cafe, accounts.cash, COFFEE_PRICE, 9, 5),
    )
    val query = typed(coffee.substringBefore(' '), started = during(STEP_FIND, 1) && !reached(STEP_FIND, 3))
    val transport = sampleCategory("transport").takeIf { during(STEP_FIND, 5) }
    val matches: (TransactionItem) -> Boolean = { item ->
        (query.isEmpty() || item.description.orEmpty().contains(query, ignoreCase = true)) &&
            // "Taxi" is a part of "Transport".
            (transport == null || item.category == taxi)
    }
    HistoryTab(today.filter(matches), yesterday.filter(matches), query, category = transport?.name)
}

/** The sheet of the categories pill: the ticked ones apply at once. */
@Composable
private fun GuideScene.CategoryFilter() {
    val categories = listOf("food", "housing", "transport", "shopping", "health").map { sampleCategory(it) }
    val ticked = reached(STEP_FIND, 5)
    Column {
        SheetHeader(stringResource(R.string.filter_categories))
        Column(Modifier.padding(vertical = FinoraSpacing.sm), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            categories.forEachIndexed { index, category ->
                val chosen = index == TRANSPORT_INDEX
                Surface(
                    shape = sliceShape(index, categories.size),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = if (chosen) Modifier.anchor(FILTER_ROW) else Modifier,
                ) {
                    SelectableRow(
                        title = category.name,
                        selected = chosen && ticked,
                        onClick = {},
                        controlAtStart = true,
                        icon = { IconBadge(category.icon, category.color, ColorPalette.defaultFor(category.type)) },
                    )
                }
            }
        }
        Box(Modifier.anchor(FILTER_DONE)) { FilterSheetFooter(onReset = {}, resetEnabled = ticked, onDone = {}) }
    }
}

/** Where "Transport" is among the filter's categories. */
private const val TRANSPORT_INDEX = 2

/** The ticket as it opens from the list: its amount on top, everything else below. */
@Composable
private fun GuideScene.WrongEntry(accounts: SampleAccounts) {
    DetailsAmountHeader(FORM_MINUS, "12.00", Eur.symbol, isError = false, onEditAmount = {}, onDuplicate = {}, onDelete = {})
    ExpenseDetailsCard(
        accounts.card,
        "1240",
        if (reached(STEP_FIX, 3)) sampleCategory("entertainment") else sampleCategory("taxi"),
        stringResource(R.string.guide_sample_ticket),
        time = TicketTime,
    )
    PrimaryButton(stringResource(R.string.editor_save_expense), {}, Modifier.anchor(SAVE))
}

/** The sheet of the category row. */
@Composable
private fun GuideScene.CategoryChoice() {
    val categories = listOf("food", "transport", "entertainment", "shopping", "health", "travel").map { sampleCategory(it) }
    Box {
        CategoryTreePickerContent(CategoryTree(categories), CategoryType.EXPENSE, PickerMode.Assign(), onSelect = {}, onCreate = {})
        // The picker's rows cannot be marked: this stands where "Entertainment" is, under the search and two rows.
        Spacer(
            Modifier
                .padding(top = SearchHeight + FinoraSpacing.sm + (FinoraSize.row + FinoraSize.hairline) * 2)
                .fillMaxWidth()
                .height(FinoraSize.row)
                .anchor(RIGHT_CATEGORY),
        )
    }
}

/** Height of a `SearchField`. */
private val SearchHeight = 56.dp

/** Yesterday's coffee, opened, with the menu behind its three dots. */
@Composable
private fun GuideScene.EntryWithMenu(accounts: SampleAccounts) {
    // Above the card that follows: the menu hangs over whatever is below its button.
    Box(Modifier.zIndex(1f)) {
        DetailsAmountHeader(FORM_MINUS, COFFEE_PRICE, Eur.symbol, isError = false, onEditAmount = {}, onDuplicate = {}, onDelete = {})
        Spacer(Modifier.align(Alignment.TopEnd).size(FinoraSize.touch).anchor(MORE))
        Appear(reached(STEP_AGAIN, 2), Modifier.align(Alignment.TopEnd).padding(top = FinoraSize.touch)) { EntryMenu() }
    }
    ExpenseDetailsCard(
        accounts.card,
        "1240",
        sampleCategory("restaurants_cafes"),
        stringResource(R.string.guide_sample_coffee),
        date = LocalDate.now().minusDays(1),
        time = CoffeeTime,
    )
    PrimaryButton(stringResource(R.string.editor_save_expense), {})
}

/** The look of `FinoraMenu`: a real one opens a window of its own, which the drawn phone cannot show. */
@Composable
private fun GuideScene.EntryMenu() {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .width(IntrinsicSize.Max)
            .clip(FinoraShape.lg)
            .background(scheme.surfaceContainerHigh)
            .border(hairline(MaterialTheme.finance.isDark), FinoraShape.lg)
            .padding(vertical = FinoraSpacing.sm),
    ) {
        MenuLine(stringResource(R.string.transaction_form_duplicate), AppIcons.Duplicate, scheme.onSurface, scheme.onSurfaceVariant, Modifier.anchor(DUPLICATE))
        MenuLine(stringResource(R.string.action_delete), AppIcons.Delete, scheme.error, scheme.error)
    }
}

@Composable
private fun MenuLine(label: String, icon: ImageVector, color: Color, iconColor: Color, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = FinoraSize.touch).padding(horizontal = FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(IconSize.Default))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}

/** The new entry: everything as it was, only the date is today's. */
@Composable
private fun GuideScene.Copy(accounts: SampleAccounts) {
    ExpenseDetailsCard(
        accounts.card,
        "1240",
        sampleCategory("restaurants_cafes"),
        stringResource(R.string.guide_sample_coffee),
        after = "1236.50",
    )
    PrimaryButton(stringResource(R.string.editor_save_expense), {}, Modifier.anchor(SAVE_COPY))
}
