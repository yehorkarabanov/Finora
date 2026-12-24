package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val PaymentsChapter = GuideChapter(
    topic = GuideTopic.PAYMENTS,
    title = R.string.guide_payments_title,
    summary = R.string.guide_payments_summary,
    icon = AppIcons.Merchant,
    steps = listOf(
        GuideStep(R.string.guide_payments_1_title, R.string.guide_payments_1_text),
        GuideStep(R.string.guide_payments_2_title, R.string.guide_payments_2_text),
        GuideStep(R.string.guide_payments_3_title, R.string.guide_payments_3_text),
    ),
    action = GuideAction.SETTINGS,
    picture = {},
)
