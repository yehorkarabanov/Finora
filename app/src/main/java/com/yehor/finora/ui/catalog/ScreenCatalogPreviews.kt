package com.yehor.finora.ui.catalog

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yehor.finora.designsystem.component.layout.pageBackground
import com.yehor.finora.designsystem.theme.LocalPreviewDark
import com.yehor.finora.designsystem.theme.LocalPreviewStyle
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.ui.accounts.AccountDetailLightPreview
import com.yehor.finora.ui.accounts.AccountEditEditLightPreview
import com.yehor.finora.ui.accounts.AccountEditNewLightPreview
import com.yehor.finora.ui.accounts.AccountEmptyLightPreview
import com.yehor.finora.ui.accounts.AccountsArchivedLightPreview
import com.yehor.finora.ui.accounts.AccountsDebtsLightPreview
import com.yehor.finora.ui.accounts.AccountsDebtsReorderPreview
import com.yehor.finora.ui.accounts.AccountsEmptyLightPreview
import com.yehor.finora.ui.accounts.AccountsFivePreview
import com.yehor.finora.ui.accounts.AccountsLightPreview
import com.yehor.finora.ui.accounts.AccountsOneLightPreview
import com.yehor.finora.ui.accounts.AccountsReorderLightPreview
import com.yehor.finora.ui.accounts.TotalTypesLightPreview
import com.yehor.finora.ui.analytics.AccountAnalyticsArchivedPreview
import com.yehor.finora.ui.analytics.AccountAnalyticsLargeNegativePreview
import com.yehor.finora.ui.analytics.AccountAnalyticsNormalPreview
import com.yehor.finora.ui.analytics.AccountAnalyticsNothingMovedPreview
import com.yehor.finora.ui.analytics.AccountAnalyticsUnavailablePreview
import com.yehor.finora.ui.analytics.AccountsLightPreview as StatisticsAccountsPreview
import com.yehor.finora.ui.analytics.CategoriesAllDirectPreview
import com.yehor.finora.ui.analytics.CategoriesLevel1Preview
import com.yehor.finora.ui.analytics.CategoriesLevel3Preview
import com.yehor.finora.ui.analytics.CategoriesSplitPreview
import com.yehor.finora.ui.analytics.HomeFullPreview
import com.yehor.finora.ui.analytics.HomeNegativePreview
import com.yehor.finora.ui.analytics.HomeNoAccountsPreview
import com.yehor.finora.ui.analytics.HomeNoDataPreview
import com.yehor.finora.ui.analytics.HomeNoRatePreview
import com.yehor.finora.ui.analytics.HomeNoticesLightPreview
import com.yehor.finora.ui.analytics.HomePositivePreview
import com.yehor.finora.ui.analytics.HomeYearPreview
import com.yehor.finora.ui.analytics.StatisticsCustomPreview
import com.yehor.finora.ui.analytics.StatisticsMonthPreview
import com.yehor.finora.ui.analytics.TagDetailLightPreview
import com.yehor.finora.ui.analytics.TagRankingLightPreview
import com.yehor.finora.ui.categories.CategoriesEmptyPreviewLight
import com.yehor.finora.ui.categories.CategoriesPreviewLight
import com.yehor.finora.ui.categories.CategoriesReorderLightPreview
import com.yehor.finora.ui.categories.DeletePreviewLight
import com.yehor.finora.ui.categories.FormEmptyPreviewLight
import com.yehor.finora.ui.categories.FormPreviewLight
import com.yehor.finora.ui.common.AccountFilterLightPreview
import com.yehor.finora.ui.common.AccountPickerPreviewLight
import com.yehor.finora.ui.common.IconRowPreviewLight
import com.yehor.finora.ui.common.IconSheetPreviewLight
import com.yehor.finora.ui.common.PickerSheetPreviewLight
import com.yehor.finora.ui.common.TagPickerLightPreview
import com.yehor.finora.ui.data.CloudBackupLightPreview
import com.yehor.finora.ui.data.CloudRestoreFailedLightPreview
import com.yehor.finora.ui.data.CsvExportLightPreview
import com.yehor.finora.ui.data.CsvExportPreviewStates
import com.yehor.finora.ui.data.DataContentLightPreview
import com.yehor.finora.ui.data.ExportDetailsLightPreview
import com.yehor.finora.ui.data.RestorePreviewLight
import com.yehor.finora.ui.data.RestoreProgressLight
import com.yehor.finora.ui.data.RestoreRejectedLight
import com.yehor.finora.ui.events.AiStepsLightPreview
import com.yehor.finora.ui.events.EventBalancesLightPreview
import com.yehor.finora.ui.events.EventDetailLightPreview
import com.yehor.finora.ui.events.EventFormLightPreview
import com.yehor.finora.ui.events.EventPurchaseLightPreview
import com.yehor.finora.ui.events.EventSplitLightPreview
import com.yehor.finora.ui.events.EventsLightPreview
import com.yehor.finora.ui.events.NoEventsPreview
import com.yehor.finora.ui.events.OwedSheetLightPreview
import com.yehor.finora.ui.events.PlannedOwedLightPreview
import com.yehor.finora.ui.events.PurchasePartiesLightPreview
import com.yehor.finora.ui.events.UnknownNamesPreview
import com.yehor.finora.ui.guide.GuideHomeCardLightPreview
import com.yehor.finora.ui.guide.GuideLightPreview
import com.yehor.finora.ui.guide.OfferCardLightPreview
import com.yehor.finora.ui.guide.WelcomeLightPreview
import com.yehor.finora.ui.navigation.MoreSheetLightPreview
import com.yehor.finora.ui.operations.BillDetailsLightPreview
import com.yehor.finora.ui.operations.CalculatorPadLightPreview
import com.yehor.finora.ui.operations.ErrorDetailsLightPreview
import com.yehor.finora.ui.operations.EventDetailsLightPreview
import com.yehor.finora.ui.operations.ExpenseDetailsLightPreview
import com.yehor.finora.ui.operations.HeaderExpenseLightPreview
import com.yehor.finora.ui.operations.HeaderTransferLightPreview
import com.yehor.finora.ui.operations.IncomeDetailsLightPreview
import com.yehor.finora.ui.operations.NewExpenseLightPreview
import com.yehor.finora.ui.operations.ShelfOpenLightPreview
import com.yehor.finora.ui.operations.TransactionsEmptyLightPreview
import com.yehor.finora.ui.operations.TransactionsFilteredEmptyLightPreview
import com.yehor.finora.ui.operations.TransactionsListLightPreview
import com.yehor.finora.ui.operations.TransferCrossCurrencyLightPreview
import com.yehor.finora.ui.operations.TransferDetailsLightPreview
import com.yehor.finora.ui.operations.TransferKeypadLightPreview
import com.yehor.finora.ui.payment.PaymentLightPreview
import com.yehor.finora.ui.payments.PaymentPopupLightPreview
import com.yehor.finora.ui.payments.PaymentSuggestionsEmptyPreview
import com.yehor.finora.ui.payments.PaymentSuggestionsLightPreview
import com.yehor.finora.ui.recurring.RecurringEditLightPreview
import com.yehor.finora.ui.recurring.RecurringHeroPreview
import com.yehor.finora.ui.recurring.RecurringListPreview
import com.yehor.finora.ui.security.LockScreenLightPreview
import com.yehor.finora.ui.settings.PaymentSetupLightPreview
import com.yehor.finora.ui.settings.SecuritySectionLightPreview
import com.yehor.finora.ui.settings.SettingsContentLightPreview
import com.yehor.finora.ui.split.SplitEuroLightPreview
import com.yehor.finora.ui.split.SplitLightPreview
import com.yehor.finora.ui.tags.TagSheetLightPreview
import com.yehor.finora.ui.tags.TagsEmptyLightPreview
import com.yehor.finora.ui.tags.TagsListLightPreview

