package com.yehor.finora.ui.guide.scenes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.display.Wordmark
import com.yehor.finora.designsystem.component.layout.BlurScope
import com.yehor.finora.designsystem.component.layout.blurSource
import com.yehor.finora.designsystem.component.layout.pageBackground
import com.yehor.finora.designsystem.component.menu.MoreButton
import com.yehor.finora.designsystem.component.navigation.AddFab
import com.yehor.finora.designsystem.component.navigation.BarAction
import com.yehor.finora.designsystem.component.navigation.BarState
import com.yehor.finora.designsystem.component.navigation.FabMode
import com.yehor.finora.designsystem.component.navigation.FinoraNavBar
import com.yehor.finora.designsystem.component.navigation.SpeedDialItem
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.component.navigation.barRoom
import com.yehor.finora.designsystem.component.navigation.rememberBarState
import com.yehor.finora.designsystem.component.navigation.endsAtBar
import com.yehor.finora.designsystem.component.navigation.underBar
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.pageGap
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.money.Money
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.KEYPAD_ANCHOR
import com.yehor.finora.ui.guide.stage.unlessStill
import com.yehor.finora.ui.navigation.NavTransitions
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.navigation.navBarItems
import com.yehor.finora.ui.operations.AccountSelectorPill
import com.yehor.finora.ui.operations.AmountCalculatorState
import com.yehor.finora.ui.operations.CalculatorToggle
import com.yehor.finora.ui.operations.EditorAmount
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.operations.EditorTopBar
import com.yehor.finora.ui.operations.NumberPad
import com.yehor.finora.ui.operations.QuickAmountRow
import kotlinx.coroutines.delay

/*
 * Parts of the app for the drawn phone, assembled from the real components. A chapter's picture places them and marks
 * what the marker touches; it never copies a component that exists.
 */

/** A typed letter follows the one before it at this pace. */
private const val TYPE_MS = 110L

/** The anchor of [tab] in the bar that [TabScreen] draws. */
internal fun tabAnchor(tab: Tab): String = "tab:${tab.name}"

/** The anchor of the add button that [TabScreen] draws. */
internal const val FAB_ANCHOR = "fab"

/** False inside [SceneTabs], which draws one bar for all of its tabs. */
private val LocalOwnTabBar = compositionLocalOf { true }

/**
 * The app's tabs with one bar between them, for a picture that goes from tab to tab: the bar's green pill travels as it
 * does in the app, and [content] draws the screen of the open [tab]. A change fades as after a tap on the bar, or slides
 * to the left when the tab was [swiped] away.
 */
@Composable
internal fun GuideScene.SceneTabs(tab: Tab, swiped: Boolean = false, menu: Tab? = null, content: @Composable (Tab) -> Unit) {
    val kind = if (swiped) NavTransitions.Kind.SLIDE_FROM_END else NavTransitions.Kind.CROSSFADE
    BlurScope {
        Box(Modifier.fillMaxSize()) {
            // One state for the page and the bar, so the page steps back under the menu as in the app.
            val bar = rememberBarState()
            AnimatedContent(
                tab,
                transitionSpec = {
                    unlessStill(NavTransitions.transform(kind, reduceMotion = false))
                },
                label = "sceneTab",
            ) { shown ->
                CompositionLocalProvider(LocalOwnTabBar provides false, LocalSceneBar provides bar) { content(shown) }
            }
            TabBar(tab, menu, bar)
        }
    }
}

/** The bar state of [SceneTabs], or null on a screen with its own bar. */
private val LocalSceneBar = compositionLocalOf<BarState?> { null }

/** The bar of a screen that has its own blurs it; inside [SceneTabs] the one bar of all of them does. */
@Composable
private fun OwnBlurScope(content: @Composable () -> Unit) = if (LocalOwnTabBar.current) BlurScope(content) else content()

/**
 * One of the four tabs: its title (the wordmark on Home), round [actions], the [content] below and the tab bar.
 * [fab] is the add button's label, [dial] what it opens while [dialOpen]. The content runs behind the bar, as in the app.
 */
