package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.chart.Bar
import com.yehor.finora.designsystem.chart.DonutChart
import com.yehor.finora.designsystem.chart.DonutSlice
import com.yehor.finora.designsystem.chart.SplitBar
import com.yehor.finora.designsystem.chart.TrendBars
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.component.button.ButtonTone
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.AvatarPerson
import com.yehor.finora.designsystem.component.display.BetaBadge
import com.yehor.finora.designsystem.component.display.FinoraPopup
import com.yehor.finora.designsystem.component.display.FinoraSnackbar
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.input.AmountPill
import com.yehor.finora.designsystem.component.input.CalendarMode
import com.yehor.finora.designsystem.component.input.CalendarPicker
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.FinoraTextField
import com.yehor.finora.designsystem.component.input.InlineTextField
import com.yehor.finora.designsystem.component.input.RemovableChip
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.input.SegmentNote
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.input.SmallPill
import com.yehor.finora.designsystem.component.input.TimeWheel
import com.yehor.finora.designsystem.component.input.Wheel
import com.yehor.finora.designsystem.component.input.WheelGroup
import com.yehor.finora.designsystem.component.layout.pageBackground
import com.yehor.finora.designsystem.component.list.DetailRow
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.list.TileIconShape
import com.yehor.finora.designsystem.component.navigation.AddFab
import com.yehor.finora.designsystem.component.navigation.FabMode
import com.yehor.finora.designsystem.component.navigation.FinoraNavBar
import com.yehor.finora.designsystem.component.navigation.SpeedDialItem
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountHeroStyle
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.WordmarkStyle
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.grainyBackground
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.designsystem.theme.onAccent
import com.yehor.finora.domain.model.StyleId
import java.time.LocalDate

/**
 * Gallery of every design-system component, light and dark. Later tasks append their
 * components here; this starts with the color swatches and the type scale.
 */
@Composable
fun ComponentCatalog(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .pageBackground()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        ColorSwatches()
        TypeScale()
        ChartsSection()
        ControlsSection()
        WheelsAndCalendarSection()
        ButtonsSection()
        GrainSection()
        ListSection()
        ListsSection()
        SelectionSection()
        ReorderSection()
        NavigationSection()
        SheetsSection()
        SheetWheelsSection()
        SnackbarSection()
        DisplaySection()
        DialogsSection()
        GuideSection()
        CardsSection()
        FiguresSection()
        ReceiptSection()
        DetailsFormSection()
        StatesSection()
        FormsSection()
        if (hasDots()) OnlyNothingSection()
    }
}

@Composable
private fun Swatch(name: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier
                .size(44.dp)
                .background(color, RoundedCornerShape(12.dp)),
        )
        Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ColorSwatches(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val finance = MaterialTheme.finance
    val roles = listOf(
        "surface" to scheme.surface,
        "container" to scheme.surfaceContainer,
        "primary" to scheme.primary,
        "mint" to scheme.primaryContainer,
        "onMint" to MaterialTheme.onAccent,
        "onSurface" to scheme.onSurface,
        "variant" to scheme.onSurfaceVariant,
        "outline" to scheme.outlineVariant,
        "income" to finance.income,
        "expense" to finance.expense,
        "negative" to finance.negative,
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Colors", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        roles.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (name, color) -> Swatch(name, color) }
            }
        }
    }
}

@Composable
private fun TypeScale(modifier: Modifier = Modifier) {
    val type = MaterialTheme.typography
    val onSurface = MaterialTheme.colorScheme.onSurface
    val styles = listOf(
        "displayLarge" to type.displayLarge,
        "headlineMedium" to type.headlineMedium,
        "titleLarge" to type.titleLarge,
        "titleMedium" to type.titleMedium,
        "bodyLarge" to type.bodyLarge,
        "bodyMedium" to type.bodyMedium,
        "labelLarge" to type.labelLarge,
        "labelSmall" to type.labelSmall,
        "AmountHeroStyle" to AmountHeroStyle,
        "AmountStyle" to AmountStyle,
        "AmountSmallStyle" to AmountSmallStyle,
        "WordmarkStyle" to WordmarkStyle,
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Type scale", style = type.titleMedium, color = onSurface)
        styles.forEach { (name, style) -> Text("$name 1 234,56", style = style, color = onSurface) }
        Overline("Overline 1 234,56")
    }
}

