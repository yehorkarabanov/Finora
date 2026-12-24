package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val StatisticsChapter = GuideChapter(
    topic = GuideTopic.STATISTICS,
    title = R.string.guide_statistics_title,
    summary = R.string.guide_statistics_summary,
    icon = AppIcons.NavStatistics,
    steps = listOf(
        GuideStep(R.string.guide_statistics_1_title, R.string.guide_statistics_1_text),
        GuideStep(R.string.guide_statistics_2_title, R.string.guide_statistics_2_text),
        GuideStep(R.string.guide_statistics_3_title, R.string.guide_statistics_3_text),
        GuideStep(R.string.guide_statistics_4_title, R.string.guide_statistics_4_text, labels = listOf(R.string.stats_compare)),
    ),
    action = GuideAction.STATISTICS,
    picture = {},
)
