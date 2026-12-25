package com.yehor.finora.ui.guide.scenes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.guide.PhoneStatusBarHeight
import com.yehor.finora.designsystem.component.navigation.AddFab
import com.yehor.finora.designsystem.component.navigation.AddFabBottomOffsetDp
import com.yehor.finora.designsystem.component.navigation.AddFabHeightDp
import com.yehor.finora.designsystem.component.navigation.FabMode
import com.yehor.finora.designsystem.component.navigation.FinoraNavBar
import com.yehor.finora.designsystem.component.navigation.NavBarItem
import com.yehor.finora.designsystem.component.navigation.SpeedDialItem
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.WordmarkStyle
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.money.Money
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.KEYPAD_ANCHOR
import com.yehor.finora.ui.navigation.NavTransitions
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.operations.AccountSelectorPill
import com.yehor.finora.ui.operations.AmountCalculatorState
import com.yehor.finora.ui.operations.CalculatorToggle
import com.yehor.finora.ui.operations.EditorAmount
import com.yehor.finora.ui.operations.EditorHeaderRow
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.operations.NumberPad
import com.yehor.finora.ui.operations.QuickAmountRow
import kotlinx.coroutines.delay

/*
 * Parts of the app for the drawn phone, assembled from the real components. A chapter's picture places them and marks
 * what the marker touches; it never copies a component that exists.
 */

/** Keys of the drawn keypad: the smallest the app itself uses, so an amount and its button fit below each other. */
internal val SceneKeyHeight = 52.dp

/** The grab handle of a drawn sheet. */
private val HandleWidth = 32.dp

/** The grab handle of a drawn sheet. */
private val HandleHeight = 4.dp

/** How much wider the open tab is than the others; the bar itself grows it the same way. */
private const val OPEN_TAB_WEIGHT = 2.1f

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
internal fun GuideScene.SceneTabs(tab: Tab, swiped: Boolean = false, content: @Composable (Tab) -> Unit) {
    val kind = if (swiped) NavTransitions.Kind.SLIDE_FROM_END else NavTransitions.Kind.CROSSFADE
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            tab,
            transitionSpec = {
                if (still) EnterTransition.None togetherWith ExitTransition.None else NavTransitions.transform(kind, reduceMotion = false)
            },
            label = "sceneTab",
        ) { shown ->
            CompositionLocalProvider(LocalOwnTabBar provides false) { content(shown) }
        }
        TabBar(tab)
    }
}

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
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = FinoraSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg),
        ) {
            Row(Modifier.fillMaxWidth().padding(top = FinoraSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                val home = tab == Tab.DASHBOARD
                Text(
                    if (home) stringResource(R.string.app_name).uppercase() else stringResource(tab.label),
                    style = if (home) WordmarkStyle else MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                actions()
            }
            content()
        }
        if (LocalOwnTabBar.current) TabBar(tab)
        if (fab != null) {
            AddFab(FabMode.EXTENDED, dialOpen, {}, fab, dial, Modifier.underStatusBar())
            // The button itself cannot be marked: this stands where it is.
            Spacer(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = FinoraSpacing.xl, bottom = AddFabBottomOffsetDp.dp)
                    .size(AddFabHeightDp.dp)
                    .anchor(FAB_ANCHOR),
            )
        }
    }
}

/** Lets what fills the picture fill the status bar above it too: the dimming under the open add button. */
internal fun Modifier.underStatusBar() = layout { measurable, constraints ->
    val bar = PhoneStatusBarHeight.roundToPx()
    val placeable = measurable.measure(constraints.copy(maxHeight = constraints.maxHeight + bar))
    layout(placeable.width, constraints.maxHeight) { placeable.place(0, -bar) }
}

