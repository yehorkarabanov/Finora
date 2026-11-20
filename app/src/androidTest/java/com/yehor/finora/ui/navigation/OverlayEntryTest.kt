package com.yehor.finora.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.operations.EditorStage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * An entry with [OverlayEntryMetadata] in [FinoraNavDisplay], with fake screens: the overlay holds a
 * `rememberSaveable` stage and a [FakeViewModel]; the source screen stays composed beneath it.
 */
@RunWith(AndroidJUnit4::class)
class OverlayEntryTest {

    @get:Rule
    val rule = createComposeRule()

    private lateinit var navigator: FinoraNavigator

    /** The overlay's view model, as last composed. */
    private var overlayViewModel: FakeViewModel? = null

    @Composable
    private fun Host() {
        val state = rememberNavigationState()
        navigator = state.navigator
        FinoraNavDisplay(navigator, ::fakeEntry)
    }

    private fun fakeEntry(route: FinoraRoute): NavEntry<FinoraRoute> = when (route) {
        is TransactionEdit -> NavEntry(route, metadata = OverlayEntryMetadata) {
            FakeOverlay { overlayViewModel = it }
        }
        else -> NavEntry(route) {
            Text(route.toString(), Modifier.testTag(if (route == TransactionsRoute) SOURCE_TAG else OTHER_TAG))
        }
    }

    private fun act(block: FinoraNavigator.() -> Unit) {
        rule.runOnIdle { navigator.block() }
        rule.waitForIdle()
    }

    private fun openOverlay() {
        act { selectTab(Tab.TRANSACTIONS) }
        act { navigate(TransactionEdit(1)) }
    }

    private fun flipStage() {
        rule.onNodeWithTag(OVERLAY_TAG).performClick()
        rule.waitForIdle()
    }

    private fun currentViewModel(): FakeViewModel = rule.runOnIdle { checkNotNull(overlayViewModel) }

    @Test
    fun overlayKeepsSourceComposed() {
        rule.setContent { Host() }
        openOverlay()
        rule.onNodeWithTag(SOURCE_TAG).assertExists()
        rule.onNodeWithTag(OVERLAY_TAG).assertIsDisplayed().assertTextEquals(EditorStage.DETAILS.name)
    }

    @Test
    fun stageFlipKeepsViewModel() {
        rule.setContent { Host() }
        openOverlay()
        val first = currentViewModel()

        flipStage()
        rule.onNodeWithTag(OVERLAY_TAG).assertTextEquals(EditorStage.AMOUNT.name)
        flipStage()
        rule.onNodeWithTag(OVERLAY_TAG).assertTextEquals(EditorStage.DETAILS.name)

        assertSame(first, currentViewModel())
        assertFalse(first.cleared)
    }

    @Test
    fun stageSurvivesCategoryRoundTrip() {
        rule.setContent { Host() }
        openOverlay()
        val first = currentViewModel()
        flipStage()

        act { navigate(CategoryNew(CategoryType.EXPENSE, returnResult = true)) }
        rule.onNodeWithTag(OTHER_TAG).assertTextEquals(CategoryNew(CategoryType.EXPENSE, returnResult = true).toString())
        rule.onNodeWithTag(OVERLAY_TAG).assertDoesNotExist()

        act { goBack() }
        rule.onNodeWithTag(OVERLAY_TAG).assertTextEquals(EditorStage.AMOUNT.name)
        assertSame(first, currentViewModel())
        assertFalse(first.cleared)
    }

    @Test
    fun stageSurvivesRecreation() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent { Host() }
        openOverlay()
        flipStage()

        restoration.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        rule.onNodeWithTag(SOURCE_TAG).assertExists()
        rule.onNodeWithTag(OVERLAY_TAG).assertTextEquals(EditorStage.AMOUNT.name)
    }

    private companion object {
        const val SOURCE_TAG = "source"
        const val OVERLAY_TAG = "overlay"
        const val OTHER_TAG = "other"
    }
}

/** Stands in for `EditOverlay`: a saveable stage (tap flips it) and an entry-scoped view model. */
@Composable
private fun FakeOverlay(onViewModel: (FakeViewModel) -> Unit) {
    var stage by rememberSaveable { mutableStateOf(EditorStage.DETAILS) }
    val viewModel = viewModel { FakeViewModel() }
    SideEffect { onViewModel(viewModel) }
    Text(
        stage.name,
        Modifier.testTag("overlay").clickable {
            stage = if (stage == EditorStage.DETAILS) EditorStage.AMOUNT else EditorStage.DETAILS
        },
    )
}
