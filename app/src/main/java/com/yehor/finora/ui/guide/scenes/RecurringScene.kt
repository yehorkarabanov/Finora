package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val RecurringChapter = GuideChapter(
    topic = GuideTopic.RECURRING,
    title = R.string.guide_recurring_title,
    summary = R.string.guide_recurring_summary,
    icon = AppIcons.Recurring,
    steps = listOf(
        GuideStep(R.string.guide_recurring_1_title, R.string.guide_recurring_1_text),
        GuideStep(R.string.guide_recurring_2_title, R.string.guide_recurring_2_text),
        GuideStep(R.string.guide_recurring_3_title, R.string.guide_recurring_3_text),
    ),
    action = GuideAction.RECURRING,
    picture = {},
)