@Composable
private fun ChartsSection(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val finance = MaterialTheme.finance
    val runningNet = listOf(120L, 300L, 180L, -150L, -320L, -40L, 260L, 540L, 480L, 760L)
    val monthlyNet = listOf(420L, 380L, 610L, 240L, 520L, 700L, 450L, 820L, 760L, 910L, 680L, 990L)
    val compare = listOf(80L, 150L, 220L, 90L, 40L, 120L, 200L, 310L, 380L, 420L)
    var selected by remember { mutableStateOf<Int?>(7) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Wave chart", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        ChartCaption("Running net with a negative dip")
        WaveChart(
            values = runningNet,
            zeroLine = true,
            selectedIndex = selected,
            onSelect = { selected = it },
            label = { "Day ${it + 1} · ${runningNet[it]}" },
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp),
        )
        ChartCaption("Monthly net")
        WaveChart(monthlyNet, label = { "" }, modifier = Modifier
            .fillMaxWidth()
            .height(140.dp))
        ChartCaption("Flat")
        WaveChart(listOf(5L, 5L, 5L, 5L), label = { "" }, modifier = Modifier
            .fillMaxWidth()
            .height(80.dp))
        ChartCaption("Compare")
        WaveChart(
            values = runningNet.map { it + 400L },
            compare = compare,
            label = { "" },
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp),
        )
        ChartCaption("Sparkline")
        WaveChart(
            values = runningNet,
            sparkline = true,
            color = finance.expense,
            label = { "" },
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
        )
        Text("Split bar", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        SplitBar(listOf(5f to finance.income, 3f to finance.expense, 2f to scheme.primary))
        Text("Donut chart", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        var donutSelected by remember { mutableStateOf<Int?>(0) }
        DonutChart(
            slices = listOf(
                DonutSlice(520L, finance.expense),
                DonutSlice(310L, scheme.primary),
                DonutSlice(170L, finance.income),
            ),
            description = "Spending by category",
            selectedIndex = donutSelected,
            onSliceClick = { donutSelected = it },
            modifier = Modifier.align(Alignment.CenterHorizontally),
            center = { Text("1 000", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface) },
        )
        Text("Trend bars", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        TrendBars(
            bars = listOf("J", "F", "M", "A", "M", "J", "J", "A").zip(listOf(420L, 380L, 610L, 0L, 520L, 700L, 450L, 820L))
                .map { (label, value) -> Bar(label, value) },
            color = scheme.primary,
            description = "Monthly spending",
            onBarClick = {},
        )
    }
}

@Composable
private fun ChartCaption(text: String) =
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

private val CatalogToday = LocalDate.of(2026, 11, 25)

@Composable
private fun ControlsSection(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    var segment by remember { mutableStateOf(0) }
    var filter by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Controls", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        SegmentedPill(listOf("Expense", "Income", "Transfer"), segment, { segment = it })
        SegmentedPill(listOf("Expense", "Income", "Transfer"), 1, {}, enabled = false)
        SegmentedPill(listOf("Week", "Month", "Year"), -1, {})
        SegmentedPill(listOf("First", "Second"), 1, {}, notes = listOf(null, SegmentNote("by somebody") { BetaBadge("beta") }))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterPill("Account", active = false, onClick = { filter = true })
            FilterPill("Groceries", active = filter, onClick = {}, onClear = { filter = false })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterPill("Food", active = false, onClick = {}, leadingIcon = AppIcons.Search)
            FilterPill("Accounts", active = false, onClick = {}, trailingIcon = AppIcons.Dropdown)
            FilterPill("Amount", active = false, onClick = {}, enabled = false, disabledReason = "Needs one currency")
            FilterPill("Anna", active = filter, onClick = { filter = !filter }, person = AvatarPerson("Anna", MaterialTheme.finance.accent(0xFFDB2777)))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallPill("+10 ₴", onClick = {})
            SmallPill(null, onClick = {}, modifier = Modifier.semantics { contentDescription = "Clear" }, icon = AppIcons.Close)
            AmountPill("60.00 zł", selected = false, onClick = {})
            AmountPill("85.50 zł", selected = true, onClick = {})
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RemovableChip("Debt", onRemove = {}, removeLabel = "Remove")
            RemovableChip("Steam", onRemove = {}, removeLabel = "Remove", color = Color(0xFFC4A0FF))
        }
        SearchField(query, { query = it }, "Search")
        FinoraTextField(query, { query = it }, "Name")
        FinoraTextField(query, { query = it }, "Name", error = "Too long")
        InlineTextField(query, { query = it }, "Hint")
        PrimaryButton("Save", onClick = {})
        PrimaryButton("Disabled", onClick = {}, enabled = false)
        PrimaryButton("Replace data", onClick = {}, tone = ButtonTone.Destructive)
        PrimaryButton("Replace data", onClick = {}, tone = ButtonTone.Destructive, enabled = false)
        Box(
            Modifier
                .fillMaxWidth()
                .background(scheme.primaryContainer, RoundedCornerShape(16.dp))
                .padding(16.dp),
        ) {
            PrimaryButton("Add account", onClick = {}, fillWidth = false, tone = ButtonTone.OnAccent)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoundIconButton(AppIcons.Search, "Search", {})
            RoundIconButton(AppIcons.Sort, "Sort", {})
            RoundIconButton(AppIcons.Next, "Next", {}, enabled = false)
        }
        AmountText("1 234,56", MaterialTheme.typography.displayLarge, scheme.onSurface)
        AmountText("-48.20", MaterialTheme.typography.titleLarge, MaterialTheme.finance.negative)
    }
}

