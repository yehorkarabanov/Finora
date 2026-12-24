package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val CurrenciesChapter = GuideChapter(
    topic = GuideTopic.CURRENCIES,
    title = R.string.guide_currencies_title,
    summary = R.string.guide_currencies_summary,
    icon = AppIcons.Currency,
    steps = listOf(
        GuideStep(R.string.guide_currencies_1_title, R.string.guide_currencies_1_text),
        GuideStep(R.string.guide_currencies_2_title, R.string.guide_currencies_2_text),
        GuideStep(R.string.guide_currencies_3_title, R.string.guide_currencies_3_text, labels = listOf(R.string.settings_display_currency)),
    ),
    action = GuideAction.SETTINGS,
    picture = {},
)