@Composable
internal fun GuideScene.TabScreen(
    tab: Tab,
    actions: @Composable RowScope.() -> Unit = {},
    fab: String? = null,
    dial: List<SpeedDialItem>? = null,
    dialOpen: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val bar = LocalSceneBar.current ?: rememberBarState()
    OwnBlurScope {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().blurSource().underBar(bar).endsAtBar().padding(horizontal = pageMargin),
                verticalArrangement = Arrangement.spacedBy(pageGap),
            ) {
                Row(Modifier.fillMaxWidth().padding(top = FinoraSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (tab == Tab.DASHBOARD) {
                            Wordmark()
                        } else {
                            Text(
                                stringResource(tab.label),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    actions()
                }
                content()
            }
            if (LocalOwnTabBar.current) TabBar(tab, state = bar)
            if (fab != null) {
                AddFab(FabMode.EXTENDED, dialOpen, {}, fab, dial, Modifier.underStatusBar(), bar = bar)
                StandIn(
                    FAB_ANCHOR,
                    Modifier.align(Alignment.BottomEnd).padding(end = pageMargin, bottom = MaterialTheme.barRoom.buttonBottom).size(MaterialTheme.barRoom.buttonHeight),
                )
            }
        }
    }
}

/** The round buttons beside a title. */
@Composable
internal fun RoundActions(vararg icons: ImageVector) = icons.forEach {
    if (it == AppIcons.More) MoreButton(null) {} else RoundIconButton(it, null, {})
}

/**
 * An unseen stand-in for a part of a real component that cannot be marked itself. Its [modifier] puts it where that part
 * is, and the marker goes there.
 */
@Composable
internal fun GuideScene.StandIn(anchor: String, modifier: Modifier) = Spacer(modifier.anchor(anchor))

/** Lets what fills the picture fill the status bar above it too: the dimming under the open add button. */
internal fun Modifier.underStatusBar() = layout { measurable, constraints ->
    val bar = Dimens.Guide.PhoneStatusBarHeight.roundToPx()
    val placeable = measurable.measure(constraints.copy(maxHeight = constraints.maxHeight + bar))
    layout(placeable.width, constraints.maxHeight) { placeable.place(0, -bar) }
}

@Composable
internal fun GuideScene.TabBar(selected: Tab, menu: Tab? = null, state: BarState = rememberBarState()) {
    // As if [menu]'s tab were held: a bar that raises actions grows into them.
    LaunchedEffect(menu) { if (menu != null) state.hold.begin(menu.ordinal) else state.hold.end() }
    // The words on the drawn rows; nothing on the drawn phone is picked.
    val entries = listOf(
        BarAction(stringResource(R.string.transaction_kind_expense), AppIcons.Expense) {},
        BarAction(stringResource(R.string.transaction_kind_income), AppIcons.Income) {},
        BarAction(stringResource(R.string.transaction_kind_transfer), AppIcons.Transfer) {},
    )
    // Home's rows are there also when closed, so the glass has them while it closes.
    val items = navBarItems(mapOf(Tab.DASHBOARD to entries))
    Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        FinoraNavBar(items, selected.ordinal, {}, state = state, tabModifier = { Modifier.anchor(tabAnchor(Tab.entries[it])) })
    }
}

/** A screen opened from "More" or a row: the back button and [title], then the [content]. */
@Composable
internal fun SubScreen(title: String, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().pageBackground()) {
        TopBar(title, onBack = {}, actions = actions)
        Column(
            Modifier.fillMaxWidth().padding(horizontal = pageMargin, vertical = FinoraSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(pageGap),
            content = content,
        )
    }
}

/** A bottom sheet over the screen while [open], with an optional [title]. Place it last in the picture. */
@Composable
internal fun GuideScene.SceneSheet(open: Boolean, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(
        open,
        enter = unlessStill(fadeIn(FinoraMotion.scrimIn())),
        exit = unlessStill(fadeOut(FinoraMotion.editorExit())),
    ) {
        SceneScrim()
    }
    AnimatedVisibility(
        open,
        enter = unlessStill(slideInVertically(FinoraMotion.editorEnter()) { it }),
        exit = unlessStill(slideOutVertically(FinoraMotion.editorExit()) { it }),
    ) {
        Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(FinoraShape.sheetTop)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = FinoraSpacing.xl)
                    .padding(bottom = FinoraSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
            ) {
                Box(
                    Modifier
                        .padding(top = FinoraSpacing.md)
                        .size(Dimens.Guide.SheetHandleWidth, Dimens.Guide.SheetHandleHeight)
                        .clip(PillShape)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                        .align(Alignment.CenterHorizontally),
                )
                if (title != null) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                }
                content()
            }
        }
    }
}

/** Dims the screen behind a sheet or a dialog. */
@Composable
internal fun SceneScrim() {
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = FinoraAlpha.SCRIM)
    Box(
        Modifier.fillMaxSize().drawBehind {
            // The picture starts below the status bar; the dimming covers that as well, as on a real phone.
            val bar = Dimens.Guide.PhoneStatusBarHeight.toPx()
            drawRect(scrim, Offset(0f, -bar), Size(size.width, size.height + bar))
        },
    )
}

/** Shows [content] while [visible]: it opens in place, or is simply there when the scene is still. */
@Composable
internal fun GuideScene.Appear(visible: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible,
        modifier,
        enter = unlessStill(FinoraMotion.expandIn(reduceMotion = false)),
        exit = unlessStill(FinoraMotion.collapseOut(reduceMotion = false)),
    ) { content() }
}

