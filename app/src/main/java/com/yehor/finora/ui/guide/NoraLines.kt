package com.yehor.finora.ui.guide

import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.guide.LocalNoraPersonality
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.guide.NoraPersonality

/**
 * The moments outside the chapters at which a personality has something of its own to say. In a chapter she has a remark
 * for every step: [chapterRemarks]. The classic Nora sticks to the explanation everywhere.
 */
internal enum class NoraLine {
    /** What the user hears when choosing her. */
    PICK,
    HELLO,

    /** The welcome was cut short. */
    LEAVING,

    /** The welcome was heard to the end. */
    START,

    /** Every topic was opened. */
    FINISHED,

    /** Home's cards: before the first expense, and after it. */
    EXPENSE,
    FIRST_EXPENSE,
    TIP_DEBTS,
    TIP_GESTURES,

    /** A page is open for the first time: shall she explain it? */
    OFFER,
}

/** What the chosen personality says at this moment; null for the classic Nora. */
@Composable
internal fun NoraLine.remark(): String? = textFor(LocalNoraPersonality.current)?.let { stringResource(it) }

/** The chosen personality's remarks for the steps of a chapter, in order; none for the classic Nora. */
@Composable
internal fun chapterRemarks(topic: GuideTopic?): List<String> =
    LocalNoraPersonality.current.remarksFor(topic)?.let { stringArrayResource(it).asList() }.orEmpty()

/** [explanation] with [remark] in front of it, on a line of its own. */
internal fun withRemark(remark: String?, explanation: String): String =
    if (remark == null) explanation else remark + "\n" + explanation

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
        NoraLine.LEAVING -> R.string.nora_tsundere_leaving
        NoraLine.START -> R.string.nora_tsundere_start
        NoraLine.FINISHED -> R.string.nora_tsundere_finished
        NoraLine.EXPENSE -> R.string.nora_tsundere_expense
        NoraLine.FIRST_EXPENSE -> R.string.nora_tsundere_first_expense
        NoraLine.TIP_DEBTS -> R.string.nora_tsundere_tip_debts
        NoraLine.TIP_GESTURES -> R.string.nora_tsundere_tip_gestures
        NoraLine.OFFER -> R.string.nora_tsundere_offer
    }
    NoraPersonality.SHY -> when (this) {
        NoraLine.PICK -> R.string.nora_shy_pick
        NoraLine.HELLO -> R.string.nora_shy_hello
        NoraLine.LEAVING -> R.string.nora_shy_leaving
        NoraLine.START -> R.string.nora_shy_start
        NoraLine.FINISHED -> R.string.nora_shy_finished
        NoraLine.EXPENSE -> R.string.nora_shy_expense
        NoraLine.FIRST_EXPENSE -> R.string.nora_shy_first_expense
        NoraLine.TIP_DEBTS -> R.string.nora_shy_tip_debts
        NoraLine.TIP_GESTURES -> R.string.nora_shy_tip_gestures
        NoraLine.OFFER -> R.string.nora_shy_offer
    }
    NoraPersonality.DEREDERE -> when (this) {
        NoraLine.PICK -> R.string.nora_deredere_pick
        NoraLine.HELLO -> R.string.nora_deredere_hello
        NoraLine.LEAVING -> R.string.nora_deredere_leaving
        NoraLine.START -> R.string.nora_deredere_start
        NoraLine.FINISHED -> R.string.nora_deredere_finished
        NoraLine.EXPENSE -> R.string.nora_deredere_expense
        NoraLine.FIRST_EXPENSE -> R.string.nora_deredere_first_expense
        NoraLine.TIP_DEBTS -> R.string.nora_deredere_tip_debts
        NoraLine.TIP_GESTURES -> R.string.nora_deredere_tip_gestures
        NoraLine.OFFER -> R.string.nora_deredere_offer
    }
    NoraPersonality.PLAYFUL -> when (this) {
        NoraLine.PICK -> R.string.nora_playful_pick
        NoraLine.HELLO -> R.string.nora_playful_hello
        NoraLine.LEAVING -> R.string.nora_playful_leaving
        NoraLine.START -> R.string.nora_playful_start
        NoraLine.FINISHED -> R.string.nora_playful_finished
        NoraLine.EXPENSE -> R.string.nora_playful_expense
        NoraLine.FIRST_EXPENSE -> R.string.nora_playful_first_expense
        NoraLine.TIP_DEBTS -> R.string.nora_playful_tip_debts
        NoraLine.TIP_GESTURES -> R.string.nora_playful_tip_gestures
        NoraLine.OFFER -> R.string.nora_playful_offer
    }
}

