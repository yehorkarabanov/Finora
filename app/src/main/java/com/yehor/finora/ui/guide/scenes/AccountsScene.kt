package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val AccountsChapter = GuideChapter(
    topic = GuideTopic.ACCOUNTS,
    title = R.string.guide_accounts_title,
    summary = R.string.guide_accounts_summary,
    icon = AppIcons.Account,
    steps = listOf(
        GuideStep(R.string.guide_accounts_1_title, R.string.guide_accounts_1_text),
        GuideStep(R.string.guide_accounts_2_title, R.string.guide_accounts_2_text, labels = listOf(R.string.account_form_initial_balance)),
        GuideStep(R.string.guide_accounts_3_title, R.string.guide_accounts_3_text),
        GuideStep(R.string.guide_accounts_4_title, R.string.guide_accounts_4_text),
    ),
    action = GuideAction.ADD_ACCOUNT,
    picture = {},
)
