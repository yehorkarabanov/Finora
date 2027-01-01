package com.yehor.finora.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.analytics.AccountPeriodRow
import com.yehor.finora.domain.analytics.BucketPlan
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.DrillRow
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.PeriodCalculator
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.analytics.Share
import com.yehor.finora.domain.analytics.TopSplit
import com.yehor.finora.domain.analytics.TrendPoint
import com.yehor.finora.domain.analytics.delta
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.domain.tag.TagMatchMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset

// Previews of the Statistics content below the trend: categories, tags and accounts.

private object Sample {
    val pln = CurrencyRegistry.get("PLN")
    fun cell(minor: Long, count: Int = 3) = Cell(Estimate(minor, pln, EstimateBasis.NATIVE), count, emptySet(), false, null)

    private fun category(id: Long, name: String, icon: String?, color: Long?, parent: Long?) =
        Category(id, name, icon, color, CategoryType.EXPENSE, parent, 0L)

    val food = category(1, "Food & Dining", "restaurant", 0xFFFF9F6EL, null)
    val transport = category(2, "Transport", "bus", 0xFF78B4FFL, null)
    val subscriptions = category(3, "Subscriptions", "entertainment", 0xFFB18CFFL, null)
    val restaurants = category(10, "Restaurants", "restaurant", null, 1)
    val groceries = category(11, "Groceries", "shopping", null, 1)
    val delivery = category(20, "Delivery", "bus", null, 10)
    val dineIn = category(21, "Dine-in", "restaurant", null, 10)
    val coffee = category(22, "Coffee", "coffee", null, 10)
    val bars = category(23, "Bars", "entertainment", null, 10)
    val desserts = category(24, "Desserts", "gift", null, 10)
    val taxi = category(30, "Taxi", "car", null, 2)
    val categories = listOf(food, transport, subscriptions, restaurants, groceries, delivery, dineIn, coffee, bars, desserts, taxi)

    private fun line(category: Category?, minor: Long, total: Long, children: Boolean = false, direct: Boolean = false) =
        CategoryLine(
            DrillRow(category?.id, category, cell(minor, 4), isDirect = direct, hasChildren = children),
            Share((minor * 1000 / total).toInt()),
            previous = null,
            delta = null,
        )

    private fun report(
        breadcrumb: List<Category>,
        lines: List<CategoryLine>,
        emptyChildren: List<Category> = emptyList(),
    ): CategoryReport {
        val levelMinor = lines.sumOf { it.row.cell.estimate?.amountMinor ?: 0L }
        return CategoryReport(
            total = cell(142_050),
            previousTotal = null,
            totalDelta = null,
            levelTotal = cell(levelMinor, lines.sumOf { it.row.cell.operationCount }),
            breadcrumb = breadcrumb,
            lines = lines,
            split = TopSplit(lines.map { it.row }, null, null),
            emptyChildren = emptyChildren.map { DrillRow(it.id, it, Cell.NONE, isDirect = false, hasChildren = false) },
            allDirect = breadcrumb.isNotEmpty() && lines.isNotEmpty() && lines.all { it.row.isDirect },
            drillShare = if (breadcrumb.isEmpty()) null else Share((levelMinor * 1000 / 142_050).toInt()),
        )
    }

    val level1 = report(
        emptyList(),
        listOf(
            line(food, 81_200, 142_050, children = true),
            line(transport, 31_050, 142_050, children = true),
            line(subscriptions, 18_000, 142_050),
            line(null, 11_800, 142_050),
        ),
    )

    /** Food & Dining › Restaurants, with money booked on Restaurants itself. */
    val level3 = report(
        listOf(food, restaurants),
        listOf(
            line(delivery, 29_000, 47_000),
            line(dineIn, 16_000, 47_000),
            line(restaurants, 2_000, 47_000, direct = true),
        ),
    )

    /** Restaurants with six parts: shades that begin beyond the colour itself. */
    val many = report(
        listOf(food, restaurants),
        listOf(
            line(delivery, 34_000, 94_000),
            line(dineIn, 24_000, 94_000),
            line(coffee, 16_000, 94_000),
            line(bars, 10_000, 94_000),
            line(desserts, 6_000, 94_000),
            line(restaurants, 4_000, 94_000, direct = true),
        ),
    )

    /** Variant B: Food & Dining opened, money split between a subcategory and Food itself, one child empty. */
    val split = report(
        listOf(food),
        listOf(
            line(restaurants, 47_000, 81_200, children = true),
            line(food, 34_200, 81_200, direct = true),
        ),
        emptyChildren = listOf(groceries),
    )

