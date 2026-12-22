package com.yehor.finora.designsystem.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Size scale of the shared elements: the only values for icon circles, pills, buttons, rows and lines. A number used
 * once stays next to its use as a commented top-level constant. See `docs/ui-design-system.md`.
 */
object FinoraSize {
    /** Icon circle of a nested row (third category level) and of the account selector pill. */
    val badgeSm: Dp = 32.dp

    /** Icon circle of every row and form field; the default of `RoundIcon` and `IconBadge`. */
    val badge: Dp = 36.dp

    /** Icon circle of a header: dialogs, category drill-down, the top category level. */
    val badgeLg: Dp = 44.dp

    /** Empty states and hero icons. */
    val badgeXl: Dp = 64.dp

    /** Visible height of a pill or chip. */
    val pill: Dp = 32.dp

    /** Visible height of `SoftButton` and `TextAction`. */
    val buttonSm: Dp = 36.dp

    /** Primary and secondary buttons. */
    val button: Dp = 52.dp

    /** Minimum touch target and its placeholders. */
    val touch: Dp = 48.dp

    /** Minimum height of a `ListRow`, built into it. */
    val row: Dp = 64.dp

    /** Lines and borders. */
    val hairline: Dp = 1.dp

    /** Selection rings. */
    val ring: Dp = 2.dp
}
