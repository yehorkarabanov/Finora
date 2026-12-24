package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val BackupChapter = GuideChapter(
    topic = GuideTopic.BACKUP,
    title = R.string.guide_backup_title,
    summary = R.string.guide_backup_summary,
    icon = AppIcons.Data,
    steps = listOf(
        GuideStep(R.string.guide_backup_1_title, R.string.guide_backup_1_text),
        GuideStep(R.string.guide_backup_2_title, R.string.guide_backup_2_text, labels = listOf(R.string.data_backup_button)),
        GuideStep(R.string.guide_backup_3_title, R.string.guide_backup_3_text, labels = listOf(R.string.data_restore_button)),
        GuideStep(R.string.guide_backup_4_title, R.string.guide_backup_4_text),
    ),
    action = GuideAction.DATA,
    picture = {},
)
