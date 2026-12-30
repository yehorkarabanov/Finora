package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.list.sliceShape
import com.yehor.finora.designsystem.component.sheet.CurrencyRowPicture
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.component.sheet.rememberCurrencyName
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.ui.accounts.AccountRow
import com.yehor.finora.ui.accounts.AccountTrend
import com.yehor.finora.ui.accounts.AccountsPicture
import com.yehor.finora.ui.data.CopyWidgetPicture
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.settings.settingsInWidgets

private const val TOTAL = "total"
private const val DOLLARS = "dollars"
private const val CHOOSE_DOLLARS = "choose-dollars"

/** Steps of the chapter, by what they are about. */
private const val STEP_TOTAL_CURRENCY = 2

/** 1240 € and 500 $ together, at 1.17 $ for a euro: the same money in both currencies. */
private const val TOTAL_IN_EUROS = "1667.35"
private const val TOTAL_IN_DOLLARS = "1950.80"

/** Money in two currencies: exact on its account, approximate in the total. */
internal val CurrenciesChapter = GuideChapter(
    topic = GuideTopic.CURRENCIES,
    title = R.string.guide_currencies_title,
    summary = R.string.guide_currencies_summary,
    icon = { AppIcons.Currency },
    steps = listOf(
        GuideStep(R.string.guide_currencies_1_title, R.string.guide_currencies_1_text, spot = DOLLARS),
        GuideStep(R.string.guide_currencies_2_title, R.string.guide_currencies_2_text, spot = TOTAL, closeUp = TOTAL),
        GuideStep(
            R.string.guide_currencies_3_title,
            R.string.guide_currencies_3_text,
            labels = listOf(R.string.settings_display_currency),
            labelsOnWidgets = listOf(R.string.settings_currency_short),
            beats = listOf(tap(SETTINGS_CURRENCY_ANCHOR), wait(600), tap(CHOOSE_DOLLARS), wait(1_300)),
        ),
    ),
    action = GuideAction.SETTINGS,
    picture = { CurrenciesPicture() },
)

@Composable
private fun GuideScene.CurrenciesPicture() {
    val chosen = if (reached(STEP_TOTAL_CURRENCY, 3)) Usd else Eur
    TwoCurrencies(chosen)
    Over(during(STEP_TOTAL_CURRENCY) && !reached(STEP_TOTAL_CURRENCY, 4)) {
        SettingsWith(chosen) {
            if (settingsInWidgets) {
                CopyWidgetPicture()
                return@SettingsWith
            }
            TitledSection(stringResource(R.string.settings_section_data)) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    NavigationRow(
                        AppIcons.Data,
                        stringResource(R.string.settings_data_title),
                        {},
                        subtitle = stringResource(R.string.settings_data_subtitle),
                    )
                }
            }
        }
    }
    SceneSheet(open = during(STEP_TOTAL_CURRENCY, 1) && !reached(STEP_TOTAL_CURRENCY, 3)) { CurrencyChoice() }
}

/** The Accounts tab with a euro and a dollar account; only the total is in the [display] currency. */
@Composable
private fun GuideScene.TwoCurrencies(display: Currency) {
    val accounts = sampleAccounts()
    TabScreen(
        Tab.ACCOUNTS,
        actions = { AccountsActions() },
    ) {
        Column {
            SampleTotal(
                if (display == Usd) TOTAL_IN_DOLLARS else TOTAL_IN_EUROS,
                counted = 2,
                all = 2,
                approximate = true,
                currency = display,
                // Only the sum, so that the sign in front of it is in the picture when the camera comes closer.
                sum = Modifier.anchor(TOTAL),
            )
            SectionHeader(stringResource(R.string.account_group_accounts))
            val items = listOf(accounts.card.with(CARD_BALANCE), accounts.dollars.with("500"))
            val trends = listOf(AccountTrend(listOf(30, 34, 31, 38, 36, 42), 12_000), AccountTrend(listOf(24, 22, 23, 20, 19, 18), -8_000))
            val mark = { account: Account -> if (account.id == accounts.dollars.id) Modifier.anchor(DOLLARS) else Modifier }
            AccountsPicture(items, trends::get, mark = mark) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    items.forEachIndexed { index, item -> Box(mark(item.account)) { AccountRow(item, trends[index], {}, null) } }
                }
            }
        }
    }
}

/** The currency picker: the current one apart, the others below. */
@Composable
private fun GuideScene.CurrencyChoice() {
    val nameOf = rememberCurrencyName()
    val others = listOf("USD", "GBP", "PLN", "UAH").map { CurrencyRegistry.get(it) }
    Column {
        SheetHeader(stringResource(R.string.settings_display_currency_choose))
        SearchField("", {}, stringResource(R.string.account_form_currency_search), Modifier.padding(vertical = FinoraSpacing.md))
        CurrencyRowPicture(Eur, nameOf(Eur), selected = true, shape = sliceShape(0, 1))
        Column(Modifier.padding(top = FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            others.forEachIndexed { index, currency ->
                Box(if (currency == Usd) Modifier.anchor(CHOOSE_DOLLARS) else Modifier) {
                    CurrencyRowPicture(currency, nameOf(currency), selected = false, shape = sliceShape(index, others.size))
                }
            }
        }
    }
}
