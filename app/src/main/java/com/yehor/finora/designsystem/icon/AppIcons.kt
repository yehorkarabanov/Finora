package com.yehor.finora.designsystem.icon

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The only source of UI-chrome icons. Call sites never use [MaterialSymbols] directly.
 *
 * Rules: line icons only, filled only for the selected tab; one icon per concept.
 * User-content icons (categories, accounts) live in [IconCatalog] and have the same style.
 */
object AppIcons {
    // Navigation and actions
    val Back: ImageVector get() = MaterialSymbols.ArrowBack.vector
    val Close: ImageVector get() = MaterialSymbols.Close.vector
    val Add: ImageVector get() = MaterialSymbols.Add.vector
    val Remove: ImageVector get() = MaterialSymbols.Remove.vector
    val AddCircle: ImageVector get() = MaterialSymbols.AddCircle.vector
    val Edit: ImageVector get() = MaterialSymbols.Edit.vector
    val Delete: ImageVector get() = MaterialSymbols.Delete.vector
    val Duplicate: ImageVector get() = MaterialSymbols.ContentCopy.vector
    val More: ImageVector get() = MaterialSymbols.MoreVert.vector
    val Export: ImageVector get() = MaterialSymbols.Download.vector
    val Backspace: ImageVector get() = MaterialSymbols.Backspace.vector
    val Calculator: ImageVector get() = MaterialSymbols.Calculate.vector
    val Share: ImageVector get() = MaterialSymbols.Share.vector
    val Paste: ImageVector get() = MaterialSymbols.ContentPaste.vector

    // Search, filter, sort
    val Search: ImageVector get() = MaterialSymbols.Search.vector
    val SearchEmpty: ImageVector get() = MaterialSymbols.SearchOff.vector
    val Sort: ImageVector get() = MaterialSymbols.SwapVert.vector
    val Filter: ImageVector get() = MaterialSymbols.FilterList.vector
    val SwapVertical: ImageVector get() = MaterialSymbols.SwapVert.vector

    // Concepts
    val Calendar: ImageVector get() = MaterialSymbols.CalendarMonth.vector
    val Time: ImageVector get() = MaterialSymbols.Schedule.vector
    val Account: ImageVector get() = MaterialSymbols.AccountBalanceWallet.vector
    val Archive: ImageVector get() = MaterialSymbols.Archive.vector
    val Category: ImageVector get() = MaterialSymbols.Category.vector
    val Tag: ImageVector get() = MaterialSymbols.Sell.vector
    val People: ImageVector get() = MaterialSymbols.Group.vector
    val AddPeople: ImageVector get() = MaterialSymbols.GroupAdd.vector
    val Event: ImageVector get() = MaterialSymbols.Celebration.vector
    val Ai: ImageVector get() = MaterialSymbols.AutoAwesome.vector

    /** Several accounts paying one bill: where it starts, in the form and in lists. */
    val Linked: ImageVector get() = MaterialSymbols.Link.vector
    val Merchant: ImageVector get() = MaterialSymbols.Storefront.vector
    val Receipt: ImageVector get() = MaterialSymbols.ReceiptLong.vector

    // Transaction kinds: Income = money in (down), Expense = money out (up)
    val Income: ImageVector get() = MaterialSymbols.ArrowDownward.vector
    val Expense: ImageVector get() = MaterialSymbols.ArrowUpward.vector
    val Transfer: ImageVector get() = MaterialSymbols.SwapHoriz.vector
    val Reorder: ImageVector get() = MaterialSymbols.SwapVert.vector
    val DragHandle: ImageVector get() = MaterialSymbols.DragHandle.vector
    val TransferDirection: ImageVector get() = MaterialSymbols.ArrowRightAlt.vector
    val Recurring: ImageVector get() = MaterialSymbols.Repeat.vector
    val Pause: ImageVector get() = MaterialSymbols.Pause.vector
    val Resume: ImageVector get() = MaterialSymbols.PlayArrow.vector
    val SkipNext: ImageVector get() = MaterialSymbols.SkipNext.vector

    // Disclosure
    val Expand: ImageVector get() = MaterialSymbols.KeyboardArrowDown.vector
    val Collapse: ImageVector get() = MaterialSymbols.KeyboardArrowUp.vector
    val Dropdown: ImageVector get() = MaterialSymbols.ArrowDropDown.vector
    val Next: ImageVector get() = MaterialSymbols.KeyboardArrowRight.vector
    val Previous: ImageVector get() = MaterialSymbols.KeyboardArrowLeft.vector

    // Status
    val Check: ImageVector get() = MaterialSymbols.Check.vector
    val Success: ImageVector get() = MaterialSymbols.CheckCircle.vector
    val Warning: ImageVector get() = MaterialSymbols.Warning.vector
    val Error: ImageVector get() = MaterialSymbols.Error.vector
    val Help: ImageVector get() = MaterialSymbols.Help.vector
    val Lock: ImageVector get() = MaterialSymbols.Lock.vector
    val Unlock: ImageVector get() = MaterialSymbols.LockOpen.vector

    // Settings
    val Theme: ImageVector get() = MaterialSymbols.Palette.vector
    val ThemeSystem: ImageVector get() = MaterialSymbols.BrightnessAuto.vector
    val ThemeLight: ImageVector get() = MaterialSymbols.LightMode.vector
    val ThemeDark: ImageVector get() = MaterialSymbols.DarkMode.vector
    val Language: ImageVector get() = MaterialSymbols.Language.vector
    val Currency: ImageVector get() = MaterialSymbols.CurrencyExchange.vector
    val Settings: ImageVector get() = MaterialSymbols.Settings.vector
    val Data: ImageVector get() = MaterialSymbols.Storage.vector
    val Info: ImageVector get() = MaterialSymbols.Info.vector
    val Update: ImageVector get() = MaterialSymbols.MobileArrowDown.vector
    val Refresh: ImageVector get() = MaterialSymbols.Refresh.vector
    val Feedback: ImageVector get() = MaterialSymbols.ChatBubble.vector
    val Bug: ImageVector get() = MaterialSymbols.BugReport.vector
    val Idea: ImageVector get() = MaterialSymbols.Lightbulb.vector
    val OpenExternal: ImageVector get() = MaterialSymbols.OpenInNew.vector

    // Bottom navigation: the selected tab is filled. Statistics and More have no separate filled shape.
    val NavDashboard: ImageVector get() = MaterialSymbols.Dashboard.vector
    val NavDashboardSelected: ImageVector get() = MaterialSymbols.DashboardFilled.vector
    val NavTransactions: ImageVector get() = MaterialSymbols.Receipt.vector
    val NavTransactionsSelected: ImageVector get() = MaterialSymbols.ReceiptFilled.vector
    val NavAccounts: ImageVector get() = MaterialSymbols.AccountBalanceWallet.vector
    val NavAccountsSelected: ImageVector get() = MaterialSymbols.AccountBalanceWalletFilled.vector
    val NavStatistics: ImageVector get() = MaterialSymbols.BarChart.vector
    val NavStatisticsSelected: ImageVector get() = MaterialSymbols.BarChart.vector
    val NavMore: ImageVector get() = MaterialSymbols.MoreHoriz.vector
    val NavMoreSelected: ImageVector get() = MaterialSymbols.MoreHoriz.vector
}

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
