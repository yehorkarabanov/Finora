package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.BannerTone
import com.yehor.finora.designsystem.component.display.FinoraBadge
import com.yehor.finora.designsystem.component.display.StatusBanner
import com.yehor.finora.designsystem.component.display.TintedBadge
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
        Text("Status banners", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        StatusBanner("This account is archived. It is read-only.", icon = AppIcons.Archive)
        StatusBanner(
            "This account is archived. Restore it to add transactions.",
            action = { TextAction("Unarchive", onClick = {}) },
        )
        StatusBanner("2 schedules need your attention.", tone = BannerTone.Error, icon = AppIcons.Warning)
        StatusBanner(
            "The next date is before the opening balance of the account.",
            tone = BannerTone.Error,
            icon = AppIcons.Warning,
            action = { TextAction("Move back", onClick = {}) },
        )
    }
}
