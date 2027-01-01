package com.yehor.finora.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescriptionExactly
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.cancelAndJoinBlocking
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.BatteryRepository
import com.yehor.finora.data.repo.OperationRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.settings.AppLocaleController
import com.yehor.finora.data.update.GitHubReleaseClient
import com.yehor.finora.data.update.UpdateRepository
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.model.ThemeMode
import com.yehor.finora.domain.money.Rounding
import com.yehor.finora.domain.money.convertedRounding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The choice of the style, on the settings screen. */
class StyleSettingTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java).addCallback(FinoraDatabaseCallback).build()
    private val repository = SettingsRepository(db.appSettingDao(), db.accountDao(), appScope, context)
    private val models = ViewModelStore()
    private var fontScale by mutableStateOf(1f)

    @After
    fun tearDown() {
        convertedRounding = Rounding.WHOLE
        rule.runOnUiThread { models.clear() }
        appScope.cancelAndJoinBlocking()
        db.close()
    }

    private fun model() = SettingsViewModel(
        repository,
        AccountRepository(db, OperationRepository(db), appScope),
        AppLocaleController(context),
        UpdateRepository(GitHubReleaseClient(), context),
        BatteryRepository(context),
    ).also { models.put("settings", it) }

    private fun show(): SettingsViewModel {
        val model = rule.runOnUiThread { model() }
        rule.setContent {
            val look by model.look.collectAsStateWithLifecycle()
            val state by model.state.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PreviewTheme(dark = false, look?.style ?: StyleId.FINORA) {
                    Box(Modifier.requiredSize(360.dp, 500.dp)) {
                        SettingsContent(state, "1.0", {}, {}, model::onStyleSelected, model::onThemeSelected, {}, model::onRoundingSelected, model::onAnimationsSelected, model::onFewerAnimationsBelow, {}, {}, {})
                    }
                }
            }
        }
        rule.waitUntil(5_000) { model.look.value != null }
        return model
    }

    private fun text(id: Int) = context.getString(id)
    private val first = rule.onNode(hasText("Finora").or(hasContentDescriptionExactly("Finora")) and isSelectable())
    private val second = rule.onNode(hasContentDescriptionExactly("Nothing, beta") and isSelectable())
    private val light = rule.onNode(hasText(text(R.string.settings_theme_light)) and isSelectable())
    private fun SemanticsNodeInteraction.top() = getUnclippedBoundsInRoot().top
    private fun SemanticsNodeInteraction.height() = getUnclippedBoundsInRoot().height

    @Test
    fun styleIsTheFirstRowAndThemeTheSecond() {
        show()
        val style = rule.onNodeWithText(text(R.string.settings_style)).top()
        val theme = rule.onNodeWithText(text(R.string.settings_theme)).top()
        assertTrue(style < theme)
        assertTrue(theme < rule.onNodeWithText(text(R.string.settings_language)).top())
    }

    @Test
    fun aTapSwitchesAtOnceAndTheChoiceIsStored() {
        val model = show()
        first.assertIsSelected()
        second.performClick()
        rule.waitUntil(5_000) { model.look.value?.style == StyleId.NOTHING }
        second.assertIsSelected()
        assertEquals("nothing", runBlocking { db.appSettingDao().get(SettingsRepository.KEY_STYLE) })
        first.performClick()
        rule.waitUntil(5_000) { model.look.value?.style == StyleId.FINORA }
    }

    /** The name is spoken with the mark, and without the credit, which is no part of the choice. */
    @Test
    fun talkBackSaysNothingBeta() {
        show()
        second.assertIsDisplayed()
        rule.onNodeWithText("LilConsul", substring = true).assertDoesNotExist()
    }

    @Test
    fun theSwitcherIsAsHighAsTheOthers() {
        show()
        assertEquals(light.height(), second.height())
        assertEquals(light.height(), first.height())
        fontScale = 2f
        rule.waitForIdle()
        // Both lines at their large size, on the 4dp of the track: the letters of both fonts need 1.3 of their size.
        val lines = with(Density(1f, fontScale)) { 14.sp.toDp() + 9.sp.toDp() } * 1.3f
        assertTrue("${second.height()} for lines of $lines", second.height() >= lines + 8.dp)
        assertEquals(first.height(), second.height())
    }

    /** The two looks have different pages: what was touched is still there to be seen, and works both ways. */
    @Test
    fun theChoiceStaysInSight() {
        val model = show()
        light.performScrollTo()
        second.performScrollTo().performClick()
        rule.waitUntil(5_000) { model.look.value?.style == StyleId.NOTHING }
        second.assertIsDisplayed().assertIsSelected()
        first.assertIsDisplayed().performClick()
        rule.waitUntil(5_000) { model.look.value?.style == StyleId.FINORA }
        first.assertIsDisplayed().assertIsSelected()
    }

    @Test
    fun thePicturesSayTheSameAsTheSwitcher() {
        val model = show()
        rule.runOnUiThread { model.onStyleSelected(StyleId.NOTHING) }
        rule.waitUntil(5_000) { model.look.value?.style == StyleId.NOTHING }
        rule.waitForIdle()
        second.assertIsSelected()
        rule.onNodeWithText("LilConsul", substring = true).assertDoesNotExist()
        rule.onNodeWithText("128").assertDoesNotExist()
        light.assertIsDisplayed()
    }

    /** One value for both: the app must not be seen in a look that was not chosen. */
    @Test
    fun theLookIsUnknownUntilAllOfItIsRead() = runBlocking {
        repository.setStyle(StyleId.NOTHING)
        repository.setThemeMode(ThemeMode.DARK)
        val looks = withContext(Dispatchers.Main) {
            val model = model()
            withTimeout(5_000) { model.look.take(2).toList() }
        }
        assertEquals(listOf(null, StartLook(StyleId.NOTHING, ThemeMode.DARK)), looks)
    }

    @Test
    fun theRoundingIsStoredAndShownAtOnce() {
        val model = show()
        rule.onNodeWithText("≈ 4\u00A0108").performScrollTo().assertIsDisplayed()
        rule.onNode(hasContentDescriptionExactly(text(R.string.settings_rounding_cents)) and isSelectable()).performClick()
        rule.waitUntil(5_000) { model.look.value?.rounding == Rounding.CENTS }
        rule.onNodeWithText("4\u00A0107.73").assertIsDisplayed()
        assertEquals("cents", runBlocking { db.appSettingDao().get(SettingsRepository.KEY_ROUNDING) })
        rule.runOnIdle { assertEquals(Rounding.CENTS, convertedRounding) }
    }
}
