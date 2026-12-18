package com.yehor.finora.designsystem.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Spacing scale on a 4dp grid: the only values for padding, `spacedBy` gaps and `Spacer`s.
 * The more related two things are, the smaller the gap: 4/8/12 inside a component, 16 between
 * components, 24+ between sections. See `docs/ui-design-system.md`.
 */
object FinoraSpacing {
    /** Tightest links: icon ↔ text, label ↔ value, amount ↔ currency, badge inner padding. */
    val xs: Dp = 4.dp

    /** Related items: gaps between chips/pills, title ↔ subtitle, small button padding. */
    val sm: Dp = 8.dp

    /** Inside grouped lists: vertical row padding, icon ↔ title in rows, fields in a card. */
    val md: Dp = 12.dp

    /** Default: card inner padding, gaps between cards/blocks, dialog and sheet content gaps. */
    val lg: Dp = 16.dp

    /** Screen edge: the horizontal margin against the screen edge. */
    val xl: Dp = 20.dp

    /** Between sections on a screen, dialog/sheet padding, space above a primary CTA. */
    val xxl: Dp = 24.dp

    /** Large breaks: header ↔ content, space around empty states. */
    val xxxl: Dp = 32.dp

    /** Hero and empty-state vertical spacing, bottom room for FAB / nav bar scroll content. */
    val huge: Dp = 48.dp
}
