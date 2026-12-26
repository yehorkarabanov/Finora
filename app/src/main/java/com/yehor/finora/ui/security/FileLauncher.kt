package com.yehor.finora.ui.security

import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.yehor.finora.designsystem.component.dialog.LocalWindowCover
import kotlinx.coroutines.flow.first

/**
 * Lets the user choose a file in Android's own screen. The app may lock while that is open; [onPicked] then waits until it
 * is unlocked, so nobody else can finish an export or a restore. A cancelled choice calls nothing.
 */
@Composable
fun <I> rememberFileLauncher(contract: ActivityResultContract<I, Uri?>, onPicked: (Uri) -> Unit): ManagedActivityResultLauncher<I, Uri?> {
    val cover = LocalWindowCover.current
    val currentOnPicked by rememberUpdatedState(onPicked)
    var picked by rememberSaveable { mutableStateOf<Uri?>(null) }
    LaunchedEffect(picked) {
        val uri = picked ?: return@LaunchedEffect
        cover.first { covered -> !covered }
        picked = null
        currentOnPicked(uri)
    }
    return rememberLauncherForActivityResult(contract) { uri -> if (uri != null) picked = uri }
}