    /** Variant C: Transport opened, everything booked on Transport itself. */
    val allDirect = report(
        listOf(transport),
        listOf(line(transport, 31_050, 31_050, direct = true)),
        emptyChildren = listOf(taxi),
    )

    private fun tag(id: Long, name: String) = Tag(id, name, null, 0L)
    val tags = listOf(tag(1, "trip"), tag(2, "work"), tag(3, "gifts"), tag(4, "kids"))
    val ranking = rankTags(
        tags,
        mapOf(1L to cell(161_000, 31), 2L to cell(70_000, 17), 3L to cell(24_000, 5), 4L to cell(9_600, 8)),
    )

    private fun account(id: Long, name: String, icon: String, color: Long, status: AccountStatus = AccountStatus.ACTIVE) =
        Account(id, name, pln, AccountType.BANK, icon, color, null, status, 0L)

    val accounts = listOf(
        AccountPeriodView(
            account(1, "Revolut", "bank", 0xFFC4A0FFL),
            AccountPeriodRow(1, Money(420_000, pln), Money(161_000, pln), Money(259_000, pln)),
        ),
        AccountPeriodView(
            account(2, "Wallet", "wallet", 0xFFFFA05AL),
            AccountPeriodRow(2, Money(0, pln), Money(70_000, pln), Money(-70_000, pln)),
        ),
    )
    val archived = listOf(
        AccountPeriodView(
            account(3, "Old savings", "savings", 0xFF00E599L, AccountStatus.ARCHIVED),
            AccountPeriodRow(3, Money(0, pln), Money(0, pln), Money(0, pln)),
        ),
    )
}

@Composable
private fun ContentPreview(dark: Boolean, content: @Composable () -> Unit) = PreviewTheme(dark) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = pageMargin),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) { content() }
}

@Composable
private fun CategoriesPreview(dark: Boolean, report: CategoryReport) = ContentPreview(dark) { SampleCategories(report) }

@Composable
internal fun SampleCategories(report: CategoryReport = Sample.level1) {
    CategoryCard(
        report = report,
        measure = Measure.EXPENSE,
        base = TransactionFilter(),
        compare = false,
        categories = Sample.categories,
        onEnter = {},
        onBack = {},
        onOpen = {},
        brief = statsInWidgets,
    )
}

@Preview(showBackground = true, heightDp = 520)
@Composable
internal fun CategoriesLevel1Preview() = CategoriesPreview(dark = false, Sample.level1)

@Preview(showBackground = true, heightDp = 520, backgroundColor = 0xFF121314)
@Composable
private fun CategoriesLevel1DarkPreview() = CategoriesPreview(dark = true, Sample.level1)

@Preview(showBackground = true, heightDp = 520)
@Composable
internal fun CategoriesLevel3Preview() = CategoriesPreview(dark = false, Sample.level3)

@Preview(showBackground = true, heightDp = 520, backgroundColor = 0xFF121314)
@Composable
private fun CategoriesLevel3DarkPreview() = CategoriesPreview(dark = true, Sample.level3)

@Preview(showBackground = true, heightDp = 620)
@Composable
private fun CategoriesManyPreview() = CategoriesPreview(dark = false, Sample.many)

@Preview(showBackground = true, heightDp = 620, backgroundColor = 0xFF121314)
@Composable
private fun CategoriesManyDarkPreview() = CategoriesPreview(dark = true, Sample.many)

@Preview(showBackground = true, heightDp = 520)
@Composable
internal fun CategoriesSplitPreview() = CategoriesPreview(dark = false, Sample.split)

@Preview(showBackground = true, heightDp = 520, backgroundColor = 0xFF121314)
@Composable
private fun CategoriesSplitDarkPreview() = CategoriesPreview(dark = true, Sample.split)

@Preview(showBackground = true, heightDp = 520)
@Composable
internal fun CategoriesAllDirectPreview() = CategoriesPreview(dark = false, Sample.allDirect)

@Preview(showBackground = true, heightDp = 520, backgroundColor = 0xFF121314)
@Composable
private fun CategoriesAllDirectDarkPreview() = CategoriesPreview(dark = true, Sample.allDirect)

@Composable
private fun TagRankingPreview(dark: Boolean) = ContentPreview(dark) {
    TagRankingSection(
        rows = Sample.ranking,
        measure = Measure.EXPENSE,
        measureEnabled = true,
        title = "Tags in November",
        onMeasure = {},
        onOpen = {},
        onCombine = {},
    )
}

@Preview(showBackground = true, heightDp = 520)
@Composable
internal fun TagRankingLightPreview() = TagRankingPreview(dark = false)

