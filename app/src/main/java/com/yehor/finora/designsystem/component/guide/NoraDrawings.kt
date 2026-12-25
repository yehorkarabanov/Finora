package com.yehor.finora.designsystem.component.guide

import androidx.annotation.DrawableRes
import androidx.compose.ui.unit.IntOffset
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

/** What Nora does with her hands. [standIn] is the closest of the three poses every personality gets first. */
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
 * and not her head. [blink] and [talk] shift the closed eyelids and the open mouth to where this drawing has them; null
 * when they don't fit it, and then her face holds still.
 */
internal class NoraDrawing(@DrawableRes val image: Int, val blink: IntOffset? = null, val talk: IntOffset? = null)

/**
 * The drawings there are. To add one, put the picture into `drawable-nodpi` and a line in here: see `docs/nora.md`.
 * A personality without any looks like the classic one until its drawings arrive.
 */
private val Drawings: Map<NoraPersonality, Map<NoraPose, NoraDrawing>> = mapOf(
    NoraPersonality.CLASSIC to mapOf(
        NoraPose.HELLO to NoraDrawing(R.drawable.nora_classic_hello, blink = IntOffset.Zero, talk = IntOffset.Zero),
        NoraPose.SHOW to NoraDrawing(R.drawable.nora_classic_show, blink = IntOffset.Zero, talk = IntOffset.Zero),
        NoraPose.DONE to NoraDrawing(R.drawable.nora_classic_done, talk = IntOffset(2, -1)),
        NoraPose.EXPLAIN to NoraDrawing(R.drawable.nora_classic_explain, blink = IntOffset(1, 12), talk = IntOffset(-4, 14)),
        NoraPose.THINK to NoraDrawing(R.drawable.nora_classic_think),
        NoraPose.SECRET to NoraDrawing(R.drawable.nora_classic_secret, blink = IntOffset(1, -1)),
        NoraPose.PROUD to NoraDrawing(R.drawable.nora_classic_proud, blink = IntOffset(1, -1), talk = IntOffset(1, -1)),
        NoraPose.PHONE to NoraDrawing(R.drawable.nora_classic_phone),
        NoraPose.RECEIPT to NoraDrawing(R.drawable.nora_classic_receipt),
    ),
    NoraPersonality.TSUNDERE to mapOf(
        NoraPose.HELLO to NoraDrawing(R.drawable.nora_tsundere_hello),
        NoraPose.SHOW to NoraDrawing(R.drawable.nora_tsundere_show),
        NoraPose.DONE to NoraDrawing(R.drawable.nora_tsundere_done),
    ),
)

/** The personalities that have drawings of their own. */
internal val DrawnPersonalities: Set<NoraPersonality> = Drawings.keys

/** The drawing for [pose]: her own, else her own closest one, else the classic one. */
internal fun noraDrawing(personality: NoraPersonality, pose: NoraPose): NoraDrawing {
    val own = Drawings[personality].orEmpty()
    return own[pose] ?: own[pose.standIn] ?: Drawings.getValue(NoraPersonality.CLASSIC).getValue(pose)
}

@DrawableRes
internal fun noraAvatar(personality: NoraPersonality): Int = when (personality) {
    NoraPersonality.TSUNDERE -> R.drawable.nora_tsundere_avatar
    // No face of their own yet.
    NoraPersonality.CLASSIC, NoraPersonality.SHY, NoraPersonality.DEREDERE, NoraPersonality.PLAYFUL -> R.drawable.nora_avatar
}
