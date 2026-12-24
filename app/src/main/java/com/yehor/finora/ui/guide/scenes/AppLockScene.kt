package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.EmptyState
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.sheet.rememberCurrencyLabel
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.model.ThemeMode
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.settings.SettingsSection
import com.yehor.finora.ui.settings.SettingsThemeBlock

private const val LOCK_SWITCH = "lock"

/** What is typed in the form that waits behind the lock. */
private const val LEFT_AMOUNT = "42"

private const val STEP_TURN_ON = 0
private const val STEP_ASKS = 1

/**
 * The app lock: turning it on, and what it keeps.
 *
 * Belongs to pull request #124 (`feat/app-lock`). When it merges:
 * - replace every `guide_soon_*` label here with the app's own (the end of strings_guide.xml says which) and delete them;
 * - draw [SecurityCard] with the app's `SecuritySectionContent(enabled, canLock = true) {}`, and make `LockScreen` in
 *   `ui/security/AppLockGate.kt` internal to draw it instead of [LockedScreen];
 * - check that "Security" is still between "Currency" and "Data" in Settings, that the app is still asked again after one
 *   minute (Nora says so), and that the prompt still opens by itself over the lock.
 */
internal val AppLockChapter = GuideChapter(
    topic = GuideTopic.APP_LOCK,
    title = R.string.guide_lock_title,
    summary = R.string.guide_lock_summary,
    icon = AppIcons.Lock,
    steps = listOf(
        GuideStep(
            R.string.guide_lock_1_title,
            R.string.guide_lock_1_text,
            beats = listOf(tap(LOCK_SWITCH), wait(700), tap(FINGERPRINT_ANCHOR)),
        ),
        GuideStep(
            R.string.guide_lock_2_title,
            R.string.guide_lock_2_text,
            beats = listOf(wait(1_100), tap(APP_ICON_ANCHOR), wait(1_300), tap(FINGERPRINT_ANCHOR)),
        ),
    ),
    action = GuideAction.SETTINGS,
    picture = { AppLockPicture() },
)

@Composable
private fun GuideScene.AppLockPicture() {
    val accounts = sampleAccounts()
    LockSettings()
    Over(step == STEP_ASKS) { AmountStage(EditorMode.EXPENSE, LEFT_AMOUNT, accounts.card, money("1240")) }
    // Away from Finora for a while, then back.
    Over(during(STEP_ASKS, 1) && !reached(STEP_ASKS, 2)) { PhoneHome() }
    Over(during(STEP_ASKS, 2) && !reached(STEP_ASKS, 4)) { LockedScreen() }
    val turningOn = step == STEP_TURN_ON
    UnlockPrompt(
        open = (during(STEP_TURN_ON, 1) && !reached(STEP_TURN_ON, 3)) || (during(STEP_ASKS, 3) && !reached(STEP_ASKS, 4)),
        title = stringResource(if (turningOn) R.string.guide_soon_app_lock_turn_on_title else R.string.guide_soon_app_lock_prompt_title),
        text = stringResource(R.string.guide_soon_app_lock_help),
    )
}

/** Settings from the top down to the section that has the lock. */
@Composable
private fun GuideScene.LockSettings() {
    SubScreen(stringResource(R.string.settings_title)) {
        SettingsSection(R.string.settings_section_appearance) {
            GroupedCard(Modifier.fillMaxWidth()) {
                SettingsThemeBlock(ThemeMode.SYSTEM, {})
                FinoraDivider(start = ListRowInset, end = ListRowInset)
                NavigationRow(
                    AppIcons.Language,
                    stringResource(R.string.settings_language),
                    {},
                    subtitle = stringResource(R.string.settings_language_system),
                )
            }
        }
        SettingsSection(R.string.settings_section_currency) {
            GroupedCard(Modifier.fillMaxWidth()) {
                NavigationRow(AppIcons.Currency, stringResource(R.string.settings_display_currency), {}, subtitle = rememberCurrencyLabel()(Eur))
            }
            Text(
                stringResource(R.string.settings_display_currency_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SettingsSection(R.string.guide_soon_settings_section_security) { SecurityCard(on = reached(STEP_TURN_ON, 3)) }
    }
    TabBar(Tab.DASHBOARD)
}

@Composable
private fun GuideScene.SecurityCard(on: Boolean) {
    GroupedCard(Modifier.fillMaxWidth().anchor(LOCK_SWITCH)) {
        SwitchRow(
            stringResource(R.string.guide_soon_app_lock_title),
            checked = on,
            onCheckedChange = {},
            subtitle = stringResource(R.string.guide_soon_app_lock_help),
        )
    }
}

/** All that is to be seen of a locked Finora. */
@Composable
private fun LockedScreen() = EmptyState(
    icon = AppIcons.Lock,
    title = stringResource(R.string.guide_soon_app_lock_locked_title),
    body = stringResource(R.string.guide_soon_app_lock_locked_body),
    actionLabel = stringResource(R.string.guide_soon_app_lock_unlock),
    onAction = {},
)
