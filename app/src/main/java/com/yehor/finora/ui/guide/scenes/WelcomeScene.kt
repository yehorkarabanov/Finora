package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val WelcomeChapter = GuideChapter(
    topic = null,
    title = R.string.guide_welcome_title,
    summary = R.string.guide_welcome_title,
    icon = AppIcons.Idea,
    steps = listOf(GuideStep(R.string.guide_welcome_1_title, R.string.guide_welcome_1_text)),
    picture = {},
)