@Composable
internal fun GuideScene.TabBar(selected: Tab) {
    Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        val items = Tab.entries.map { NavBarItem(stringResource(it.shortLabel), stringResource(it.label), it.icon, it.selectedIcon) }
        FinoraNavBar(items, selected.ordinal, {})
        // The bar's tabs cannot be marked one by one: these stand where they are.
        Row(Modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.xxl).padding(bottom = FinoraSpacing.lg)) {
            Tab.entries.forEach {
                Spacer(Modifier.weight(if (it == selected) OPEN_TAB_WEIGHT else 1f).height(NavBarHeight).anchor(tabAnchor(it)))
            }
        }
    }
}

/** Height of the floating tab bar. */
private val NavBarHeight = 56.dp

/** A screen opened from "More" or a row: the back button and [title], then the [content]. */
@Composable
internal fun SubScreen(title: String, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(start = FinoraSpacing.md, end = FinoraSpacing.md, top = FinoraSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(AppIcons.Back, null, {})
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = FinoraSpacing.sm),
            )
            actions()
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.xl, vertical = FinoraSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg),
            content = content,
        )
    }
}

/** A bottom sheet over the screen while [open], with an optional [title]. Place it last in the picture. */
@Composable
internal fun GuideScene.SceneSheet(open: Boolean, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val still = still
    AnimatedVisibility(
        open,
        enter = if (still) EnterTransition.None else fadeIn(FinoraMotion.scrimIn()),
        exit = if (still) ExitTransition.None else fadeOut(FinoraMotion.editorExit()),
    ) {
        SceneScrim()
    }
    AnimatedVisibility(
        open,
        enter = if (still) EnterTransition.None else slideInVertically(FinoraMotion.editorEnter()) { it },
        exit = if (still) ExitTransition.None else slideOutVertically(FinoraMotion.editorExit()) { it },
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
                        .size(HandleWidth, HandleHeight)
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
            val bar = PhoneStatusBarHeight.toPx()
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
        enter = if (still) EnterTransition.None else FinoraMotion.expandIn(reduceMotion = false),
        exit = if (still) ExitTransition.None else FinoraMotion.collapseOut(reduceMotion = false),
    ) { content() }
}

/** One full-screen moment of the picture over another: fades in while [visible] and covers what is below it. */
@Composable
internal fun GuideScene.Over(visible: Boolean, content: @Composable BoxScope.() -> Unit) {
    AnimatedVisibility(
        visible,
        enter = if (still) EnterTransition.None else fadeIn(FinoraMotion.fade()),
        exit = if (still) ExitTransition.None else fadeOut(FinoraMotion.fade()),
    ) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), content = content)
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

/** The amount keypad; [com.yehor.finora.ui.guide.stage.key] taps its keys. */
@Composable
internal fun GuideScene.SceneKeypad(modifier: Modifier = Modifier) {
    NumberPad(
        decimalLabel = sampleSymbols().decimalSeparator.toString(),
        decimalEnabled = true,
        onKey = {},
        onClear = {},
        modifier = modifier.anchor(KEYPAD_ANCHOR),
        keyHeight = SceneKeyHeight,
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
    balance: Money,
    modifier: Modifier = Modifier,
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
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = FinoraSpacing.lg)
            .padding(top = FinoraSpacing.sm, bottom = FinoraSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        Box(Modifier.fillMaxWidth().anchor(EDITOR_KINDS_ANCHOR)) {
            EditorHeaderRow(
                tabs = listOf(R.string.transaction_kind_expense, R.string.transaction_kind_income, R.string.transaction_kind_transfer)
                    .map { stringResource(it) },
                selected = mode.ordinal,
                locked = false,
                onSelect = {},
                onClose = {},
                menu = null,
            )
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

/** Marks the first category of a `RecentCategoriesRow`, which has no way to mark its items: this stands where it is. */
@Composable
internal fun GuideScene.FirstRecentAnchor(name: String) =
    Spacer(Modifier.padding(top = RecentTop).size(RecentItem).anchor(name))

/** How far the icons of `RecentCategoriesRow` are below its top: its gap, its label and the gap under it. */
private val RecentTop = 40.dp

/** The room of one category in `RecentCategoriesRow`. */
private val RecentItem = 68.dp
