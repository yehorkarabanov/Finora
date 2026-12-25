package com.yehor.finora.ui.guide.scenes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.dialog.DialogSurface
import com.yehor.finora.designsystem.component.menu.MenuAction
import com.yehor.finora.designsystem.component.menu.MenuItems
import com.yehor.finora.designsystem.component.navigation.AddFab
import com.yehor.finora.designsystem.component.navigation.FabMode
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.navigation.Tab
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/*
 * Ways the app shows more than fits one screen: a screen over a tab, a page that scrolls and a dialog.
 */

/** Room under the last element of a page, so the floating tab bar never covers it. */
internal val BarRoom = 88.dp

/** Marks the top of the page a [ScenePage] scrolls. */
private const val PAGE_ANCHOR = "page"

/** A [SubScreen] opened from "More" or a row of [tab]: unlike a form it keeps the tab bar. [fab] is its add button's label. */
@Composable
internal fun GuideScene.MoreScreen(
    title: String,
    actions: @Composable RowScope.() -> Unit = {},
    tab: Tab = Tab.DASHBOARD,
    fab: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        SubScreen(title, actions, content)
        TabBar(tab)
        if (fab != null) AddFab(FabMode.EXTENDED, expanded = false, {}, fab, speedDial = null)
    }
}

/**
 * A page longer than the screen: it shows its top, or scrolls until the element marked [to] is at the top. Like the
 * app's pages it goes on behind the tab bar, so inside a [MoreScreen] it also covers the padding below its content.
 */
@Composable
internal fun GuideScene.ScenePage(
    to: String?,
    modifier: Modifier = Modifier,
    spacing: Dp = FinoraSpacing.lg,
    below: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    LaunchedEffect(to, still) {
        val target = if (to == null) {
            0
        } else {
            val top = snapshotFlow { bounds(to)?.let { element -> bounds(PAGE_ANCHOR)?.let { element.top - it.top } } }
            top.filterNotNull().first().roundToInt()
        }
        if (still) scroll.scrollTo(target) else scroll.animateScrollTo(target, FinoraMotion.guideCamera())
    }
    Column(modifier.reachBelow(below).verticalScroll(scroll)) {
        Column(Modifier.fillMaxWidth().anchor(PAGE_ANCHOR), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
        Spacer(Modifier.height(BarRoom))
    }
}

/** Takes [room] more height than it is given and draws over what is below. */
private fun Modifier.reachBelow(room: Dp): Modifier = layout { measurable, constraints ->
    val more = room.roundToPx()
    val placeable = measurable.measure(constraints.copy(maxHeight = constraints.maxHeight + more))
    layout(placeable.width, (placeable.height - more).coerceAtLeast(0)) { placeable.place(0, 0) }
}

/** A dialog over the screen while [open]. [over] is drawn on top of its card, for marks on what is inside. */
@Composable
internal fun GuideScene.SceneDialog(
    open: Boolean,
    over: @Composable BoxScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    AnimatedVisibility(
        open,
        enter = if (still) EnterTransition.None else fadeIn(FinoraMotion.fade()),
        exit = if (still) ExitTransition.None else fadeOut(FinoraMotion.fade()),
    ) {
        SceneScrim()
        Box(Modifier.fillMaxSize().padding(horizontal = FinoraSpacing.xl, vertical = FinoraSpacing.xxl), Alignment.Center) {
            Box {
                DialogSurface(Modifier.fillMaxWidth(), content)
                over()
            }
        }
    }
}

/** A `FinoraMenu` that is open: the real one is a window of its own, which the drawn phone cannot show. [tapped] is the item with [anchor]. */
@Composable
internal fun GuideScene.SceneMenu(items: List<MenuAction>, tapped: Int? = null, anchor: String = "") {
    Column(
        Modifier
            .width(IntrinsicSize.Max)
            .clip(FinoraShape.lg)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(hairline(MaterialTheme.finance.isDark), FinoraShape.lg)
            .padding(vertical = FinoraSpacing.sm),
    ) {
        MenuItems(items, onChoose = {}) { if (it == tapped) Modifier.anchor(anchor) else Modifier }
    }
}
