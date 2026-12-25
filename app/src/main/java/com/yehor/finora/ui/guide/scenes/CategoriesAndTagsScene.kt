package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.domain.tag.TagMatchMode
import com.yehor.finora.ui.analytics.Figures
import com.yehor.finora.ui.analytics.StatsTab
import com.yehor.finora.ui.analytics.TagChips
import com.yehor.finora.ui.analytics.TagFigures
import com.yehor.finora.ui.analytics.TagRankItem
import com.yehor.finora.ui.analytics.periodShortName
import com.yehor.finora.ui.analytics.rankTags
import com.yehor.finora.ui.categories.CategoryListRow
import com.yehor.finora.ui.categories.labelRes
import com.yehor.finora.ui.common.PickerRow
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.hold
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.Tab
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

private const val FOOD_MENU = "food:menu"
private const val HOLIDAY = "tag:holiday"
private const val NEW_YEAR = "tag:new-year"
private const val COMBINE = "combine"

/** Steps of the chapter, by what they are about. */
private const val STEP_CATEGORY = 0
private const val STEP_INSIDE = 1
private const val STEP_TAG = 2
private const val STEP_COMBINE = 3

/** What a category is for and what a tag is for. */
internal val CategoriesAndTagsChapter = GuideChapter(
    topic = GuideTopic.CATEGORIES_AND_TAGS,
    title = R.string.guide_tags_title,
    summary = R.string.guide_tags_summary,
    icon = AppIcons.Category,
    steps = listOf(
        GuideStep(
            R.string.guide_tags_1_title,
            R.string.guide_tags_1_text,
            beats = listOf(wait(1_600), tap(tabAnchor(Tab.STATISTICS))),
        ),
        GuideStep(
            R.string.guide_tags_2_title,
            R.string.guide_tags_2_text,
            beats = listOf(tap(spentAnchor(0)), wait(2_600), tap(FOOD_MENU)),
        ),
        GuideStep(
            R.string.guide_tags_3_title,
            R.string.guide_tags_3_text,
            beats = listOf(wait(1_200), wait(1_600), tap(tabAnchor(Tab.STATISTICS)), tap(HOLIDAY)),
        ),
        GuideStep(
            R.string.guide_tags_4_title,
            R.string.guide_tags_4_text,
            beats = listOf(hold(HOLIDAY), tap(NEW_YEAR), wait(500), tap(COMBINE)),
        ),
    ),
    action = GuideAction.CATEGORIES,
    picture = { CategoriesAndTagsPicture() },
)

@Composable
private fun GuideScene.CategoriesAndTagsPicture() {
    val accounts = sampleAccounts()
    Trip(accounts)
    Over(reached(STEP_TAG, 3)) { TagStatistics() }
    Over(!reached(STEP_TAG)) {
        ADay(accounts)
        Over(reached(STEP_CATEGORY, 2)) {
            StatisticsTab { SpentCard(aDaysSpending(), open = aDaysSpending().first().takeIf { reached(STEP_INSIDE, 1) }) }
        }
        Over(reached(STEP_INSIDE, 2)) { CategoryTreeScreen() }
    }
}

// ---- Categories ----

/** Four expenses, each with its own category. [aDaysSpending] is the same day in Stats. */
@Composable
private fun GuideScene.ADay(accounts: SampleAccounts) = HistoryTab(
    today = listOf(
        sampleEntry(1, stringResource(R.string.guide_sample_supermarket), sampleCategory("groceries"), accounts.card, "48.20", hour = 18, minute = 40),
        sampleEntry(2, null, sampleCategory("taxi"), accounts.cash, "14.00", hour = 17, minute = 55),
        sampleEntry(3, null, sampleCategory("clothing"), accounts.card, "45.00", hour = 15, minute = 30),
        sampleEntry(4, null, sampleCategory("restaurants_cafes"), accounts.card, "21.80", hour = 13, minute = 10),
    ),
)

@Composable
private fun aDaysSpending(): List<Spent> = listOf(
    Spent(
        sampleCategory("food"),
        "70.00",
        operations = 2,
        inside = listOf(Spent(sampleCategory("groceries"), "48.20"), Spent(sampleCategory("restaurants_cafes"), "21.80")),
    ),
    Spent(sampleCategory("shopping"), "45.00", inside = listOf(Spent(sampleCategory("clothing"), "45.00"))),
    Spent(sampleCategory("transport"), "14.00", inside = listOf(Spent(sampleCategory("taxi"), "14.00"))),
)

