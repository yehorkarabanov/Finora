package com.yehor.finora.designsystem.component.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.BarLook
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** Something that can be done from the bar while its tab is held. One that is not [enabled] is dimmed and cannot be picked. */
class BarAction(
    val label: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
    /** A second line, where the name does not say enough. */
    val hint: String? = null,
    /** The end of the second line, which stays whole while [hint] is cut. */
    val hintEnd: String? = null,
    /** One of several that stand side by side on a card of their own, in the order of the row. They have no second line. */
    val beside: Boolean = false,
    val onPick: () -> Unit,
)

/** The rows of a menu of these, the nearest first: the numbers of the actions in each. Those that stand [BarAction.beside] each other share one. */
internal fun List<BarAction>.menuRows(): List<List<Int>> = indices.fold(mutableListOf<MutableList<Int>>()) { rows, index ->
    if (this[index].beside && rows.lastOrNull()?.let { this[it.last()].beside } == true) rows.last() += index else rows += mutableListOf(index)
    rows
}

/** The second line in one piece, for where nothing of it is cut. */
internal val BarAction.hintLine: String? get() = listOfNotNull(hint, hintEnd).joinToString(" · ").ifEmpty { null }

/** Whether a held tab raises its [NavBarItem.actions]; the bar without them does one thing for each tab. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.barRaisesActions: Boolean
    @Composable
    @ReadOnlyComposable
    get() = LocalFinoraStyle.current.bar is BarLook.Capsule

/** Which tab is held, and which of its actions the finger is on. */
@Stable
internal class BarHold {
    var tab by mutableStateOf<Int?>(null)
        private set
    var picked by mutableStateOf<Int?>(null)
    /** The rows of the menu, the nearest first, as they were laid out last. Read when the finger moves. */
    var rowHeights = IntArray(0)
    private val motion = Animatable(0f)

    /** From nothing held (0) to a page that has gone behind the actions (1). Read it only while drawing. */
    val part: Float get() = motion.value

    /** More than one finger is on the screen. */
    var crowded = false
        set(value) {
            field = value
            if (value) end()
        }

    /** False when nothing may be held: another tab is, or another finger is down. */
    fun begin(index: Int): Boolean {
        if (crowded || tab != null) return false
        picked = null
        rowHeights = IntArray(0)
        tab = index
        return true
    }

    fun end() {
        tab = null
        picked = null
    }

    suspend fun follow(held: Boolean, reduceMotion: Boolean) {
        val target = if (held) 1f else 0f
        if (reduceMotion) motion.snapTo(target) else motion.animateTo(target, FinoraMotion.fade())
    }
}