@Preview(showBackground = true, heightDp = 520, backgroundColor = 0xFF121314)
@Composable
private fun TagRankingDarkPreview() = TagRankingPreview(dark = true)

@Preview(showBackground = true, heightDp = 640, backgroundColor = 0xFF121314)
@Composable
private fun TagPickingDarkPreview() = ContentPreview(dark = true) {
    TagRankingContent(
        Sample.ranking, setOf(1L, 3L), Measure.EXPENSE, true, "Tags in November", {}, "Tags in\nNovember", {}, {}, {},
    )
}

@Composable
private fun TagDetailPreview(dark: Boolean) {
    val zone = ZoneOffset.UTC
    val today = LocalDate.of(2026, 11, 10)
    val period = PeriodState.preset(PeriodKind.YEAR).resolve(today, zone, DayOfWeek.MONDAY)
    val previous = PeriodCalculator.resolve(PeriodCalculator.previous(period.period), zone, DayOfWeek.MONDAY)
    val (unit, buckets) = BucketPlan.auto(period, zone)
    val points = buckets.mapIndexed { i, b -> TrendPoint(b, Sample.cell(10_000L + (i * 37_919L) % 90_000L)) }
    val figures = Figures(
        income = Sample.cell(90_000),
        expense = Sample.cell(231_000, 48),
        net = Sample.cell(-141_000),
        transferred = Sample.cell(0, 0),
    )
    ContentPreview(dark) {
        TagChips(Sample.tags, setOf(1L, 2L), TagMatchMode.ANY, onToggle = {}, onMode = {})
        if (statsInWidgets) MeasurePill(Measure.entries, Measure.EXPENSE, {}, true, Modifier.fillMaxWidth())
        TagFigures(
            figures = figures,
            measure = Measure.EXPENSE,
            delta = delta(Sample.cell(231_000).estimate, Sample.cell(206_000).estimate),
            state = PeriodState.preset(PeriodKind.YEAR),
            period = period,
            previous = previous,
            today = today,
            onOpen = {},
        )
        OverTimeCard(
            points = points,
            unit = unit,
            measure = Measure.EXPENSE,
            measureEnabled = true,
            today = today,
            onMeasure = {},
            onOpenBucket = {},
        )
        if (statsInWidgets) TagTiles(figures, Measure.EXPENSE, 2) {}
    }
}

@Preview(showBackground = true, heightDp = 640)
@Composable
internal fun TagDetailLightPreview() = TagDetailPreview(dark = false)

@Preview(showBackground = true, heightDp = 760, backgroundColor = 0xFF121314)
@Composable
private fun TagDetailDarkPreview() = TagDetailPreview(dark = true)

@Composable
private fun AccountsPreview(dark: Boolean) = ContentPreview(dark) {
    if (statsInWidgets) {
        AccountsTotalCard(AccountsTotal(Sample.cell(189_000), Sample.cell(420_000), Sample.cell(231_000)), "November")
        AccountPeriodCard(Sample.accounts, onOpen = {}, archived = Sample.archived, title = "By account")
    } else {
        AccountPeriodCard(Sample.accounts, onOpen = {})
        AccountPeriodCard(Sample.archived, onOpen = {}, Modifier.alpha(0.6f))
    }
}

@Preview(showBackground = true, heightDp = 400)
@Composable
internal fun AccountsLightPreview() = AccountsPreview(dark = false)

@Preview(showBackground = true, heightDp = 520, backgroundColor = 0xFF121314)
@Composable
private fun TagRankingRussianDarkPreview() = InRussian { TagRankingPreview(dark = true) }

@Preview(showBackground = true, heightDp = 760, backgroundColor = 0xFF121314)
@Composable
private fun TagDetailRussianDarkPreview() = InRussian { TagDetailPreview(dark = true) }

@Preview(showBackground = true, heightDp = 400, backgroundColor = 0xFF121314)
@Composable
private fun AccountsRussianDarkPreview() = InRussian { AccountsPreview(dark = true) }

@Preview(showBackground = true, heightDp = 400, backgroundColor = 0xFF121314)
@Composable
private fun AccountsLargeSumsDarkPreview() = ContentPreview(dark = true) {
    val rich = Sample.accounts.first().let {
        it.copy(row = AccountPeriodRow(1, Money(12_345_600, Sample.pln), Money(9_876_500, Sample.pln), Money(2_469_100, Sample.pln)))
    }
    AccountPeriodCard(listOf(rich) + Sample.accounts.drop(1), onOpen = {}, archived = Sample.archived)
}

@Preview(showBackground = true, heightDp = 400, backgroundColor = 0xFF121314)
@Composable
private fun AccountsDarkPreview() = AccountsPreview(dark = true)
