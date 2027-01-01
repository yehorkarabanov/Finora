package com.yehor.finora.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.layout.EqualColumns
import com.yehor.finora.designsystem.component.list.ActionTile
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetSurface
import com.yehor.finora.designsystem.component.widget.ActionSquare
import com.yehor.finora.designsystem.component.widget.HalfPill
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.mark
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.ui.guide.GuideMorePill
import com.yehor.finora.ui.guide.GuideMoreRow

private data class MoreEntry(val icon: @Composable () -> ImageVector, val title: Int, val subtitle: Int, val route: FinoraRoute)

/** The sheet's content as the guide draws it on its phone. */
@Composable
internal fun MoreSheetPicture() = MoreSheetContent(onNavigate = {})

private val OrganizeEntries = listOf(
    MoreEntry({ AppIcons.Category }, R.string.more_categories, R.string.more_categories_subtitle, Categories),
    MoreEntry({ AppIcons.Tag }, R.string.more_tags, R.string.more_tags_subtitle, Tags),
    MoreEntry({ AppIcons.Recurring }, R.string.more_recurring, R.string.more_recurring_subtitle, Recurring),
    MoreEntry({ AppIcons.Event }, R.string.more_events, R.string.more_events_subtitle, Events),
)

private val AppEntries = listOf(
    MoreEntry({ AppIcons.Data }, R.string.more_data, R.string.more_data_subtitle, Data),
    MoreEntry({ AppIcons.Settings }, R.string.more_settings, R.string.more_settings_subtitle, Settings),
)

/**
 * Slide-up "More" panel: ORGANIZE tiles and APP rows, or in a look with widgets squares and pills. [onNavigate] receives the chosen key. [openEvents] counts the
 * events that still have something to split.
 */
@Composable
fun MoreSheet(onDismiss: () -> Unit, onNavigate: (FinoraRoute) -> Unit, openEvents: Int = 0) {
    // With large text the squares stand one under another, higher than the screen.
    FinoraSheet(onDismiss = onDismiss) { Column(Modifier.verticalScroll(rememberScrollState())) { MoreSheetContent(onNavigate, openEvents) } }
}

@Composable
private fun MoreSheetContent(onNavigate: (FinoraRoute) -> Unit, openEvents: Int = 0) =
    if (MaterialTheme.widgets) MoreWidgets(onNavigate, openEvents) else MoreList(onNavigate, openEvents)

/** What has a line to say about itself is a square, one word is a pill; they need no titles over them. */
@Composable
private fun MoreWidgets(onNavigate: (FinoraRoute) -> Unit, openEvents: Int) {
    val square = @Composable { entry: MoreEntry ->
        ActionSquare(
            entry.icon(), stringResource(entry.title), stringResource(entry.subtitle), MaterialTheme.colorScheme.onSurface, { onNavigate(entry.route) },
            mark = { if (entry.route == Events && openEvents > 0) OpenEvents(openEvents) },
        )
    }
    val pill = @Composable { entry: MoreEntry -> HalfPill(entry.icon(), stringResource(entry.title), { onNavigate(entry.route) }) }
    Column(Modifier.padding(bottom = FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(WidgetGap)) {
        OrganizeEntries.chunked(2).forEach { (first, second) -> WidgetRow(start = { square(first) }, end = { square(second) }) }
        AppEntries.let { (first, second) -> WidgetRow(start = { pill(first) }, end = { pill(second) }) }
        GuideMorePill(onClick = { onNavigate(Guide) })
    }
}

/** How many events still have something to split, in dots of the red that asks for attention. */
@Composable
private fun OpenEvents(count: Int) {
    val spoken = pluralStringResource(R.plurals.events_open_count, count, count)
    Box(Modifier.clearAndSetSemantics { contentDescription = spoken }) {
        MainFigure(count.toString(), FigureSize.Step, AmountStyle, MaterialTheme.mark)
    }
}

@Composable
private fun MoreList(onNavigate: (FinoraRoute) -> Unit, openEvents: Int) {
    SectionHeader(stringResource(R.string.more_section_organize))
    EqualColumns(FinoraSpacing.sm) {
        OrganizeEntries.forEach { entry ->
            ActionTile(
                icon = entry.icon(),
                label = stringResource(entry.title),
                onClick = { onNavigate(entry.route) },
                badge = if (entry.route == Events) openEvents else 0,
                badgeDescription = pluralStringResource(R.plurals.events_open_count, openEvents, openEvents),
            )
        }
    }
    Spacer(Modifier.height(FinoraSpacing.lg))
    SectionHeader(stringResource(R.string.more_section_app))
    GroupedCard(Modifier.fillMaxWidth()) {
        GuideMoreRow(onClick = { onNavigate(Guide) })
        AppEntries.forEach { entry ->
            NavigationRow(
                icon = entry.icon(),
                title = stringResource(entry.title),
                subtitle = stringResource(entry.subtitle),
                onClick = { onNavigate(entry.route) },
            )
        }
    }
    Spacer(Modifier.height(FinoraSpacing.lg))
}

@Preview(showBackground = true)
@Composable
internal fun MoreSheetLightPreview() {
    PreviewTheme(dark = false) { SheetSurface { Column(Modifier.padding(FinoraSpacing.xl)) { MoreSheetContent({}, openEvents = 2) } } }
}

@Preview(showBackground = true)
@Composable
private fun MoreSheetDarkPreview() {
    PreviewTheme(dark = true) { SheetSurface { Column(Modifier.padding(FinoraSpacing.xl)) { MoreSheetContent({}, openEvents = 2) } } }
}
