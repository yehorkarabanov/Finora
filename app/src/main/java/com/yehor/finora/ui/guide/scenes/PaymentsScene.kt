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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.shellSnackbarBottom
import com.yehor.finora.ui.operations.AccountShelfRow
import com.yehor.finora.ui.operations.CategoryShelfRow
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.operations.ShelfIcon
import com.yehor.finora.ui.operations.ShelfRow
import com.yehor.finora.ui.operations.ShelfValue
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val OFFER = "offer"
private const val SAVE = "save"
private const val SWITCH = "switch"
private const val ACCESS = "access"
private const val NOTIFY = "notify"
private const val DONE = "done"

/** The payment: how much, and when, by the clock of the drawn phone. */
private const val PAID = "24.30"
private const val PAID_HOUR = 9
private const val PAID_MINUTE = 41

private const val STEP_OFFER = 0
private const val STEP_SAVE = 1
private const val STEP_TURN_ON = 2

/**
 * A payment by phone: Finora offers it, its form is filled in already, and where all this is turned on.
 *
 * Belongs to pull request #126 (`feat/wallet-suggestions`), which needs #123 and #124 first. When it merges:
 * - replace every `guide_soon_*` label here with the app's own (the end of strings_guide.xml says which) and delete them;
 * - [Offer]: put `PaymentPopupContent` with one payment into it, and `FinoraPopup`'s card around it if that can be had
 *   without its timer (it closes itself after 8 seconds);
 * - [PaymentsCard] and [Setup]: use `PaymentCaptureSectionContent` and `PaymentSetupContent`. The latter also explains the
 *   "restricted settings" of Android in small print, which is left out here;
 * - check that "Google Pay" is still right under "Currency" in Settings, that a filled-in form still opens on its details,
 *   and that the offer is still a tap on the card, without a button of its own.
 */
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
            beats = listOf(tap(SWITCH), wait(1_200), tap(ACCESS), tap(NOTIFY), tap(DONE)),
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
    )
    val offered = reached(STEP_OFFER, 2) && !reached(STEP_SAVE, 1)
    SlideIn(offered, Alignment.BottomCenter, Modifier.padding(bottom = shellSnackbarBottom(fabBound = false))) { Offer(shop) }
    SlideIn(during(STEP_OFFER, 1), Alignment.TopCenter) { WalletNotification(shop) }

    val formOpen = during(STEP_SAVE, 1) && !reached(STEP_SAVE, 3)
    Over(formOpen) { AmountStage(EditorMode.EXPENSE, PAID, accounts.card, money("1240")) }
    SceneSheet(open = formOpen, title = stringResource(R.string.editor_details)) { FilledIn(accounts, shop) }

    Over(step == STEP_TURN_ON) { SettingsWith { PaymentsCard(on = reached(STEP_TURN_ON, 5)) } }
    SceneSheet(open = during(STEP_TURN_ON, 1) && !reached(STEP_TURN_ON, 5), title = stringResource(R.string.guide_soon_payments_setup_title)) {
        Setup(hasAccess = reached(STEP_TURN_ON, 3), canNotify = reached(STEP_TURN_ON, 4))
    }
}

/** A card that comes in from the edge it is [at], over whatever is there. */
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
    ListRow(
        icon = { RoundIcon(AppIcons.Merchant, MaterialTheme.colorScheme.primary) },
        title = shop,
        subtitle = stringResource(R.string.guide_soon_payments_ask_expense),
        trailing = {
            AmountText((-money(PAID)).format(), AmountStyle, MaterialTheme.finance.expense, animate = false)
            RoundIconButton(AppIcons.Close, null, {}, contained = false)
        },
        modifier = Modifier.anchor(OFFER),
        titleWeight = FontWeight.SemiBold,
        subtitleColor = MaterialTheme.colorScheme.primary,
    )
}

/** The details of the form as they open: everything the payment told, and the account and category of the last time. */
@Composable
private fun GuideScene.FilledIn(accounts: SampleAccounts, shop: String) {
    val category = sampleCategory("groceries")
    val time = LocalTime.of(PAID_HOUR, PAID_MINUTE).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    GroupedCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        AccountShelfRow(
            stringResource(R.string.transaction_form_account),
            accounts.card,
            money("1240"),
            sampleSymbols(),
            supporting = null,
            supportingIsError = false,
            onClick = {},
        )
        CategoryShelfRow(CategoryTree(listOf(category)), CategoryType.EXPENSE, category.id, showUncategorized = false, showError = false, onClick = {})
        ShelfRow({ ShelfIcon(AppIcons.Calendar) }, stringResource(R.string.transaction_form_date), {}, trailing = {
            ShelfValue(stringResource(R.string.transactions_day_today) + ", " + time)
        })
        ShelfRow({ ShelfIcon(AppIcons.Edit) }, stringResource(R.string.transaction_form_merchant_description), {}, trailing = { ShelfValue(shop) })
    }
    PrimaryButton(stringResource(R.string.editor_save_expense), {}, Modifier.anchor(SAVE))
}

@Composable
private fun GuideScene.PaymentsCard(on: Boolean) {
    SampleSection(stringResource(R.string.guide_soon_payments_section)) {
        GroupedCard(Modifier.fillMaxWidth().anchor(SWITCH)) {
            SwitchRow(
                stringResource(R.string.guide_soon_payments_switch),
                checked = on,
                onCheckedChange = {},
                subtitle = stringResource(R.string.guide_soon_payments_switch_help),
            )
        }
    }
}

/** What Android has to allow before the switch stays on. */
@Composable
private fun GuideScene.Setup(hasAccess: Boolean, canNotify: Boolean) {
    Text(
        stringResource(R.string.guide_soon_payments_setup_text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    GroupedCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        SetupStep(R.string.guide_soon_payments_setup_access, R.string.guide_soon_payments_setup_access_help, hasAccess, Modifier.anchor(ACCESS))
        FinoraDivider(start = ListRowInset, end = ListRowInset)
        if (!hasAccess) {
            SetupStep(R.string.guide_soon_payments_setup_restricted, R.string.guide_soon_payments_setup_restricted_help, done = false)
            FinoraDivider(start = ListRowInset, end = ListRowInset)
        }
        SetupStep(R.string.guide_soon_payments_setup_notify, R.string.guide_soon_payments_setup_notify_help, canNotify, Modifier.anchor(NOTIFY))
    }
    PrimaryButton(stringResource(R.string.guide_soon_payments_setup_done), {}, Modifier.anchor(DONE))
}

@Composable
private fun SetupStep(title: Int, help: Int, done: Boolean, modifier: Modifier = Modifier) {
    NavigationRow(
        if (done) AppIcons.Success else AppIcons.Settings,
        stringResource(title),
        {},
        modifier,
        subtitle = stringResource(if (done) R.string.guide_soon_payments_setup_allowed else help),
        tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        trailingIcon = if (done) AppIcons.Check else AppIcons.OpenExternal,
    )
}
