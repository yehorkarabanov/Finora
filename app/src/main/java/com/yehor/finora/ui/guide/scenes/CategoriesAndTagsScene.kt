package com.yehor.finora.ui.guide.scenes

import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStep

internal val CategoriesAndTagsChapter = GuideChapter(
    topic = GuideTopic.CATEGORIES_AND_TAGS,
    title = R.string.guide_tags_title,
    summary = R.string.guide_tags_summary,
    icon = AppIcons.Category,
    steps = listOf(
        GuideStep(R.string.guide_tags_1_title, R.string.guide_tags_1_text),
        GuideStep(R.string.guide_tags_2_title, R.string.guide_tags_2_text),
        GuideStep(R.string.guide_tags_3_title, R.string.guide_tags_3_text),
        GuideStep(R.string.guide_tags_4_title, R.string.guide_tags_4_text),
    ),
    action = GuideAction.CATEGORIES,
    picture = {},
)
