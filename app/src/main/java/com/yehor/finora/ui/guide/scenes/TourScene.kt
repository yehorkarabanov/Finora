package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.LocalGuideRowMark
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.MoreSheetPicture
import com.yehor.finora.ui.navigation.Tab

private const val GUIDE_ROW = "guideRow"

/** Steps of the chapter: the tabs in their order, then what is behind the three dots. */
private const val STEP_HISTORY = 1
private const val STEP_ACCOUNTS = 2
private const val STEP_STATS = 3
private const val STEP_MORE = 4

/** Once around the app: a tap on every tab, then the three dots. */
internal val TourChapter = GuideChapter(
    topic = GuideTopic.TOUR,
    title = R.string.guide_tour_title,
    summary = R.string.guide_tour_summary,
    icon = AppIcons.NavDashboard,
    steps = listOf(
        GuideStep(R.string.guide_tour_1_title, R.string.guide_tour_1_text, spot = HOME_RESULT_ANCHOR),
        GuideStep(
            R.string.guide_tour_2_title,
            R.string.guide_tour_2_text,
            beats = listOf(tap(tabAnchor(Tab.TRANSACTIONS)), wait(2_600), tap(FAB_ANCHOR), wait(1_200)),
            // Around the search while the reader hears about it, gone before the marker shows the button.
            spot = HISTORY_TOP_ANCHOR,
            spotBeats = 1..1,
        ),
        GuideStep(
            R.string.guide_tour_3_title,
            R.string.guide_tour_3_text,
            beats = listOf(tap(tabAnchor(Tab.ACCOUNTS)), wait(1_500), wait(1_500)),
            spot = ACCOUNTS_DEBTS_ANCHOR,
            spotBeats = 2..Int.MAX_VALUE,
        ),
        GuideStep(
            R.string.guide_tour_4_title,
            R.string.guide_tour_4_text,
            beats = listOf(tap(tabAnchor(Tab.STATISTICS)), wait(1_000), wait(1_500)),
            spot = STATS_TABS_ANCHOR,
            spotBeats = 2..Int.MAX_VALUE,
        ),
        GuideStep(
            R.string.guide_tour_5_title,
            R.string.guide_tour_5_text,
            beats = listOf(tap(tabAnchor(Tab.DASHBOARD)), tap(HOME_MORE_ANCHOR), wait(1_800), wait(1_500)),
            spot = GUIDE_ROW,
            spotBeats = 3..Int.MAX_VALUE,
            mood = NoraMood.WINK,
        ),
    ),
    picture = { TourPicture() },
)

@Composable
private fun GuideScene.TourPicture() {
    val accounts = sampleAccounts()
    val recent = sampleRecent(accounts)
    val tab = when {
        reached(STEP_MORE, 1) -> Tab.DASHBOARD
        reached(STEP_STATS, 1) -> Tab.STATISTICS
        reached(STEP_ACCOUNTS, 1) -> Tab.ACCOUNTS
        reached(STEP_HISTORY, 1) -> Tab.TRANSACTIONS
        else -> Tab.DASHBOARD
    }
    SceneTabs(tab) { shown ->
        when (shown) {
            Tab.DASHBOARD -> HomeTab(recent)
            Tab.TRANSACTIONS -> HistoryTab(
                today = recent,
                yesterday = sampleYesterday(accounts),
                dialOpen = step == STEP_HISTORY && reached(STEP_HISTORY, 3),
            )
            Tab.ACCOUNTS -> AccountsTab(
                own = listOf(accounts.card to "1240", accounts.cash to "60"),
                debts = listOf(accounts.vadym to "50", accounts.anna to "-12"),
                total = "1300",
                complete = true,
            )
            Tab.STATISTICS -> StatisticsTab {
                SamplePeriod(MonthSpending)
                SampleTrend()
                SampleSpendingByCategory(MonthSpending)
            }
        }
    }
    SceneSheet(open = reached(STEP_MORE, 2)) {
        // One column: the sheet of the app sets its own gaps.
        CompositionLocalProvider(LocalGuideRowMark provides Modifier.anchor(GUIDE_ROW)) { Column { MoreSheetPicture() } }
    }
}