/*
 * Every screen of the app in one file, next to `ComponentCatalog.kt` with the components. A row is one screen on a phone of
 * 360 x 800dp: the first style, then Nothing dark and light. A screen here is the light `@Preview` from its own file.
 *
 * Not here, because each opens a window of its own: the filter sheets of Transactions, the event picker, the sheets of an
 * event's purchase, the dialog that deletes an account and the one about an update.
 */

private class Screen(val name: String, val content: @Composable () -> Unit)

@Preview(name = "Home, all its states", device = "spec:width=1140dp,height=7612dp,dpi=240")
@Composable
internal fun ScreensHome() = Screens(
    Screen("Home full") { HomeFullPreview() },
    Screen("Home positive") { HomePositivePreview() },
    Screen("Home negative") { HomeNegativePreview() },
    Screen("Home year") { HomeYearPreview() },
    Screen("Home no rate") { HomeNoRatePreview() },
    Screen("Home no data") { HomeNoDataPreview() },
    Screen("Home no accounts") { HomeNoAccountsPreview() },
    Screen("Home notices") { HomeNoticesLightPreview() },
    Screen("More sheet") { MoreSheetLightPreview() },
)

@Preview(name = "Accounts", device = "spec:width=1140dp,height=8456dp,dpi=240")
@Composable
internal fun ScreensAccounts() = Screens(
    Screen("Accounts") { AccountsLightPreview() },
    Screen("Accounts one") { AccountsOneLightPreview() },
    Screen("Accounts five") { AccountsFivePreview() },
    Screen("Accounts debts") { AccountsDebtsLightPreview() },
    Screen("Accounts archived") { AccountsArchivedLightPreview() },
    Screen("Accounts reorder") { AccountsReorderLightPreview() },
    Screen("Accounts debts reorder") { AccountsDebtsReorderPreview() },
    Screen("Accounts empty") { AccountsEmptyLightPreview() },
    Screen("Account empty") { AccountEmptyLightPreview() },
    Screen("Total types") { TotalTypesLightPreview() },
)

