package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val GesturesChapter = GuideChapter(
    topic = GuideTopic.GESTURES,
    title = R.string.guide_gestures_title,
    summary = R.string.guide_gestures_summary,
    icon = AppIcons.Idea,
    steps = listOf(
        GuideStep(R.string.guide_gestures_1_title, R.string.guide_gestures_1_text),
        GuideStep(R.string.guide_gestures_2_title, R.string.guide_gestures_2_text),
        GuideStep(R.string.guide_gestures_3_title, R.string.guide_gestures_3_text),
        GuideStep(R.string.guide_gestures_4_title, R.string.guide_gestures_4_text),
        GuideStep(R.string.guide_gestures_5_title, R.string.guide_gestures_5_text, labels = listOf(R.string.action_undo)),
        GuideStep(R.string.guide_gestures_6_title, R.string.guide_gestures_6_text),
    ),
    picture = {},
)