/** One remark for each step of the chapter about [topic], or of the welcome, which has none. Null for the classic Nora. */
@ArrayRes
internal fun NoraPersonality.remarksFor(topic: GuideTopic?): Int? = when (this) {
    NoraPersonality.CLASSIC -> null
    NoraPersonality.TSUNDERE -> when (topic) {
        null -> R.array.nora_tsundere_welcome
        GuideTopic.TOUR -> R.array.nora_tsundere_tour
        GuideTopic.ACCOUNTS -> R.array.nora_tsundere_accounts
        GuideTopic.EXPENSE -> R.array.nora_tsundere_expense
        GuideTopic.TRANSFER -> R.array.nora_tsundere_transfer
        GuideTopic.HISTORY -> R.array.nora_tsundere_history
        GuideTopic.SEVERAL_ACCOUNTS -> R.array.nora_tsundere_several_accounts
        GuideTopic.PAYMENTS -> R.array.nora_tsundere_payments
        GuideTopic.DEBTS -> R.array.nora_tsundere_debts
        GuideTopic.SPLIT -> R.array.nora_tsundere_split
        GuideTopic.EVENTS -> R.array.nora_tsundere_events
        GuideTopic.DEBT_TRANSFER -> R.array.nora_tsundere_debt_transfer
        GuideTopic.CATEGORIES_AND_TAGS -> R.array.nora_tsundere_categories_and_tags
        GuideTopic.STATISTICS -> R.array.nora_tsundere_statistics
        GuideTopic.RECURRING -> R.array.nora_tsundere_recurring
        GuideTopic.CURRENCIES -> R.array.nora_tsundere_currencies
        GuideTopic.GESTURES -> R.array.nora_tsundere_gestures
        GuideTopic.GOOGLE_BACKUP -> R.array.nora_tsundere_google_backup
        GuideTopic.BACKUP -> R.array.nora_tsundere_backup
        GuideTopic.APP_LOCK -> R.array.nora_tsundere_app_lock
    }
    NoraPersonality.SHY -> when (topic) {
        null -> R.array.nora_shy_welcome
        GuideTopic.TOUR -> R.array.nora_shy_tour
        GuideTopic.ACCOUNTS -> R.array.nora_shy_accounts
        GuideTopic.EXPENSE -> R.array.nora_shy_expense
        GuideTopic.TRANSFER -> R.array.nora_shy_transfer
        GuideTopic.HISTORY -> R.array.nora_shy_history
        GuideTopic.SEVERAL_ACCOUNTS -> R.array.nora_shy_several_accounts
        GuideTopic.PAYMENTS -> R.array.nora_shy_payments
        GuideTopic.DEBTS -> R.array.nora_shy_debts
        GuideTopic.SPLIT -> R.array.nora_shy_split
        GuideTopic.EVENTS -> R.array.nora_shy_events
        GuideTopic.DEBT_TRANSFER -> R.array.nora_shy_debt_transfer
        GuideTopic.CATEGORIES_AND_TAGS -> R.array.nora_shy_categories_and_tags
        GuideTopic.STATISTICS -> R.array.nora_shy_statistics
        GuideTopic.RECURRING -> R.array.nora_shy_recurring
        GuideTopic.CURRENCIES -> R.array.nora_shy_currencies
        GuideTopic.GESTURES -> R.array.nora_shy_gestures
        GuideTopic.GOOGLE_BACKUP -> R.array.nora_shy_google_backup
        GuideTopic.BACKUP -> R.array.nora_shy_backup
        GuideTopic.APP_LOCK -> R.array.nora_shy_app_lock
    }
    NoraPersonality.DEREDERE -> when (topic) {
        null -> R.array.nora_deredere_welcome
        GuideTopic.TOUR -> R.array.nora_deredere_tour
        GuideTopic.ACCOUNTS -> R.array.nora_deredere_accounts
        GuideTopic.EXPENSE -> R.array.nora_deredere_expense
        GuideTopic.TRANSFER -> R.array.nora_deredere_transfer
        GuideTopic.HISTORY -> R.array.nora_deredere_history
        GuideTopic.SEVERAL_ACCOUNTS -> R.array.nora_deredere_several_accounts
        GuideTopic.PAYMENTS -> R.array.nora_deredere_payments
        GuideTopic.DEBTS -> R.array.nora_deredere_debts
        GuideTopic.SPLIT -> R.array.nora_deredere_split
        GuideTopic.EVENTS -> R.array.nora_deredere_events
        GuideTopic.DEBT_TRANSFER -> R.array.nora_deredere_debt_transfer
        GuideTopic.CATEGORIES_AND_TAGS -> R.array.nora_deredere_categories_and_tags
        GuideTopic.STATISTICS -> R.array.nora_deredere_statistics
        GuideTopic.RECURRING -> R.array.nora_deredere_recurring
        GuideTopic.CURRENCIES -> R.array.nora_deredere_currencies
        GuideTopic.GESTURES -> R.array.nora_deredere_gestures
        GuideTopic.GOOGLE_BACKUP -> R.array.nora_deredere_google_backup
        GuideTopic.BACKUP -> R.array.nora_deredere_backup
        GuideTopic.APP_LOCK -> R.array.nora_deredere_app_lock
    }
    NoraPersonality.PLAYFUL -> when (topic) {
        null -> R.array.nora_playful_welcome
        GuideTopic.TOUR -> R.array.nora_playful_tour
        GuideTopic.ACCOUNTS -> R.array.nora_playful_accounts
        GuideTopic.EXPENSE -> R.array.nora_playful_expense
        GuideTopic.TRANSFER -> R.array.nora_playful_transfer
        GuideTopic.HISTORY -> R.array.nora_playful_history
        GuideTopic.SEVERAL_ACCOUNTS -> R.array.nora_playful_several_accounts
        GuideTopic.PAYMENTS -> R.array.nora_playful_payments
        GuideTopic.DEBTS -> R.array.nora_playful_debts
        GuideTopic.SPLIT -> R.array.nora_playful_split
        GuideTopic.EVENTS -> R.array.nora_playful_events
        GuideTopic.DEBT_TRANSFER -> R.array.nora_playful_debt_transfer
        GuideTopic.CATEGORIES_AND_TAGS -> R.array.nora_playful_categories_and_tags
        GuideTopic.STATISTICS -> R.array.nora_playful_statistics
        GuideTopic.RECURRING -> R.array.nora_playful_recurring
        GuideTopic.CURRENCIES -> R.array.nora_playful_currencies
        GuideTopic.GESTURES -> R.array.nora_playful_gestures
        GuideTopic.GOOGLE_BACKUP -> R.array.nora_playful_google_backup
        GuideTopic.BACKUP -> R.array.nora_playful_backup
        GuideTopic.APP_LOCK -> R.array.nora_playful_app_lock
    }
}
