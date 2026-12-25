package com.yehor.finora.ui.guide

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.guide.LocalNoraPersonality
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.guide.NoraPersonality

/** The moments at which a personality has something of its own to say. The classic Nora sticks to the explanation. */
internal enum class NoraLine {
    /** What the user hears when choosing her. */
    PICK,
    HELLO,
    ACCOUNT,
    EXPENSE,
    FIRST_EXPENSE,
    CALCULATOR,

    /** Long-pressing a tab. */
    HOLD,
    TRANSFER,
    SPLIT,

    /** A debt was paid back. */
    REPAID,
    RECURRING,

    /** This month against the last one. */
    COMPARE,
    BACKUP,
    LOCK,

    /** The welcome was cut short. */
    LEAVING,
}

/** The remark that goes before the explanation of [step] (from 0) of a chapter, if there is one. */
internal fun lineFor(topic: GuideTopic?, step: Int): NoraLine? = when (topic to step) {
    GuideTopic.ACCOUNTS to 1 -> NoraLine.ACCOUNT
    GuideTopic.EXPENSE to 0 -> NoraLine.EXPENSE
    GuideTopic.TRANSFER to 0 -> NoraLine.TRANSFER
    GuideTopic.DEBTS to 3 -> NoraLine.REPAID
    GuideTopic.SPLIT to 1 -> NoraLine.SPLIT
    GuideTopic.STATISTICS to 3 -> NoraLine.COMPARE
    GuideTopic.RECURRING to 1 -> NoraLine.RECURRING
    GuideTopic.GESTURES to 0 -> NoraLine.HOLD
    GuideTopic.GESTURES to 3 -> NoraLine.CALCULATOR
    GuideTopic.BACKUP to 1 -> NoraLine.BACKUP
    GuideTopic.APP_LOCK to 0 -> NoraLine.LOCK
    else -> null
}

/** [explanation] with the chosen personality's remark for [line] in front of it, on a line of its own. */
@Composable
internal fun withRemark(line: NoraLine?, explanation: String): String =
    line?.textFor(LocalNoraPersonality.current)?.let { stringResource(it) + "\n" + explanation } ?: explanation

@get:StringRes
internal val NoraPersonality.nameRes: Int
    get() = when (this) {
        NoraPersonality.CLASSIC -> R.string.nora_name_classic
        NoraPersonality.TSUNDERE -> R.string.nora_name_tsundere
        NoraPersonality.SHY -> R.string.nora_name_shy
        NoraPersonality.DEREDERE -> R.string.nora_name_deredere
        NoraPersonality.PLAYFUL -> R.string.nora_name_playful
    }

/** Null for the classic Nora. */
@StringRes
internal fun NoraLine.textFor(personality: NoraPersonality): Int? = when (personality) {
    NoraPersonality.CLASSIC -> null
    NoraPersonality.TSUNDERE -> when (this) {
        NoraLine.PICK -> R.string.nora_tsundere_pick
        NoraLine.HELLO -> R.string.nora_tsundere_hello
        NoraLine.ACCOUNT -> R.string.nora_tsundere_account
        NoraLine.EXPENSE -> R.string.nora_tsundere_expense
        NoraLine.FIRST_EXPENSE -> R.string.nora_tsundere_first_expense
        NoraLine.CALCULATOR -> R.string.nora_tsundere_calculator
        NoraLine.HOLD -> R.string.nora_tsundere_hold
        NoraLine.TRANSFER -> R.string.nora_tsundere_transfer
        NoraLine.SPLIT -> R.string.nora_tsundere_split
        NoraLine.REPAID -> R.string.nora_tsundere_repaid
        NoraLine.RECURRING -> R.string.nora_tsundere_recurring
        NoraLine.COMPARE -> R.string.nora_tsundere_compare
        NoraLine.BACKUP -> R.string.nora_tsundere_backup
        NoraLine.LOCK -> R.string.nora_tsundere_lock
        NoraLine.LEAVING -> R.string.nora_tsundere_leaving
    }
    NoraPersonality.SHY -> when (this) {
        NoraLine.PICK -> R.string.nora_shy_pick
        NoraLine.HELLO -> R.string.nora_shy_hello
        NoraLine.ACCOUNT -> R.string.nora_shy_account
        NoraLine.EXPENSE -> R.string.nora_shy_expense
        NoraLine.FIRST_EXPENSE -> R.string.nora_shy_first_expense
        NoraLine.CALCULATOR -> R.string.nora_shy_calculator
        NoraLine.HOLD -> R.string.nora_shy_hold
        NoraLine.TRANSFER -> R.string.nora_shy_transfer
        NoraLine.SPLIT -> R.string.nora_shy_split
        NoraLine.REPAID -> R.string.nora_shy_repaid
        NoraLine.RECURRING -> R.string.nora_shy_recurring
        NoraLine.COMPARE -> R.string.nora_shy_compare
        NoraLine.BACKUP -> R.string.nora_shy_backup
        NoraLine.LOCK -> R.string.nora_shy_lock
        NoraLine.LEAVING -> R.string.nora_shy_leaving
    }
    NoraPersonality.DEREDERE -> when (this) {
        NoraLine.PICK -> R.string.nora_deredere_pick
        NoraLine.HELLO -> R.string.nora_deredere_hello
        NoraLine.ACCOUNT -> R.string.nora_deredere_account
        NoraLine.EXPENSE -> R.string.nora_deredere_expense
        NoraLine.FIRST_EXPENSE -> R.string.nora_deredere_first_expense
        NoraLine.CALCULATOR -> R.string.nora_deredere_calculator
        NoraLine.HOLD -> R.string.nora_deredere_hold
        NoraLine.TRANSFER -> R.string.nora_deredere_transfer
        NoraLine.SPLIT -> R.string.nora_deredere_split
        NoraLine.REPAID -> R.string.nora_deredere_repaid
        NoraLine.RECURRING -> R.string.nora_deredere_recurring
        NoraLine.COMPARE -> R.string.nora_deredere_compare
        NoraLine.BACKUP -> R.string.nora_deredere_backup
        NoraLine.LOCK -> R.string.nora_deredere_lock
        NoraLine.LEAVING -> R.string.nora_deredere_leaving
    }
    NoraPersonality.PLAYFUL -> when (this) {
        NoraLine.PICK -> R.string.nora_playful_pick
        NoraLine.HELLO -> R.string.nora_playful_hello
        NoraLine.ACCOUNT -> R.string.nora_playful_account
        NoraLine.EXPENSE -> R.string.nora_playful_expense
        NoraLine.FIRST_EXPENSE -> R.string.nora_playful_first_expense
        NoraLine.CALCULATOR -> R.string.nora_playful_calculator
        NoraLine.HOLD -> R.string.nora_playful_hold
        NoraLine.TRANSFER -> R.string.nora_playful_transfer
        NoraLine.SPLIT -> R.string.nora_playful_split
        NoraLine.REPAID -> R.string.nora_playful_repaid
        NoraLine.RECURRING -> R.string.nora_playful_recurring
        NoraLine.COMPARE -> R.string.nora_playful_compare
        NoraLine.BACKUP -> R.string.nora_playful_backup
        NoraLine.LOCK -> R.string.nora_playful_lock
        NoraLine.LEAVING -> R.string.nora_playful_leaving
    }
}
