package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val HistoryChapter = GuideChapter(
    topic = GuideTopic.HISTORY,
    title = R.string.guide_history_title,
    summary = R.string.guide_history_summary,
    icon = AppIcons.Receipt,
    steps = listOf(
        GuideStep(R.string.guide_history_1_title, R.string.guide_history_1_text),
        GuideStep(R.string.guide_history_2_title, R.string.guide_history_2_text),
        GuideStep(R.string.guide_history_3_title, R.string.guide_history_3_text, labels = listOf(R.string.transaction_form_duplicate)),
    ),
    action = GuideAction.HISTORY,
    picture = {},
)
