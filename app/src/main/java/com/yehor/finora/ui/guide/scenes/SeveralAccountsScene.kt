package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val SeveralAccountsChapter = GuideChapter(
    topic = GuideTopic.SEVERAL_ACCOUNTS,
    title = R.string.guide_several_title,
    summary = R.string.guide_several_summary,
    icon = AppIcons.Account,
    steps = listOf(
        GuideStep(R.string.guide_several_1_title, R.string.guide_several_1_text),
        GuideStep(R.string.guide_several_2_title, R.string.guide_several_2_text),
        GuideStep(R.string.guide_several_3_title, R.string.guide_several_3_text),
    ),
    action = GuideAction.ADD_EXPENSE,
    picture = {},
)
