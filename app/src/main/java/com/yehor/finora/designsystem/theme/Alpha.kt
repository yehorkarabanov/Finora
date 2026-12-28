package com.yehor.finora.designsystem.theme

/**
 * Alpha scale for tints, muted and disabled content. Animation values (0f → 1f), grain and the
 * hairline are not on it; no other alpha literal in `ui/` or `designsystem/`. See `docs/ui-design-system.md`.
 */
object FinoraAlpha {
    /** Hover/pressed/selected overlays, faint fills. */
    const val SUBTLE = 0.08f

    /** Soft tints: active chips, soft buttons, tinted badges and pills, selection bands, tracks. */
    const val SOFT = 0.12f

    /** Tinted icon circles and selected tiles. */
    const val TINT = 0.16f

    /** Icons of archived / faded rows and chart guides. Never text: it would fall below 4.5:1. */
    const val MUTED = 0.60f

    /** Disabled content. */
    const val DISABLED = 0.38f

    /** Dim behind every sheet and the FAB speed dial (`colorScheme.scrim`, black in both themes). */
    const val SCRIM = 0.55f

    /** Top stop of an accent-tinted card gradient (account header card), fading into the surface. */
    const val GRADIENT = 0.25f
}

/** Alphas of the smooth charts ([FinoraAlpha] is for the rest of the app). */
internal object ChartAlpha {
    /** Slices of a donut beside the chosen one. */
    const val UNCHOSEN = 0.35f

    /** The line of zero, and the glow of the picked point. */
    const val FAINT = 0.22f

    /** The glow of the live point, and what is left of it once it has spread. */
    const val PULSE = 0.35f
    const val PULSE_END = 0.10f

    /** The line at its left end; it is solid at the right one. */
    const val LINE_START = 0.7f

    /** The glow under a line below zero. */
    const val GLOW_BELOW = 0.3f

    /** The line of the previous period. */
    const val COMPARE = 0.55f

    /** The fill under the line, from the line down to nothing. */
    const val FILL_TOP = 0.32f
    const val FILL_MIDDLE = 0.14f
    const val FILL_LOW = 0.04f
}