/** The Categories screen with Food open, and the menu of Food that adds another one to it. */
@Composable
private fun GuideScene.CategoryTreeScreen() {
    MoreScreen(
        stringResource(R.string.categories_title),
        actions = {
            RoundIconButton(AppIcons.Reorder, null, {})
            RoundIconButton(AppIcons.Add, null, {})
        },
    ) {
        SegmentedPill(
            options = listOf(CategoryType.EXPENSE, CategoryType.INCOME, CategoryType.TRANSFER).map { stringResource(it.labelRes()) },
            selected = 0,
            onSelect = {},
        )
        Box {
            GroupedCard {
                Box {
                    CategoryRow(sampleCategory("food"), inside = 2, open = true)
                    Spacer(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = FinoraSpacing.md)
                            .size(FinoraSize.touch)
                            .anchor(FOOD_MENU),
                    )
                }
                CategoryRow(sampleCategory("groceries"), level = 1)
                CategoryRow(sampleCategory("restaurants_cafes"), level = 1)
                listOf("housing" to 2, "transport" to 4, "shopping" to 3).forEach { (key, inside) ->
                    FinoraDivider()
                    CategoryRow(sampleCategory(key), inside)
                }
            }
            Box(Modifier.align(Alignment.TopEnd).padding(top = MenuTop, end = FinoraSpacing.md)) {
                Appear(reached(STEP_INSIDE, 3)) { FoodMenu() }
            }
        }
    }
}

/** Where the menu of the first category opens: at its button. */
private val MenuTop = 60.dp

@Composable
private fun CategoryRow(category: Category, inside: Int = 0, open: Boolean = false, level: Int = 0) = CategoryListRow(
    PickerRow(category, level, hasChildren = inside > 0, expanded = open, selectable = true, path = category.name),
    subcategories = inside,
    onToggle = {},
    onAddChild = {},
    onEdit = {},
    onDelete = {},
)

/** The category's menu as `FinoraMenu` shows it; the real one is a window of its own and cannot be on a drawn screen. */
@Composable
private fun FoodMenu() {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .width(MenuWidth)
            .clip(FinoraShape.lg)
            .background(scheme.surfaceContainerHigh)
            .border(hairline(MaterialTheme.finance.isDark), FinoraShape.lg)
            .padding(vertical = FinoraSpacing.sm),
    ) {
        MenuLine(AppIcons.Add, stringResource(R.string.category_add_subcategory))
        MenuLine(AppIcons.Edit, stringResource(R.string.action_edit))
        MenuLine(AppIcons.Delete, stringResource(R.string.action_delete), destructive = true)
    }
}

/** Fits "Add subcategory" beside its icon in both languages. */
private val MenuWidth = 260.dp

@Composable
private fun MenuLine(icon: ImageVector, label: String, destructive: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = FinoraSize.touch).padding(horizontal = FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        Icon(icon, contentDescription = null, tint = if (destructive) scheme.error else scheme.onSurfaceVariant)
        Text(label, style = MaterialTheme.typography.bodyLarge, color = if (destructive) scheme.error else scheme.onSurface, maxLines = 1)
    }
}

// ---- Tags ----

@Composable
private fun holidayTag(): Tag = sampleTag(1, stringResource(R.string.guide_sample_tag_holiday))

@Composable
private fun newYearTag(): Tag = sampleTag(2, stringResource(R.string.guide_sample_event))

/** Flights, dinner and a taxi: three categories, and one tag that arrives on all of them. */
@Composable
private fun GuideScene.Trip(accounts: SampleAccounts) {
    val tags = if (reached(STEP_TAG, 1)) listOf(holidayTag()) else emptyList()
    HistoryTab(
        today = listOf(
            sampleEntry(
                11,
                stringResource(R.string.guide_sample_dinner),
                sampleCategory("restaurants_cafes"),
                accounts.card,
                "54.00",
                hour = 20,
                minute = 15,
                tags = tags,
            ),
            sampleEntry(12, null, sampleCategory("taxi"), accounts.cash, "18.00", hour = 19, minute = 40, tags = tags),
        ),
        yesterday = listOf(
            sampleEntry(13, null, sampleCategory("flights"), accounts.card, "214.00", hour = 11, minute = 5, tags = tags),
        ),
    )
}