@Preview(name = "One account", device = "spec:width=1140dp,height=6768dp,dpi=240")
@Composable
internal fun ScreensAccount() = Screens(
    Screen("Account detail") { AccountDetailLightPreview() },
    Screen("Account edit new") { AccountEditNewLightPreview() },
    Screen("Account edit edit") { AccountEditEditLightPreview() },
    Screen("Account analytics normal") { AccountAnalyticsNormalPreview() },
    Screen("Account analytics large negative") { AccountAnalyticsLargeNegativePreview() },
    Screen("Account analytics archived") { AccountAnalyticsArchivedPreview() },
    Screen("Account analytics nothing moved") { AccountAnalyticsNothingMovedPreview() },
    Screen("Account analytics unavailable") { AccountAnalyticsUnavailablePreview() },
)

@Preview(name = "Transactions and the editor", device = "spec:width=1140dp,height=8456dp,dpi=240")
@Composable
internal fun ScreensTransactions() = Screens(
    Screen("Transactions list") { TransactionsListLightPreview() },
    Screen("Transactions empty") { TransactionsEmptyLightPreview() },
    Screen("Transactions filtered empty") { TransactionsFilteredEmptyLightPreview() },
    Screen("New expense") { NewExpenseLightPreview() },
    Screen("Shelf open") { ShelfOpenLightPreview() },
    Screen("Transfer keypad") { TransferKeypadLightPreview() },
    Screen("Transfer cross currency") { TransferCrossCurrencyLightPreview() },
    Screen("Calculator pad") { CalculatorPadLightPreview() },
    Screen("Header expense") { HeaderExpenseLightPreview() },
    Screen("Header transfer") { HeaderTransferLightPreview() },
)

@Preview(name = "Details of a transaction", device = "spec:width=1140dp,height=7612dp,dpi=240")
@Composable
internal fun ScreensDetails() = Screens(
    Screen("Expense details") { ExpenseDetailsLightPreview() },
    Screen("Income details") { IncomeDetailsLightPreview() },
    Screen("Transfer details") { TransferDetailsLightPreview() },
    Screen("Bill details") { BillDetailsLightPreview() },
    Screen("Event details") { EventDetailsLightPreview() },
    Screen("Error details") { ErrorDetailsLightPreview() },
    Screen("Split") { SplitLightPreview() },
    Screen("Split euro") { SplitEuroLightPreview() },
    Screen("Payment") { PaymentLightPreview() },
)

@Preview(name = "Statistics", device = "spec:width=1140dp,height=7612dp,dpi=240")
@Composable
internal fun ScreensStatistics() = Screens(
    Screen("Statistics month") { StatisticsMonthPreview() },
    Screen("Statistics custom") { StatisticsCustomPreview() },
    Screen("Categories level1") { CategoriesLevel1Preview() },
    Screen("Categories level3") { CategoriesLevel3Preview() },
    Screen("Categories split") { CategoriesSplitPreview() },
    Screen("Categories all direct") { CategoriesAllDirectPreview() },
    Screen("Tag ranking") { TagRankingLightPreview() },
    Screen("Tag detail") { TagDetailLightPreview() },
    Screen("Statistics accounts") { StatisticsAccountsPreview() },
)

@Preview(name = "Events", device = "spec:width=1140dp,height=10144dp,dpi=240")
@Composable
internal fun ScreensEvents() = Screens(
    Screen("Events") { EventsLightPreview() },
    Screen("No events") { NoEventsPreview() },
    Screen("Event detail") { EventDetailLightPreview() },
    Screen("Event form") { EventFormLightPreview() },
    Screen("Event purchase") { EventPurchaseLightPreview() },
    Screen("Event split") { EventSplitLightPreview() },
    Screen("Event balances") { EventBalancesLightPreview() },
    Screen("Owed sheet") { OwedSheetLightPreview() },
    Screen("Planned owed") { PlannedOwedLightPreview() },
    Screen("Purchase parties") { PurchasePartiesLightPreview() },
    Screen("Ai steps") { AiStepsLightPreview() },
    Screen("Unknown names") { UnknownNamesPreview() },
)

