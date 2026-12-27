package com.yehor.finora.designsystem.catalog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import com.yehor.finora.designsystem.component.navigation.FinoraNavBar
import com.yehor.finora.designsystem.component.navigation.NavBarItem
import com.yehor.finora.designsystem.component.navigation.rememberBarState
import com.yehor.finora.designsystem.theme.BarLook
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** What only a bar of circles does: folded while a list is scrolled. */
@Composable
internal fun CatalogCircles(items: List<NavBarItem>) {
    if (LocalFinoraStyle.current.bar !is BarLook.Circles) return
    val folded = rememberBarState()
    LaunchedEffect(folded) { folded.fold.connection.onPostScroll(Offset(0f, -1_000f), Offset.Zero, NestedScrollSource.UserInput) }
    FinoraNavBar(items, 1, {}, state = folded)
}
