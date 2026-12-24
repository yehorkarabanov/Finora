package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val TransferChapter = GuideChapter(
    topic = GuideTopic.TRANSFER,
    title = R.string.guide_transfer_title,
    summary = R.string.guide_transfer_summary,
    icon = AppIcons.Transfer,
    steps = listOf(
        GuideStep(R.string.guide_transfer_1_title, R.string.guide_transfer_1_text),
        GuideStep(R.string.guide_transfer_2_title, R.string.guide_transfer_2_text),
        GuideStep(R.string.guide_transfer_3_title, R.string.guide_transfer_3_text),
        GuideStep(R.string.guide_transfer_4_title, R.string.guide_transfer_4_text, labels = listOf(R.string.editor_different_amount)),
    ),
    action = GuideAction.ADD_TRANSFER,
    picture = {},
)
