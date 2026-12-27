package com.yehor.finora.designsystem.icon

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/**
 * The only source of UI-chrome icons. Call sites never use [MaterialSymbols] directly.
 *
 * Rules: line icons only, filled only for the selected tab; one icon per concept.
 * User-content icons (categories, accounts) live in [IconCatalog] and have the same style.
 */
object AppIcons {
    // Navigation and actions
    val Back: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.ArrowBack.drawn
    val Close: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Close.drawn
    val Add: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Add.drawn
    val Remove: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Remove.drawn
    val AddCircle: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.AddCircle.drawn
    val Edit: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Edit.drawn
    val Delete: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Delete.drawn
    val Duplicate: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.ContentCopy.drawn
    val More: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.MoreVert.drawn
    val Export: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Download.drawn
    val Backspace: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Backspace.drawn
    val Calculator: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Calculate.drawn
    val Share: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Share.drawn
    val Paste: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.ContentPaste.drawn

    // Search, filter, sort
    val Search: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Search.drawn
    val SearchEmpty: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.SearchOff.drawn
    val Sort: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.SwapVert.drawn
    val Filter: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.FilterList.drawn
    val SwapVertical: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.SwapVert.drawn

    // Concepts
    val Calendar: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.CalendarMonth.drawn
    val Time: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Schedule.drawn
    val Account: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.AccountBalanceWallet.drawn
    val Cloud: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Cloud.drawn
    val Archive: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Archive.drawn
    val Category: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Category.drawn
    val Tag: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Sell.drawn
    val People: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Group.drawn
    val AddPeople: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.GroupAdd.drawn
    val Event: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Celebration.drawn
    val Ai: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.AutoAwesome.drawn

    /** Several accounts paying one bill: where it starts, in the form and in lists. */
    val Linked: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Link.drawn
    val Merchant: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Storefront.drawn
    val Receipt: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.ReceiptLong.drawn

    // Transaction kinds: Income = money in (down), Expense = money out (up)
    val Income: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.ArrowDownward.drawn
    val Expense: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.ArrowUpward.drawn
    val Transfer: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.SwapHoriz.drawn
    val Reorder: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.SwapVert.drawn
    val DragHandle: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.DragHandle.drawn
    val TransferDirection: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.ArrowRightAlt.drawn
    val Recurring: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Repeat.drawn
    val Pause: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Pause.drawn
    val Resume: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.PlayArrow.drawn
    val SkipNext: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.SkipNext.drawn

    // Disclosure
    val Expand: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.KeyboardArrowDown.drawn
    val Collapse: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.KeyboardArrowUp.drawn
    val Dropdown: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.ArrowDropDown.drawn
    val Next: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.KeyboardArrowRight.drawn
    val Previous: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.KeyboardArrowLeft.drawn

    // Status
    val Check: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Check.drawn
    val Success: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.CheckCircle.drawn
    val Warning: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Warning.drawn
    val Error: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Error.drawn
    val Help: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Help.drawn
    val Lock: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Lock.drawn
    val Unlock: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.LockOpen.drawn

    // Settings
    val Style: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Dashboard.drawn
    val Theme: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Palette.drawn
    val ThemeSystem: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.BrightnessAuto.drawn
    val ThemeLight: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.LightMode.drawn
    val ThemeDark: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.DarkMode.drawn
    val Language: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Language.drawn
    val Currency: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.CurrencyExchange.drawn
    val Settings: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Settings.drawn
    val Data: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Storage.drawn
    val Info: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Info.drawn
    val Update: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.MobileArrowDown.drawn
    val Refresh: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Refresh.drawn
    val Feedback: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.ChatBubble.drawn
    val Bug: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.BugReport.drawn
    val Idea: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Lightbulb.drawn
    val OpenExternal: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.OpenInNew.drawn

    // Bottom navigation: the selected tab is filled. Statistics and More have no separate filled shape.
    val NavDashboard: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Dashboard.drawn
    val NavDashboardSelected: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.DashboardFilled.drawn
    val NavTransactions: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.Receipt.drawn
    val NavTransactionsSelected: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.ReceiptFilled.drawn
    val NavAccounts: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.AccountBalanceWallet.drawn
    val NavAccountsSelected: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.AccountBalanceWalletFilled.drawn
    val NavStatistics: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.BarChart.drawn
    val NavStatisticsSelected: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.BarChart.drawn
    val NavMore: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.MoreHoriz.drawn
    val NavMoreSelected: ImageVector @Composable @ReadOnlyComposable get() = MaterialSymbols.MoreHoriz.drawn
}

/** This symbol as the theme draws it. */
internal val MaterialSymbol.drawn: ImageVector
    @Composable
    @ReadOnlyComposable
    get() = LocalFinoraStyle.current.icons.vector(this)

/** Icon size scale. */
object IconSize {
    /** Inside badges. */
    val Tiny: Dp = 12.dp

    /** Inside pills, chips, small buttons and next to small text. */
    val Small: Dp = 16.dp

    /** Trailing dropdown carets in selector pills. */
    val Medium: Dp = 20.dp

    /** IconButtons and list leading icons. */
    val Default: Dp = 24.dp
}