@Preview(name = "Categories, tags and pickers", device = "spec:width=1140dp,height=7612dp,dpi=240")
@Composable
internal fun ScreensLists() = Screens(
    Screen("Categories") { CategoriesPreviewLight() },
    Screen("Categories empty") { CategoriesEmptyPreviewLight() },
    Screen("Categories reorder") { CategoriesReorderLightPreview() },
    Screen("Delete") { DeletePreviewLight() },
    Screen("Form") { FormPreviewLight() },
    Screen("Form empty") { FormEmptyPreviewLight() },
    Screen("Tags list") { TagsListLightPreview() },
    Screen("Tags empty") { TagsEmptyLightPreview() },
    Screen("Tag sheet") { TagSheetLightPreview() },
)

@Preview(name = "Pickers and recurring", device = "spec:width=1140dp,height=7612dp,dpi=240")
@Composable
internal fun ScreensPickers() = Screens(
    Screen("Account picker") { AccountPickerPreviewLight() },
    Screen("Account filter") { AccountFilterLightPreview() },
    Screen("Picker sheet") { PickerSheetPreviewLight() },
    Screen("Icon row") { IconRowPreviewLight() },
    Screen("Icon sheet") { IconSheetPreviewLight() },
    Screen("Tag picker") { TagPickerLightPreview() },
    Screen("Recurring list") { RecurringListPreview() },
    Screen("Recurring hero") { RecurringHeroPreview() },
    Screen("Recurring edit") { RecurringEditLightPreview() },
)

@Preview(name = "Settings and data", device = "spec:width=1140dp,height=10144dp,dpi=240")
@Composable
internal fun ScreensSettings() = Screens(
    Screen("Settings content") { SettingsContentLightPreview() },
    Screen("Security section") { SecuritySectionLightPreview() },
    Screen("Payment setup") { PaymentSetupLightPreview() },
    Screen("Lock screen") { LockScreenLightPreview() },
    Screen("Data content") { DataContentLightPreview() },
    Screen("Cloud backup") { CloudBackupLightPreview() },
    Screen("Cloud restore failed") { CloudRestoreFailedLightPreview() },
    Screen("Csv export") { CsvExportLightPreview(CsvExportPreviewStates().values.first()) },
    Screen("Export details") { ExportDetailsLightPreview() },
    Screen("Restore") { RestorePreviewLight() },
    Screen("Restore rejected") { RestoreRejectedLight() },
    Screen("Restore progress") { RestoreProgressLight() },
)

@Preview(name = "Guide and suggested payments", device = "spec:width=1140dp,height=5924dp,dpi=240")
@Composable
internal fun ScreensGuide() = Screens(
    Screen("Welcome") { WelcomeLightPreview() },
    Screen("Guide") { GuideLightPreview() },
    Screen("Guide home card") { GuideHomeCardLightPreview() },
    Screen("Offer card") { OfferCardLightPreview() },
    Screen("Payment suggestions") { PaymentSuggestionsLightPreview() },
    Screen("Payment suggestions empty") { PaymentSuggestionsEmptyPreview() },
    Screen("Payment popup") { PaymentPopupLightPreview() },
)

@Composable
private fun Screens(vararg screens: Screen) {
    Column(Modifier.background(CatalogBack).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        screens.forEach { screen ->
            Column {
                Text(screen.name, Modifier.height(36.dp).padding(start = 8.dp, top = 6.dp), color = Color.White, fontSize = 18.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Phone(StyleId.FINORA, dark = true, screen.content)
                    Phone(StyleId.NOTHING, dark = true, screen.content)
                    Phone(StyleId.NOTHING, dark = false, screen.content)
                }
            }
        }
    }
}

/** A preview in the look given here, whatever look it names itself. */
@Composable
private fun Phone(style: StyleId, dark: Boolean, content: @Composable () -> Unit) {
    val screen = LocalConfiguration.current
    val phone = remember(screen) { Configuration(screen).apply { screenWidthDp = 360; screenHeightDp = 800 } }
    CompositionLocalProvider(LocalPreviewStyle provides style, LocalPreviewDark provides dark, LocalConfiguration provides phone) {
        PreviewTheme(dark) {
            Box(Modifier.size(360.dp, 800.dp).clipToBounds()) {
                Box(Modifier.fillMaxSize().pageBackground())
                content()
            }
        }
    }
}

private val CatalogBack = Color.DarkGray
