package com.yehor.finora.designsystem.component.guide

import androidx.annotation.DrawableRes
import com.yehor.finora.R
import com.yehor.finora.domain.guide.NoraPersonality

/** The tone of what she is saying; the guide picks a [NoraPose] to go with it. */
enum class NoraMood {
    CALM,

    /** Something worth looking at. */
    ATTENTIVE,
    HAPPY,

    /** Between the two of them. */
    WINK,
}

/** What Nora does with her hands. [standIn] is the closest of the three poses every personality has. */
enum class NoraPose(private val closest: NoraPose? = null) {
    /** Greets. */
    HELLO,

    /** Presents what is beside her. */
    SHOW,

    /** Pleased with the reader. */
    DONE,

    /** A finger up: this matters. */
    EXPLAIN(HELLO),
    THINK(HELLO),

    /** A finger on her lips. */
    SECRET(HELLO),

    /** Straightens her tie. */
    PROUD(DONE),
    PHONE(SHOW),

    /** Shocked by a long bill. */
    RECEIPT(SHOW),
    ;

    val standIn: NoraPose get() = closest ?: this
}

/**
 * One drawing. All of them share a frame in which her face is at the same place, so a change of pose moves her hands
 * and not her head. Two patches bring it to life: [mouth], a strip with the four shapes of [NoraMouth], and [eyes], her
 * closed eyelids. Null where there is nothing to move: something covers her mouth, or her eyes are closed already.
 */
internal class NoraDrawing(@DrawableRes val image: Int, @DrawableRes val mouth: Int?, @DrawableRes val eyes: Int?)

/** Every drawing there is. To add one, put its pictures into `drawable-nodpi` and a line in here: see `docs/nora.md`. */
private val Drawings: Map<NoraPersonality, Map<NoraPose, NoraDrawing>> = mapOf(
    NoraPersonality.CLASSIC to mapOf(
        NoraPose.HELLO to NoraDrawing(R.drawable.nora_classic_hello, R.drawable.nora_classic_hello_mouth, R.drawable.nora_classic_hello_eyes),
        NoraPose.SHOW to NoraDrawing(R.drawable.nora_classic_show, R.drawable.nora_classic_show_mouth, R.drawable.nora_classic_show_eyes),
        NoraPose.DONE to NoraDrawing(R.drawable.nora_classic_done, R.drawable.nora_classic_done_mouth, eyes = null),
        NoraPose.EXPLAIN to NoraDrawing(R.drawable.nora_classic_explain, R.drawable.nora_classic_explain_mouth, R.drawable.nora_classic_explain_eyes),
        NoraPose.THINK to NoraDrawing(R.drawable.nora_classic_think, R.drawable.nora_classic_think_mouth, R.drawable.nora_classic_think_eyes),
        NoraPose.SECRET to NoraDrawing(R.drawable.nora_classic_secret, mouth = null, R.drawable.nora_classic_secret_eyes),
        NoraPose.PROUD to NoraDrawing(R.drawable.nora_classic_proud, R.drawable.nora_classic_proud_mouth, R.drawable.nora_classic_proud_eyes),
        NoraPose.PHONE to NoraDrawing(R.drawable.nora_classic_phone, R.drawable.nora_classic_phone_mouth, R.drawable.nora_classic_phone_eyes),
        NoraPose.RECEIPT to NoraDrawing(R.drawable.nora_classic_receipt, R.drawable.nora_classic_receipt_mouth, R.drawable.nora_classic_receipt_eyes),
    ),
    NoraPersonality.TSUNDERE to mapOf(
        NoraPose.HELLO to NoraDrawing(R.drawable.nora_tsundere_hello, R.drawable.nora_tsundere_hello_mouth, R.drawable.nora_tsundere_hello_eyes),
        NoraPose.SHOW to NoraDrawing(R.drawable.nora_tsundere_show, R.drawable.nora_tsundere_show_mouth, eyes = null),
        NoraPose.DONE to NoraDrawing(R.drawable.nora_tsundere_done, R.drawable.nora_tsundere_done_mouth, R.drawable.nora_tsundere_done_eyes),
    ),
    NoraPersonality.SHY to mapOf(
        NoraPose.HELLO to NoraDrawing(R.drawable.nora_shy_hello, R.drawable.nora_shy_hello_mouth, R.drawable.nora_shy_hello_eyes),
        NoraPose.SHOW to NoraDrawing(R.drawable.nora_shy_show, R.drawable.nora_shy_show_mouth, R.drawable.nora_shy_show_eyes),
        NoraPose.DONE to NoraDrawing(R.drawable.nora_shy_done, mouth = null, R.drawable.nora_shy_done_eyes),
    ),
    NoraPersonality.DEREDERE to mapOf(
        NoraPose.HELLO to NoraDrawing(R.drawable.nora_deredere_hello, R.drawable.nora_deredere_hello_mouth, R.drawable.nora_deredere_hello_eyes),
        NoraPose.SHOW to NoraDrawing(R.drawable.nora_deredere_show, R.drawable.nora_deredere_show_mouth, R.drawable.nora_deredere_show_eyes),
        NoraPose.DONE to NoraDrawing(R.drawable.nora_deredere_done, R.drawable.nora_deredere_done_mouth, eyes = null),
    ),
    NoraPersonality.PLAYFUL to mapOf(
        NoraPose.HELLO to NoraDrawing(R.drawable.nora_playful_hello, R.drawable.nora_playful_hello_mouth, R.drawable.nora_playful_hello_eyes),
        NoraPose.SHOW to NoraDrawing(R.drawable.nora_playful_show, R.drawable.nora_playful_show_mouth, R.drawable.nora_playful_show_eyes),
        NoraPose.DONE to NoraDrawing(R.drawable.nora_playful_done, mouth = null, R.drawable.nora_playful_done_eyes),
    ),
)

/** The drawing for [pose]: her own, or the closest one she has. */
internal fun noraDrawing(personality: NoraPersonality, pose: NoraPose): NoraDrawing {
    val own = Drawings.getValue(personality)
    return own[pose] ?: own.getValue(pose.standIn)
}

@DrawableRes
internal fun noraAvatar(personality: NoraPersonality): Int = when (personality) {
    NoraPersonality.CLASSIC -> R.drawable.nora_avatar
    NoraPersonality.TSUNDERE -> R.drawable.nora_tsundere_avatar
    NoraPersonality.SHY -> R.drawable.nora_shy_avatar
    NoraPersonality.DEREDERE -> R.drawable.nora_deredere_avatar
    NoraPersonality.PLAYFUL -> R.drawable.nora_playful_avatar
}
