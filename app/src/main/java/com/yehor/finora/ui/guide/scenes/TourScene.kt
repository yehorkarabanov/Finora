package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val TourChapter = GuideChapter(
    topic = GuideTopic.TOUR,
    title = R.string.guide_tour_title,
    summary = R.string.guide_tour_summary,
    icon = AppIcons.NavDashboard,
    steps = listOf(GuideStep(R.string.guide_tour_1_title, R.string.guide_tour_1_text)),
    picture = {},
)
