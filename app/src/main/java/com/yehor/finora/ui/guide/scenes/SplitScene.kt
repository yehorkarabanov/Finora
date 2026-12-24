package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val SplitChapter = GuideChapter(
    topic = GuideTopic.SPLIT,
    title = R.string.guide_split_title,
    summary = R.string.guide_split_summary,
    icon = AppIcons.People,
    steps = listOf(
        GuideStep(R.string.guide_split_1_title, R.string.guide_split_1_text, labels = listOf(R.string.split_row)),
        GuideStep(R.string.guide_split_2_title, R.string.guide_split_2_text),
        GuideStep(R.string.guide_split_3_title, R.string.guide_split_3_text),
        GuideStep(R.string.guide_split_4_title, R.string.guide_split_4_text),
    ),
    action = GuideAction.ADD_EXPENSE,
    picture = {},
)
