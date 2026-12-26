package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.list.cardSurface
import com.yehor.finora.designsystem.theme.CardLook
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** Between the keys and the edge of their card: the keys have air of their own. */
private val CardPadding = 6.dp

/** What the rows of a keypad stand on: nothing, or one glass card for all of them. A key never has a box of its own. */
@Composable
fun KeypadCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val card = when (LocalFinoraStyle.current.card) {
        is CardLook.Outlined -> Modifier
        is CardLook.Glass -> Modifier.cardSurface().padding(CardPadding)
    }
    Column(modifier.fillMaxWidth().then(card), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs), content = content)
}