/** One full-screen moment of the picture over another: fades in while [visible] and covers what is below it. */
@Composable
internal fun GuideScene.Over(visible: Boolean, content: @Composable BoxScope.() -> Unit) {
    AnimatedVisibility(
        visible,
        enter = unlessStill(fadeIn(FinoraMotion.fade())),
        exit = unlessStill(fadeOut(FinoraMotion.fade())),
    ) {
        Box(Modifier.fillMaxSize().pageBackground(), content = content)
    }
}

/** [text] as it is being typed from the moment [started]; empty before it, whole at once when the scene is still. */
@Composable
internal fun GuideScene.typed(text: String, started: Boolean): String {
    var count by remember(text) { mutableIntStateOf(0) }
    LaunchedEffect(text, started, still) {
        count = if (started && still) text.length else 0
        while (started && count < text.length) {
            delay(TYPE_MS)
            count++
        }
    }
    return if (started && still) text else text.take(count)
}

/** The amount keypad; [com.yehor.finora.ui.guide.stage.key] taps its keys. With [calculator] it has the signs as well. */
@Composable
internal fun GuideScene.SceneKeypad(anchor: String = KEYPAD_ANCHOR, calculator: Boolean = false) {
    NumberPad(
        decimalLabel = sampleSymbols().decimalSeparator.toString(),
        decimalEnabled = true,
        onKey = {},
        onClear = {},
        modifier = Modifier.anchor(anchor),
        keyHeight = Dimens.Guide.SceneKeyHeight,
        calculator = calculator,
    )
}

/** The button of the closed calculator: the app always has it beside the quick amounts. */
@Composable
internal fun CalculatorButton() = CalculatorToggle(remember { AmountCalculatorState.initial() }, "", {})

/** Anchors of [AmountStage]. */
internal const val EDITOR_NEXT_ANCHOR = "editor:next"
internal const val EDITOR_ACCOUNT_ANCHOR = "editor:account"
internal const val EDITOR_KINDS_ANCHOR = "editor:kinds"

/** The first stage of the transaction form: the kind, the [amount] (digits as typed), the account and the keypad. */
@Composable
internal fun GuideScene.AmountStage(
    mode: EditorMode,
    amount: String,
    account: Account,
    modifier: Modifier = Modifier,
    balance: Money = money(CARD_BALANCE),
    cta: String = stringResource(R.string.editor_next),
    /** Above the amount: the line with what is typed into the calculator. */
    expression: (@Composable () -> Unit)? = null,
    /** False while the calculator is open: the quick amounts step aside for it. */
    quickAmounts: Boolean = true,
    /** Beside the quick amounts, where the calculator button is. */
    quickTrailing: @Composable () -> Unit = { CalculatorButton() },
    /** Instead of the keypad, for the calculator. */
    pad: @Composable () -> Unit = { SceneKeypad() },
) {
    val symbols = sampleSymbols()
    Column(
        modifier
            .fillMaxSize()
            .pageBackground()
            .padding(horizontal = FinoraSpacing.lg)
            .padding(top = FinoraSpacing.sm, bottom = FinoraSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        Box(Modifier.fillMaxWidth().anchor(EDITOR_KINDS_ANCHOR)) {
            EditorTopBar(mode, isEdit = false, {}, {}, null, {})
        }
        Spacer(Modifier.weight(1f))
        expression?.invoke()
        EditorAmount(
            sign = when (mode) {
                EditorMode.EXPENSE -> "−"
                EditorMode.INCOME -> "+"
                EditorMode.TRANSFER -> ""
            },
            amountText = amount,
            currencySymbol = account.currency.symbol,
            symbols = symbols,
            isError = false,
        )
        AccountSelectorPill(account, balance, symbols, {}, Modifier.anchor(EDITOR_ACCOUNT_ANCHOR))
        Spacer(Modifier.weight(1f))
        QuickAmountRow(amount, account.currency.symbol, {}, showAmountPills = quickAmounts, trailing = quickTrailing)
        pad()
        PrimaryButton(cta, {}, Modifier.anchor(EDITOR_NEXT_ANCHOR))
    }
}

/** A gap in the picture that pushes what follows to the bottom of the screen. */
@Composable
internal fun ColumnScope.Push() = Spacer(Modifier.weight(1f))

/** Marks the first category of a `RecentCategoriesRow`. */
@Composable
internal fun GuideScene.FirstRecentAnchor(name: String) =
    StandIn(name, Modifier.padding(top = Dimens.Guide.RecentTop).size(Dimens.Guide.RecentItem))