/** Stats by tag: the ranking, then what the opened tags come to. */
@Composable
private fun GuideScene.TagStatistics() {
    val holidayOpen = step == STEP_TAG && reached(STEP_TAG, 4)
    val bothOpen = reached(STEP_COMBINE, 4)
    StatisticsTab(StatsTab.TAGS) {
        when {
            holidayOpen -> TagReport(setOf(holidayTag().id), trip())
            bothOpen -> TagReport(setOf(holidayTag().id, newYearTag().id), tripAndNewYear())
            else -> TagRanking()
        }
    }
}

/** [Trip] by category. */
@Composable
private fun trip(): List<Spent> = listOf(
    Spent(sampleCategory("travel"), "214.00"),
    Spent(sampleCategory("food"), "54.00"),
    Spent(sampleCategory("transport"), "18.00"),
)

/** [trip] and the 94.00 of the New Year: a gift and the table. */
@Composable
private fun tripAndNewYear(): List<Spent> = listOf(
    Spent(sampleCategory("travel"), "214.00"),
    Spent(sampleCategory("food"), "87.00", operations = 2),
    Spent(sampleCategory("shopping"), "61.00"),
    Spent(sampleCategory("transport"), "18.00"),
)

/** The tags of the month, the biggest first. Holding one starts picking, the others are then ticked with a tap. */
@Composable
private fun GuideScene.TagRanking() {
    val holiday = holidayTag()
    val home = sampleTag(3, stringResource(R.string.guide_sample_tag_home))
    val newYear = newYearTag()
    val picked = when {
        reached(STEP_COMBINE, 2) -> setOf(holiday.id, newYear.id)
        reached(STEP_COMBINE, 1) -> setOf(holiday.id)
        else -> emptySet()
    }
    val rows = rankTags(
        listOf(holiday, home, newYear),
        mapOf(holiday.id to trip().total(), home.id to sampleCell(14_250, 5), newYear.id to sampleCell(9_400, 2)),
    )
    val today = remember { LocalDate.now() }
    val month = remember(today) { PeriodState.preset(PeriodKind.MONTH).resolve(today, ZoneId.systemDefault(), DayOfWeek.MONDAY) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                // The month has its own line beside the switch, as in the app.
                stringResource(R.string.stats_tags_ranking_title, "\n" + periodShortName(month, today)),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            SegmentedPill(
                options = listOf(stringResource(R.string.stats_measure_spent), stringResource(R.string.stats_measure_earned)),
                selected = 0,
                onSelect = {},
                modifier = Modifier.width(MeasuresWidth),
            )
        }
        GroupedCard(Modifier.fillMaxWidth().padding(top = FinoraSpacing.md)) {
            rows.forEach { row ->
                val anchor = when (row.tag.id) {
                    holiday.id -> Modifier.anchor(HOLIDAY)
                    newYear.id -> Modifier.anchor(NEW_YEAR)
                    else -> Modifier
                }
                Box(anchor) { TagRankItem(row, selected = row.tag.id in picked, onClick = {}, onLongClick = {}) }
            }
        }
        if (picked.isEmpty()) {
            Text(
                stringResource(R.string.stats_tags_ranking_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = FinoraSpacing.md),
            )
        } else {
            Row(
                Modifier.fillMaxWidth().padding(top = FinoraSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
            ) {
                TextAction(stringResource(R.string.action_cancel), {})
                PrimaryButton(stringResource(R.string.stats_tags_combine, picked.size), {}, Modifier.weight(1f).anchor(COMBINE))
            }
        }
    }
}

/** Width of the Spent | Earned switch beside the title. */
private val MeasuresWidth = 184.dp

/** Stats of the [picked] tags: their sum, and the categories it is made of. */
@Composable
private fun GuideScene.TagReport(picked: Set<Long>, lines: List<Spent>) {
    val today = remember { LocalDate.now() }
    val total = lines.total()
    TagChips(listOf(holidayTag(), newYearTag()), picked, TagMatchMode.ANY, {}, {})
    TagFigures(
        Figures(income = sampleCell(0, 0), expense = total, net = sampleCell(-total.minor), transferred = null),
        Measure.EXPENSE,
        delta = null,
        previous = null,
        today = today,
        onOpen = {},
    )
    SpentCard(lines)
}
