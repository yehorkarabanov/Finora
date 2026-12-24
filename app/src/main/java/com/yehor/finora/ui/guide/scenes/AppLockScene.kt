package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val AppLockChapter = GuideChapter(
    topic = GuideTopic.APP_LOCK,
    title = R.string.guide_lock_title,
    summary = R.string.guide_lock_summary,
    icon = AppIcons.Lock,
    steps = listOf(
        GuideStep(R.string.guide_lock_1_title, R.string.guide_lock_1_text),
        GuideStep(R.string.guide_lock_2_title, R.string.guide_lock_2_text),
    ),
    action = GuideAction.SETTINGS,
    picture = {},
)
