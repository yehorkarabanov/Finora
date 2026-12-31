package com.yehor.finora.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The month is chosen from the bar, so the statistics go up to where the period says which one it is. */
class MonthRequestEffectTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aMonthFromTheBarShowsTheTopOfThePage() {
        val months = Channel<Int>(Channel.CONFLATED)
        var asked: Int? = null
        lateinit var list: LazyListState
        rule.setContent {
            list = rememberLazyListState(initialFirstVisibleItemIndex = 20)
            MonthRequestEffect(months, list) { asked = it }
            LazyColumn(Modifier.requiredSize(320.dp, 480.dp), list) { items(40) { Box(Modifier.height(60.dp)) } }
        }
        rule.runOnIdle { months.trySend(1) }
        rule.waitForIdle()
        rule.runOnIdle {
            assertEquals(1, asked)
            assertEquals(0, list.firstVisibleItemIndex)
        }
    }
}
