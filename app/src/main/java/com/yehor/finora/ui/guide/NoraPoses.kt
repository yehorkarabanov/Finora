package com.yehor.finora.ui.guide

import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.designsystem.component.guide.NoraPose
import com.yehor.finora.domain.guide.GuideTopic

/** Between a chapter's first step and its last she changes her pose with every step, in this order. */
private val Rotation = listOf(NoraPose.EXPLAIN, NoraPose.PROUD, NoraPose.THINK, NoraPose.PHONE)

/** Nora's pose in [step] (from 0) of a chapter: what the step's [mood] asks for, else the topic's own, else the next one. */
internal fun poseFor(topic: GuideTopic?, step: Int, mood: NoraMood): NoraPose = when {
    mood == NoraMood.HAPPY -> NoraPose.DONE
    mood == NoraMood.WINK -> NoraPose.SECRET
    mood == NoraMood.ATTENTIVE -> NoraPose.EXPLAIN
    step == 0 -> openingPose(topic)
    // Not the pose she has just had.
    else -> (Rotation - openingPose(topic)).let { it[(step - 1) % it.size] }
}

/** How a chapter starts. Null is the welcome's story. */
private fun openingPose(topic: GuideTopic?): NoraPose = when (topic) {
    null, GuideTopic.TOUR, GuideTopic.EVENTS -> NoraPose.SHOW
    GuideTopic.EXPENSE, GuideTopic.GESTURES, GuideTopic.PAYMENTS, GuideTopic.GOOGLE_BACKUP, GuideTopic.DEBT_TRANSFER -> NoraPose.PHONE
    GuideTopic.SPLIT, GuideTopic.SEVERAL_ACCOUNTS -> NoraPose.RECEIPT
    GuideTopic.DEBTS, GuideTopic.CATEGORIES_AND_TAGS, GuideTopic.CURRENCIES, GuideTopic.HISTORY -> NoraPose.THINK
    GuideTopic.BACKUP, GuideTopic.APP_LOCK -> NoraPose.SECRET
    GuideTopic.ACCOUNTS, GuideTopic.RECURRING -> NoraPose.PROUD
    GuideTopic.TRANSFER, GuideTopic.STATISTICS -> NoraPose.EXPLAIN
}
