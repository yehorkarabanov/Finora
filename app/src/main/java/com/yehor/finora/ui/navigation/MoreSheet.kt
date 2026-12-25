package com.yehor.finora.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.guide.NoraAvatar
import com.yehor.finora.designsystem.component.layout.EqualColumns
import com.yehor.finora.designsystem.component.list.ActionTile
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme

private data class MoreEntry(val icon: ImageVector, val title: Int, val subtitle: Int, val route: FinoraRoute)

private val OrganizeEntries = listOf(
    MoreEntry(AppIcons.Category, R.string.more_categories, R.string.more_categories_subtitle, Categories),
    MoreEntry(AppIcons.Tag, R.string.more_tags, R.string.more_tags_subtitle, Tags),
    MoreEntry(AppIcons.Recurring, R.string.more_recurring, R.string.more_recurring_subtitle, Recurring),
)

private val AppEntries = listOf(
    MoreEntry(AppIcons.Data, R.string.more_data, R.string.more_data_subtitle, Data),
    MoreEntry(AppIcons.Settings, R.string.more_settings, R.string.more_settings_subtitle, Settings),
)

/** Slide-up "More" panel: ORGANIZE tiles and APP rows. [onNavigate] receives the chosen key. */
@Composable
fun MoreSheet(onDismiss: () -> Unit, onNavigate: (FinoraRoute) -> Unit) {
    FinoraSheet(onDismiss = onDismiss) { MoreSheetContent(onNavigate = onNavigate) }
}

/** What the sheet holds; [guideRow] lets the guide mark its own row when it shows this sheet. */
@Composable
internal fun MoreSheetContent(guideRow: Modifier = Modifier, onNavigate: (FinoraRoute) -> Unit) {
    SectionHeader(stringResource(R.string.more_section_organize))
    EqualColumns(FinoraSpacing.md) {
        OrganizeEntries.forEach { entry ->
            ActionTile(
                icon = entry.icon,
                label = stringResource(entry.title),
                onClick = { onNavigate(entry.route) },
            )
        }
    }
    Spacer(Modifier.height(FinoraSpacing.md))
    SectionHeader(stringResource(R.string.more_section_app))
    GroupedCard(Modifier.fillMaxWidth()) {
        ListRow(
            icon = { NoraAvatar() },
            title = stringResource(R.string.guide_title),
            subtitle = stringResource(R.string.guide_more_subtitle),
            trailing = { Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            modifier = guideRow,
            onClick = { onNavigate(Guide) },
            role = Role.Button,
        )
        AppEntries.forEach { entry ->
            NavigationRow(
                icon = entry.icon,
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
private fun MoreSheetLightPreview() {
    PreviewTheme(dark = false) { Column(Modifier.padding(FinoraSpacing.xl)) { MoreSheetContent {} } }
}

@Preview(showBackground = true)
@Composable
private fun MoreSheetDarkPreview() {
    PreviewTheme(dark = true) { Column(Modifier.padding(FinoraSpacing.xl)) { MoreSheetContent {} } }
}
