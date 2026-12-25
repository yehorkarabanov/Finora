package com.yehor.finora.ui.guide.stage

import com.yehor.finora.ui.operations.AmountKeypad

/** One thing that happens in a step's picture. After it, [GuideScene.beat] goes up by one and the picture answers. */
internal sealed interface Beat {
    /** Time to look at the picture as it is. */
    data class Wait(val ms: Long) : Beat

    /**
     * The marker goes to the element marked [anchor] and taps it at [x], [y] (parts of its size); [hold] keeps it down
     * for a while, [stay] until the end of the [Swipe] that has to follow: together they pick a thing up and drag it.
     */
    data class Tap(
        val anchor: String,
        val x: Float = 0.5f,
        val y: Float = 0.5f,
        val hold: Boolean = false,
        val stay: Boolean = false,
    ) : Beat

    /** The marker drags across [anchor], from [fromX] to [toX] (parts of its width) and from [y] to [toY] (of its height). */
    data class Swipe(
        val anchor: String,
        val fromX: Float,
        val toX: Float,
        val y: Float = 0.5f,
        val toY: Float = y,
    ) : Beat

    /** Two fingers on the middle of [anchor]: the room between them goes from [from] to [to] (parts of its width). */
    data class Pinch(val anchor: String, val from: Float, val to: Float) : Beat
}

internal fun wait(ms: Long): Beat = Beat.Wait(ms)

internal fun tap(anchor: String): Beat = Beat.Tap(anchor)

internal fun hold(anchor: String): Beat = Beat.Tap(anchor, hold = true)

/** A finger moving left, as to the next tab. */
internal fun swipeLeft(anchor: String): Beat = Beat.Swipe(anchor, 0.8f, 0.25f)

/** A tap on [key] of the drawn amount keypad (`SceneKeypad`). */
internal fun key(key: Char): Beat {
    val index = AmountKeypad.PAD_KEYS.indexOf(key.toString())
    require(index >= 0) { "No key $key on the amount pad" }
    return Beat.Tap(KEYPAD_ANCHOR, (index % PAD_COLUMNS + 0.5f) / PAD_COLUMNS, (index / PAD_COLUMNS + 0.5f) / PAD_ROWS)
}

/** Taps for every character of [digits], in order. */
internal fun keys(digits: String): List<Beat> = digits.map(::key)

/** The anchor `SceneKeypad` marks itself with. */
internal const val KEYPAD_ANCHOR = "keypad"
private const val PAD_COLUMNS = 3
private const val PAD_ROWS = 4
