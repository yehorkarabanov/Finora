package com.yehor.finora.ui.navigation

import kotlinx.coroutines.flow.SharingStarted

/** How long a hidden tab-root screen keeps its flows alive, so a quick return runs no SQL. */
const val TAB_STOP_MS = 60_000L

val TabSharing: SharingStarted = SharingStarted.WhileSubscribed(TAB_STOP_MS)
