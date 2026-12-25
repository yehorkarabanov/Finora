package com.yehor.finora.ui.guide.scenes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.domain.capture.PaymentSuggestion
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.ui.guide.stage.Beat
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.shellSnackbarBottom
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.payments.PaymentPopupContent
import com.yehor.finora.ui.settings.PaymentCaptureSectionContent
import com.yehor.finora.ui.settings.PaymentSetupContent
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private const val OFFER = "offer"
private const val SAVE = "save"
private const val DONE = "done"
private const val SECTION = "section"
private const val SETUP = "setup"

/** Where the switch is in its section, as parts of the section's size. */
private const val SWITCH_X = 0.88f
private const val SWITCH_Y = 0.68f

/** What is tapped in the setup sheet, as a part of its height: access to notifications, then Finora's own ones. */
private const val ACCESS_Y = 0.36f
private const val NOTIFY_Y = 0.67f

/** The payment: how much, and when, by the clock of the drawn phone. */
private const val PAID = "24.30"
private const val PAID_HOUR = 9
private const val PAID_MINUTE = 41

private const val STEP_OFFER = 0
private const val STEP_SAVE = 1
private const val STEP_TURN_ON = 2

/** A payment by phone: Finora offers it, its form is filled in already, and where all this is turned on. */
internal val PaymentsChapter = GuideChapter(
    topic = GuideTopic.PAYMENTS,
    title = R.string.guide_payments_title,
    summary = R.string.guide_payments_summary,
    icon = AppIcons.Merchant,
    steps = listOf(
        GuideStep(R.string.guide_payments_1_title, R.string.guide_payments_1_text, beats = listOf(wait(700), wait(1_500))),
        GuideStep(R.string.guide_payments_2_title, R.string.guide_payments_2_text, beats = listOf(tap(OFFER), wait(2_200), tap(SAVE))),
        GuideStep(
            R.string.guide_payments_3_title,
            R.string.guide_payments_3_text,
            labels = listOf(R.string.payments_section),
            beats = listOf(
                Beat.Tap(SECTION, SWITCH_X, SWITCH_Y),
                wait(1_200),
                Beat.Tap(SETUP, y = ACCESS_Y),
                Beat.Tap(SETUP, y = NOTIFY_Y),
                tap(DONE),
            ),
        ),
    ),
    action = GuideAction.SETTINGS,
    picture = { PaymentsPicture() },
)

@Composable
private fun GuideScene.PaymentsPicture() {
    val accounts = sampleAccounts()
    val shop = stringResource(R.string.guide_sample_supermarket)
    val category = sampleCategory("groceries")
    HomeTab(
        sampleRecent(accounts),
        added = sampleEntry(9, shop, category, accounts.card, PAID, hour = PAID_HOUR, minute = PAID_MINUTE),
        addedShown = reached(STEP_SAVE, 3),
        spent = if (reached(STEP_SAVE, 3)) money(PAID).amountMinor else 0,
    )
    val offered = reached(STEP_OFFER, 2) && !reached(STEP_SAVE, 1)
    SlideIn(offered, Alignment.BottomCenter, Modifier.padding(bottom = shellSnackbarBottom(fabBound = false))) { Offer(shop) }
    SlideIn(during(STEP_OFFER, 1), Alignment.TopCenter) { WalletNotification(shop) }

    val formOpen = during(STEP_SAVE, 1) && !reached(STEP_SAVE, 3)
    Over(formOpen) { AmountStage(EditorMode.EXPENSE, PAID, accounts.card, money("1240")) }
    SceneSheet(open = formOpen, title = stringResource(R.string.editor_details)) { FilledIn(accounts, shop) }

    Over(step == STEP_TURN_ON) { SettingsWith {
            Box(Modifier.anchor(SECTION)) { PaymentCaptureSectionContent(enabled = reached(STEP_TURN_ON, 5), onChange = {}) }
        } }
    SceneSheet(open = during(STEP_TURN_ON, 1) && !reached(STEP_TURN_ON, 5)) {
        Setup(hasAccess = reached(STEP_TURN_ON, 3), canNotify = reached(STEP_TURN_ON, 4))
    }
}

/** A card that comes in from the edge it is [at], over whatever is there: `FinoraPopup` without the timer that closes it. */
@Composable
private fun GuideScene.SlideIn(visible: Boolean, at: Alignment, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val from = if (at == Alignment.TopCenter) -1 else 1
    Box(Modifier.fillMaxSize(), at) {
        AnimatedVisibility(
            visible,
            modifier,
            enter = if (still) EnterTransition.None else slideInVertically(FinoraMotion.settle()) { from * it / 2 } + fadeIn(FinoraMotion.fade()),
            exit = if (still) ExitTransition.None else slideOutVertically(FinoraMotion.settle()) { from * it / 2 } + fadeOut(FinoraMotion.reducedFade()),
        ) {
            val shape = FinoraShape.lg
            Surface(
                Modifier.padding(FinoraSpacing.md).fillMaxWidth().border(hairline(MaterialTheme.finance.isDark), shape),
                shape = shape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = FinoraSpacing.sm,
                content = content,
            )
        }
    }
}

/** What the phone shows after a payment, as a wallet writes it: the shop, the amount and the card. */
@Composable
private fun WalletNotification(shop: String) {
    ListRow(
        icon = { RoundIcon(IconCatalog.get("wallet"), MaterialTheme.colorScheme.onSurfaceVariant) },
        title = shop,
        subtitle = "${money(PAID).format()} · Visa ••1234",
        trailing = {
            Text(
                stringResource(R.string.guide_sample_wallet),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        titleWeight = FontWeight.SemiBold,
    )
}

/** Finora's offer over the tab bar. A tap on it opens the form. */
@Composable
private fun GuideScene.Offer(shop: String) {
    val paidAt = LocalDate.now().atTime(PAID_HOUR, PAID_MINUTE).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val payment = PaymentSuggestion("1", "wallet", money(PAID), shop, card = null, TransactionKind.EXPENSE, paidAt)
    Box(Modifier.anchor(OFFER)) { PaymentPopupContent(listOf(payment), onOpen = {}, onOpenAll = {}, onClose = {}) }
}

/** The details of the form as they open: everything the payment told, and the account and category of the last time. */
@Composable
private fun GuideScene.FilledIn(accounts: SampleAccounts, shop: String) {
    ExpenseDetailsCard(accounts.card, "1240", sampleCategory("groceries"), shop, after = "1215.70", time = LocalTime.of(PAID_HOUR, PAID_MINUTE))
    PrimaryButton(stringResource(R.string.editor_save_expense), {}, Modifier.anchor(SAVE))
}

/** What Android has to allow before the switch stays on. */
@Composable
private fun GuideScene.Setup(hasAccess: Boolean, canNotify: Boolean) {
    Box(Modifier.anchor(SETUP)) {
        PaymentSetupContent(hasAccess, canNotify, onGiveAccess = {}, onAllowRestricted = {}, onAllowNotifications = {}, onDone = {})
        // The button cannot be marked: this stands where it is.
        Spacer(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = FinoraSpacing.lg)
                .fillMaxWidth()
                .height(FinoraSize.button)
                .anchor(DONE),
        )
    }
}
