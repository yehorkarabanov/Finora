package com.yehor.finora.designsystem.theme

/**
 * Alpha scale for tints, muted and disabled content. Animation values (0f → 1f), chart gradient
 * stops, grain and the hairline are not on it; no other alpha literal in `ui/`. See `docs/ui-design-system.md`.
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
