package com.yehor.finora.ui.guide.stage

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.designsystem.component.navigation.barRaisesActions
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.domain.guide.GuideTopic

/** One thing Nora says, and what happens on the phone meanwhile. */
internal class GuideStep(
    @StringRes val title: Int,
    @StringRes val text: Int,
    /** Names of the app's own buttons and screens for [text]'s placeholders, so the guide always calls them what they are. */
    val labels: List<Int> = emptyList(),
    /** The names where the page is made of widgets, if they are shorter there. */
    val labelsOnWidgets: List<Int> = labels,
    /** What the marker does. The picture answers through [GuideScene.reached]. */
    val beats: List<Beat> = emptyList(),
    /** An element to put a ring around while the step is on. */
    val spot: String? = null,
    /** How many beats are over while the ring is there, for a [spot] that comes into the picture during the step. */
    val spotBeats: IntRange = 0..Int.MAX_VALUE,
    /** An element for the camera to come closer to, so small print can be read. */
    val closeUp: String? = null,
    val mood: NoraMood = NoraMood.CALM,
    /** Said instead of [text] where the bar raises actions when a tab is held. */
    @StringRes val textWithActions: Int? = null,
) {
    /** The element with the ring around it once [beat] beats are over. */
    fun spotAt(beat: Int): String? = spot.takeIf { beat in spotBeats }

    /** What Nora says, with the [labels] in place. */
    @Composable
    fun words(): String {
        val names = if (MaterialTheme.widgets) labelsOnWidgets else labels
        return stringResource(textWithActions?.takeIf { MaterialTheme.barRaisesActions } ?: text, *names.map { stringResource(it) }.toTypedArray())
    }
}

/** Where the last step of a chapter can take the reader to try it. */
internal enum class GuideAction(@StringRes val label: Int) {
    ADD_ACCOUNT(R.string.guide_try_add_account),
    ADD_EXPENSE(R.string.guide_try_add_expense),
    ADD_TRANSFER(R.string.guide_try_add_transfer),
    HISTORY(R.string.guide_try_history),
    ACCOUNTS(R.string.guide_try_accounts),
    STATISTICS(R.string.guide_try_statistics),
    CATEGORIES(R.string.guide_try_categories),
    RECURRING(R.string.guide_try_recurring),
    EVENTS(R.string.guide_try_events),
    SETTINGS(R.string.guide_try_settings),
    DATA(R.string.guide_try_data),
}

/** A topic: its steps and the [picture] they all share. */
internal class GuideChapter(
    /** Null for the welcome, which is not in the table of contents. */
    val topic: GuideTopic?,
    @StringRes val title: Int,
    @StringRes val summary: Int,
    val icon: @Composable () -> ImageVector,
    val steps: List<GuideStep>,
    val action: GuideAction? = null,
    /** Draws the phone's screen for the scene's step and beat. */
    val picture: @Composable GuideScene.() -> Unit,
)
