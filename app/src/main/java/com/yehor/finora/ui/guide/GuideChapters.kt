package com.yehor.finora.ui.guide

import androidx.annotation.StringRes
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.Palette
import com.yehor.finora.domain.guide.GuideSection
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.scenes.AccountsChapter
import com.yehor.finora.ui.guide.scenes.AppLockChapter
import com.yehor.finora.ui.guide.scenes.BackupChapter
import com.yehor.finora.ui.guide.scenes.CategoriesAndTagsChapter
import com.yehor.finora.ui.guide.scenes.CurrenciesChapter
import com.yehor.finora.ui.guide.scenes.DebtsChapter
import com.yehor.finora.ui.guide.scenes.EventsChapter
import com.yehor.finora.ui.guide.scenes.ExpenseChapter
import com.yehor.finora.ui.guide.scenes.GesturesChapter
import com.yehor.finora.ui.guide.scenes.GoogleBackupChapter
import com.yehor.finora.ui.guide.scenes.HistoryChapter
import com.yehor.finora.ui.guide.scenes.PaymentsChapter
import com.yehor.finora.ui.guide.scenes.RecurringChapter
import com.yehor.finora.ui.guide.scenes.SeveralAccountsChapter
import com.yehor.finora.ui.guide.scenes.SplitChapter
import com.yehor.finora.ui.guide.scenes.StatisticsChapter
import com.yehor.finora.ui.guide.scenes.TourChapter
import com.yehor.finora.ui.guide.scenes.TransferChapter
import com.yehor.finora.ui.guide.stage.GuideChapter

/** The chapter of a topic, each in its own file under `scenes/`. */
internal val GuideTopic.chapter: GuideChapter
    get() = when (this) {
        GuideTopic.TOUR -> TourChapter
        GuideTopic.ACCOUNTS -> AccountsChapter
        GuideTopic.EXPENSE -> ExpenseChapter
        GuideTopic.TRANSFER -> TransferChapter
        GuideTopic.HISTORY -> HistoryChapter
        GuideTopic.SEVERAL_ACCOUNTS -> SeveralAccountsChapter
        GuideTopic.PAYMENTS -> PaymentsChapter
        GuideTopic.DEBTS -> DebtsChapter
        GuideTopic.SPLIT -> SplitChapter
        GuideTopic.EVENTS -> EventsChapter
        GuideTopic.CATEGORIES_AND_TAGS -> CategoriesAndTagsChapter
        GuideTopic.STATISTICS -> StatisticsChapter
        GuideTopic.RECURRING -> RecurringChapter
        GuideTopic.CURRENCIES -> CurrenciesChapter
        GuideTopic.GESTURES -> GesturesChapter
        GuideTopic.BACKUP -> BackupChapter
        GuideTopic.GOOGLE_BACKUP -> GoogleBackupChapter
        GuideTopic.APP_LOCK -> AppLockChapter
    }

@get:StringRes
internal val GuideSection.titleRes: Int
    get() = when (this) {
        GuideSection.START -> R.string.guide_section_start
        GuideSection.DAILY -> R.string.guide_section_daily
        GuideSection.PEOPLE -> R.string.guide_section_people
        GuideSection.FIGURES -> R.string.guide_section_figures
        GuideSection.SHORTCUTS -> R.string.guide_section_shortcuts
        GuideSection.DATA -> R.string.guide_section_data
    }

/** The colour of a section's topics, one of the colours of categories. A look without coloured icons does not show it. */
internal val GuideSection.color: Long
    get() = when (this) {
        GuideSection.START -> Palette.Tones.azure.stored
        GuideSection.DAILY -> Palette.Tones.green.stored
        GuideSection.PEOPLE -> Palette.Tones.violet.stored
        GuideSection.FIGURES -> Palette.Tones.amber.stored
        GuideSection.SHORTCUTS -> Palette.Tones.pink.stored
        GuideSection.DATA -> Palette.Tones.teal.stored
    }

/** The first of [topics] that was not opened yet; null when all of them were. */
internal fun nextTopic(topics: List<GuideTopic>, opened: Set<GuideTopic>): GuideTopic? = topics.firstOrNull { it !in opened }
