package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.AddFace
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.Avatar
import com.yehor.finora.designsystem.component.display.AvatarPerson
import com.yehor.finora.designsystem.component.display.AvatarStack
import com.yehor.finora.designsystem.component.display.BannerLinks
import com.yehor.finora.designsystem.component.display.BannerTone
import com.yehor.finora.designsystem.component.display.CountBadge
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.display.EmptyState
import com.yehor.finora.designsystem.component.display.FaceGrid
import com.yehor.finora.designsystem.component.display.FinoraBadge
import com.yehor.finora.designsystem.component.display.FinoraProgress
import com.yehor.finora.designsystem.component.display.InlineMark
import com.yehor.finora.designsystem.component.display.LabeledFigure
import com.yehor.finora.designsystem.component.display.PersonFace
import com.yehor.finora.designsystem.component.display.ProgressSize
import com.yehor.finora.designsystem.component.display.ScrollableText
import com.yehor.finora.designsystem.component.display.StatusBanner
import com.yehor.finora.designsystem.component.display.TintedBadge
import com.yehor.finora.designsystem.component.display.WarningLine
import com.yehor.finora.designsystem.component.menu.MenuAction
import com.yehor.finora.designsystem.component.menu.MoreMenuButton
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.finance

/** Read-only display components: neutral and tinted badges, status banners. */
@Composable
internal fun DisplaySection(modifier: Modifier = Modifier) {
    val finance = MaterialTheme.finance
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Badges", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FinoraBadge("Archived")
            FinoraBadge("Monthly", icon = AppIcons.Recurring)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TintedBadge("57%", finance.income)
            TintedBadge("Expense", finance.expense)
            TintedBadge("Savings", MaterialTheme.colorScheme.primary, icon = AppIcons.Calendar)
        }
        Text("People and counts", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        val people = listOf("Vadym" to finance.income, "Anna" to finance.expense, "Denys" to MaterialTheme.colorScheme.primary, "Max" to finance.negative)
            .map { (name, color) -> AvatarPerson(name, color) }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(people.first())
            AvatarStack(people, surface = MaterialTheme.colorScheme.background)
            AvatarStack(people + people, surface = MaterialTheme.colorScheme.background)
            CountBadge(3)
            CountBadge(128)
        }
        FaceGrid {
            people.forEachIndexed { i, it -> PersonFace(it, {}, value = "60 zł", takesPart = i != 2) }
            AddFace("More", {})
        }
        Text("Scrollable text", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        ScrollableText(List(20) { "Line ${it + 1} of a text too long for the page." }.joinToString("\n"), maxHeight = 100.dp)
        Text("Menu", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        MoreMenuButton(
            listOf(
                MenuAction("Edit", AppIcons.Edit, {}),
                MenuAction("Delete", AppIcons.Delete, {}, destructive = true),
            ),
        )
        Text("Progress and figures", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            FinoraProgress()
            FinoraProgress(size = ProgressSize.Small)
            LabeledFigure("Spent", { AmountText("1 234.50", MaterialTheme.typography.titleMedium, finance.expense) })
        }
        Text("Status banners", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        StatusBanner("This account is archived. It is read-only.", icon = AppIcons.Archive)
        StatusBanner(
            "This account is archived. Restore it to add transactions.",
            action = { BannerLinks { TextAction("Unarchive", onClick = {}) } },
        )
        WarningLine("Denys: 80 zł not recalculated")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Apartment", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            InlineMark(AppIcons.Linked, "Paid from several accounts")
            InlineMark(AppIcons.Recurring, "Recurring")
        }
        StatusBanner("2 schedules need your attention.", tone = BannerTone.Error, icon = AppIcons.Warning)
        StatusBanner(
            "The next date is before the opening balance of the account.",
            tone = BannerTone.Error,
            icon = AppIcons.Warning,
            action = { BannerLinks { TextAction("Move back", onClick = {}) } },
        )
        Text("Empty state", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        EmptyState(
            AppIcons.Tag,
            "No tags yet",
            "Tags help group and analyze transactions across accounts and categories.",
            Modifier.height(280.dp),
            actionLabel = "Add tag",
            onAction = {},
        )
        EmptyState(AppIcons.SearchEmpty, "No transactions found", "Try adjusting or clearing your filters.", Modifier.height(220.dp))
        Text("Empty card", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        EmptyCard("No upcoming schedules")
        EmptyCard("No tags yet", icon = AppIcons.Tag)
        EmptyCard("No tags match \"gro\"", icon = AppIcons.SearchEmpty, actionLabel = "Clear search", onAction = {})
    }
}
