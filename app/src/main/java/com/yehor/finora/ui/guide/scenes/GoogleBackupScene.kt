package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val GoogleBackupChapter = GuideChapter(
    topic = GuideTopic.GOOGLE_BACKUP,
    title = R.string.guide_google_title,
    summary = R.string.guide_google_summary,
    icon = AppIcons.Update,
    steps = listOf(
        GuideStep(R.string.guide_google_1_title, R.string.guide_google_1_text),
        GuideStep(R.string.guide_google_2_title, R.string.guide_google_2_text),
        GuideStep(R.string.guide_google_3_title, R.string.guide_google_3_text),
    ),
    action = GuideAction.DATA,
    picture = {},
)
