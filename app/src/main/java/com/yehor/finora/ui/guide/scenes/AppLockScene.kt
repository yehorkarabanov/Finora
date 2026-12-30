package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.Beat
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.security.LockScreen
import com.yehor.finora.ui.settings.PaymentCaptureSectionContent
import com.yehor.finora.ui.settings.SecuritySectionContent
import com.yehor.finora.ui.settings.SwitchesPicture
import com.yehor.finora.ui.settings.settingsInWidgets

private const val SECURITY = "security"

/** Where the switch is in the section, as parts of its size. */
private const val SWITCH_X = 0.88f
private const val SWITCH_Y = 0.68f

/** What is typed in the form that waits behind the lock. */
private const val LEFT_AMOUNT = "42"

private const val STEP_TURN_ON = 0
private const val STEP_ASKS = 1

/** The app lock: turning it on, and what it keeps. */
internal val AppLockChapter = GuideChapter(
    topic = GuideTopic.APP_LOCK,
    title = R.string.guide_lock_title,
    summary = R.string.guide_lock_summary,
    icon = { AppIcons.Lock },
    steps = listOf(
        GuideStep(
            R.string.guide_lock_1_title,
            R.string.guide_lock_1_text,
            labels = listOf(R.string.app_lock_title),
            labelsOnWidgets = listOf(R.string.app_lock_short),
            beats = listOf(wait(900), Beat.Tap(SECURITY, SWITCH_X, SWITCH_Y), wait(700), tap(FINGERPRINT_ANCHOR)),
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
    SettingsWith(to = SETTINGS_CURRENCY_PART_ANCHOR) {
        val on = reached(STEP_TURN_ON, 4)
        if (settingsInWidgets) {
            SwitchesPicture(payments = false, lock = on, lockModifier = Modifier.anchor(SECURITY))
        } else {
            PaymentCaptureSectionContent(enabled = false, onChange = {})
            Box(Modifier.anchor(SECURITY)) { SecuritySectionContent(enabled = on, canLock = true, onChange = {}) }
        }
    }
    Over(step == STEP_ASKS) { AmountStage(EditorMode.EXPENSE, LEFT_AMOUNT, accounts.card) }
    // Away from Finora for a while, then back.
    Over(during(STEP_ASKS, 1) && !reached(STEP_ASKS, 2)) { PhoneHome() }
    Over(during(STEP_ASKS, 2) && !reached(STEP_ASKS, 4)) { LockScreen(onUnlock = {}) }
    val turningOn = step == STEP_TURN_ON
    UnlockPrompt(
        open = (during(STEP_TURN_ON, 2) && !reached(STEP_TURN_ON, 4)) || (during(STEP_ASKS, 3) && !reached(STEP_ASKS, 4)),
        title = stringResource(if (turningOn) R.string.app_lock_turn_on_title else R.string.app_lock_prompt_title),
        text = stringResource(R.string.app_lock_help),
    )
}