@Composable
internal fun WheelsAndCalendarSection(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    var wheelHour by remember { mutableStateOf(9) }
    var wheelMinute by remember { mutableStateOf(5) }
    var wheelIndex by remember { mutableStateOf(3) }
    var calendarSingle by remember { mutableStateOf<CalendarMode>(CalendarMode.Single(CatalogToday.minusDays(3))) }
    var calendarRange by remember { mutableStateOf<CalendarMode>(CalendarMode.Range(CatalogToday.minusDays(10), CatalogToday.minusDays(4))) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Time wheel", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        TimeWheel(wheelHour, wheelMinute, { h, m -> wheelHour = h; wheelMinute = m })
        Text("Wheel", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        WheelGroup {
            Wheel(listOf("A", "B", "C", "D", "E", "F"), wheelIndex, { wheelIndex = it }, Modifier.weight(1f))
        }
        Text("Calendar (single)", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        CalendarPicker(calendarSingle, { calendarSingle = it }, maxDate = CatalogToday, today = CatalogToday)
        Text("Calendar (range)", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        CalendarPicker(calendarRange, { calendarRange = it }, maxDate = CatalogToday, today = CatalogToday)
    }
}

@Composable
private fun GrainSection(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val gradient = Brush.verticalGradient(listOf(scheme.primary, scheme.background))
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Grain", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(gradient, shape))
                Text("Plain", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .grainyBackground(gradient, shape))
                Text("Grain", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ListSection(modifier: Modifier = Modifier) {
    val finance = MaterialTheme.finance
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionHeader("Today", trailing = { Text("-62,40", style = MaterialTheme.typography.labelMedium, color = finance.expense) })
        GroupedCard {
            ListRow(
                icon = { RoundIcon(AppIcons.Receipt, finance.expense) },
                title = "Groceries",
                subtitle = "Cash · Supermarket",
                trailing = { AmountText("-48,20", MaterialTheme.typography.titleSmall, finance.expense) },
                onClick = {},
            )
            ListRow(
                icon = { RoundIcon(AppIcons.Income, finance.income) },
                title = "Salary",
                subtitle = null,
                trailing = { AmountText("+2 400,00", MaterialTheme.typography.titleSmall, finance.income) },
                onClick = {},
            )
            ListRow(
                icon = {
                    RoundIcon(
                        AppIcons.Account,
                        MaterialTheme.colorScheme.onSurfaceVariant,
                        container = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                },
                title = "Neutral badge",
                subtitle = null,
                trailing = {},
                onClick = {},
            )
            ListRow(
                icon = {
                    RoundIcon(AppIcons.Account, finance.income, shape = TileIconShape)
                },
                title = "Account tile",
                subtitle = null,
                trailing = {},
                onClick = {},
            )
        }
        GroupedCard {
            DetailRow(
                AppIcons.Calendar,
                "Period",
                "31 Jul 2023 – 21 Nov 2026",
                Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            DetailRow(
                AppIcons.Currency,
                "Currencies",
                "EUR, GBP, PLN, UAH, USD, CHF, CZK, JPY: a long value wraps instead of being cut",
                Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun NavigationSection(modifier: Modifier = Modifier) {
    val dial = listOf(
        SpeedDialItem("Transfer", AppIcons.Transfer, {}),
        SpeedDialItem("Income", AppIcons.Add, {}),
        SpeedDialItem("Expense", AppIcons.Remove, {}),
    )
    var selected by remember { mutableStateOf(1) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Navigation", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        FinoraNavBar(catalogTabs(), selected, { selected = it }, Modifier.padding(horizontal = 0.dp))
        Box(Modifier
            .fillMaxWidth()
            .height(80.dp)) {
            AddFab(FabMode.EXTENDED, expanded = false, onToggle = {}, label = "Add", speedDial = dial)
        }
        Box(Modifier
            .fillMaxWidth()
            .height(80.dp)) {
            AddFab(FabMode.COLLAPSED, expanded = false, onToggle = {}, label = "Add", speedDial = dial)
        }
        Box(Modifier
            .fillMaxWidth()
            .height(320.dp)) {
            AddFab(FabMode.COLLAPSED, expanded = true, onToggle = {}, label = "Add", speedDial = dial)
        }
        TopBar("Top bar", onBack = {}) {
            RoundIconButton(AppIcons.Add, "Add", {})
        }
    }
}

@Composable
private fun SnackbarSection(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Snackbar",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        FinoraSnackbar(message = "Filters reset", actionLabel = "Undo", onAction = {})
        FinoraSnackbar(message = "Transaction saved", actionLabel = null, onAction = {})
        FinoraPopup(visible = true, contentKey = null, onDismiss = {}) {
            ListRow(
                icon = { RoundIcon(AppIcons.Merchant, MaterialTheme.colorScheme.primary) },
                title = "Biedronka",
                subtitle = "Add this expense?",
                subtitleColor = MaterialTheme.colorScheme.primary,
                trailing = { RoundIconButton(AppIcons.Close, "Not now", {}, contained = false) },
                onClick = {},
            )
        }
    }
}

/*
 * Android Studio makes a preview without a height as tall as what is in it, up to about 2000dp. So the catalog is shown in
 * parts, each in every look, and a new component never falls off the end. A part that grows past that is divided.
 */

@Preview(name = "Colours and text")
@Composable
internal fun CatalogColorsAndText() = EveryLook {
    ColorSwatches()
    TypeScale()
}

@Preview(name = "Charts")
@Composable
internal fun CatalogCharts() = EveryLook {
    ChartsSection()
}

@Preview(name = "Controls")
@Composable
internal fun CatalogControls() = EveryLook {
    ControlsSection()
}

@Preview(name = "Wheels and calendar")
@Composable
internal fun CatalogWheels() = EveryLook {
    WheelsAndCalendarSection()
}

@Preview(name = "Buttons and grain")
@Composable
internal fun CatalogButtons() = EveryLook {
    ButtonsSection()
    GrainSection()
}

@Preview(name = "Rows")
@Composable
internal fun CatalogRows() = EveryLook {
    ListSection()
}

@Preview(name = "Lists")
@Composable
internal fun CatalogLists() = EveryLook {
    ListsSection()
}

@Preview(name = "Selection")
@Composable
internal fun CatalogSelection() = EveryLook {
    SelectionSection()
}

@Preview(name = "Reorder")
@Composable
internal fun CatalogReorder() = EveryLook {
    ReorderSection()
}

@Preview(name = "Navigation")
@Composable
internal fun CatalogNavigation() = EveryLook {
    NavigationSection()
}

@Preview(name = "Sheets")
@Composable
internal fun CatalogSheets() = EveryLook {
    SheetsSection()
}

@Preview(name = "Sheets with wheels")
@Composable
internal fun CatalogSheetWheels() = EveryLook {
    SheetWheelsSection()
}

@Preview(name = "Snackbar and popup")
@Composable
internal fun CatalogSnackbar() = EveryLook {
    SnackbarSection()
}

@Preview(name = "Display")
@Composable
internal fun CatalogDisplay() = EveryLook {
    DisplaySection()
}

@Preview(name = "Dialogs")
@Composable
internal fun CatalogDialogs() = EveryLook {
    DialogsSection()
}

@Preview(name = "Guide")
@Composable
internal fun CatalogGuide() = EveryLook {
    GuideSection()
}

@Preview(name = "Cards")
@Composable
internal fun CatalogCards() = EveryLook {
    CardsSection()
}

@Preview(name = "Figures")
@Composable
internal fun CatalogFigures() = EveryLook {
    FiguresSection()
}

@Preview(name = "Receipt")
@Composable
internal fun CatalogReceipt() = EveryLook {
    ReceiptSection()
}

@Preview(name = "Fields of the details")
@Composable
internal fun CatalogDetailsForm() = EveryLook {
    DetailsFormSection()
}

@Preview(name = "States")
@Composable
internal fun CatalogStates() = EveryLook {
    StatesSection()
}

@Preview(name = "Forms")
@Composable
internal fun CatalogForms() = EveryLook {
    FormsSection()
}

@Preview(name = "Only in Nothing: the menu")
@Composable
internal fun CatalogNothingMenu() = EveryLook(OnlyNothing) { CatalogCapsule() }

@Preview(name = "Only in Nothing: dots")
@Composable
internal fun CatalogNothingDots() = EveryLook(OnlyNothing) { DotsSection() }

@Preview(name = "Only in Nothing: widgets")
@Composable
internal fun CatalogNothingWidgets() = EveryLook(OnlyNothing) { WidgetsSection() }

private val OnlyNothing = listOf(StyleId.NOTHING)

/** [content] on a page in light and dark of each of the [styles], next to each other. */
@Composable
private fun EveryLook(styles: List<StyleId> = listOf(StyleId.FINORA, StyleId.NOTHING), content: @Composable () -> Unit) {
    Row {
        styles.forEach { style ->
            listOf(false, true).forEach { dark ->
                PreviewTheme(dark, style) {
                    Column(Modifier.width(411.dp).pageBackground().padding(18.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) { content() }
                }
            }
        }
    }
}

// The whole catalog in one look, for `scripts/preview-shots.ps1`: it finds these by name and scrolls through them.

@Suppress("unused")
@Composable
private fun ComponentCatalogLightPreview() = PreviewTheme(dark = false) { ComponentCatalog() }

@Suppress("unused")
@Composable
private fun ComponentCatalogDarkPreview() = PreviewTheme(dark = true) { ComponentCatalog() }

@Suppress("unused")
@Composable
private fun ComponentCatalogNothingLightPreview() = PreviewTheme(dark = false, StyleId.NOTHING) { ComponentCatalog() }

@Suppress("unused")
@Composable
private fun ComponentCatalogNothingDarkPreview() = PreviewTheme(dark = true, StyleId.NOTHING) { ComponentCatalog() }
