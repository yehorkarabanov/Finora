package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val EventsChapter = GuideChapter(
    topic = GuideTopic.EVENTS,
    title = R.string.guide_events_title,
    summary = R.string.guide_events_summary,
    icon = AppIcons.Calendar,
    steps = listOf(
        GuideStep(R.string.guide_events_1_title, R.string.guide_events_1_text),
        GuideStep(R.string.guide_events_2_title, R.string.guide_events_2_text),
        GuideStep(R.string.guide_events_3_title, R.string.guide_events_3_text),
        GuideStep(R.string.guide_events_4_title, R.string.guide_events_4_text),
        GuideStep(R.string.guide_events_5_title, R.string.guide_events_5_text),
    ),
    picture = {},
)
