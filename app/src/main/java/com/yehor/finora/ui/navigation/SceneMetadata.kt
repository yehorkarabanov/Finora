package com.yehor.finora.ui.navigation

import androidx.compose.ui.window.DialogProperties
import androidx.navigation3.scene.DialogSceneStrategy

/**
 * Entry metadata for an overlay: [DialogSceneStrategy] shows the entry in a full-screen dialog window drawn under
 * the system bars, with the previous entries still composed beneath it. The entry draws its own scrim and
 * animations; the window's dim and enter animation are switched off by the entry (see `EditOverlay`).
 */
val OverlayEntryMetadata: Map<String, Any> = DialogSceneStrategy.dialog(
    DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
)
