package com.yehor.finora.ui.update

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yehor.finora.BuildConfig
import com.yehor.finora.R
import com.yehor.finora.data.guide.GuideRepository
import com.yehor.finora.data.update.ProjectLinks
import com.yehor.finora.data.update.UpdateRepository
import com.yehor.finora.designsystem.component.dialog.FinoraChoiceAlert
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideCards
import com.yehor.finora.domain.update.AppVersion
import com.yehor.finora.ui.common.rememberUrlOpener
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class UpdatePromptViewModel @Inject constructor(private val updates: UpdateRepository, guide: GuideRepository) : ViewModel() {

    /** Not over the welcome: nobody should have to update an app they have just met. */
    val prompt: StateFlow<AppVersion?> = combine(updates.prompt, guide.progress) { latest, progress ->
        latest.takeUnless { GuideCards.showsWelcome(progress) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun onDismiss() = updates.dismissPrompt()

    /** The same choice as the switch in Settings, which turns the reminders back on. */
    fun onNeverShowAgain() {
        viewModelScope.launch { updates.setAutomaticChecksEnabled(false) }
    }
}

/** The "new version" dialog, over whatever screen the app opened on. Draws nothing most of the time. */
@Composable
fun UpdatePrompt(viewModel: UpdatePromptViewModel = hiltViewModel()) {
    val prompt by viewModel.prompt.collectAsStateWithLifecycle()
    val openUrl = rememberUrlOpener()
    prompt?.let { latest ->
        UpdatePromptDialog(
            current = BuildConfig.VERSION_NAME,
            latest = latest.toString(),
            onOpenRelease = {
                viewModel.onDismiss()
                openUrl(ProjectLinks.releasePage(latest.toString()))
            },
            onLater = viewModel::onDismiss,
            onNeverShowAgain = viewModel::onNeverShowAgain,
        )
    }
}

@Composable
internal fun UpdatePromptDialog(
    current: String,
    latest: String,
    onOpenRelease: () -> Unit,
    onLater: () -> Unit,
    onNeverShowAgain: () -> Unit,
) {
    FinoraChoiceAlert(
        title = stringResource(R.string.update_prompt_title, latest),
        text = stringResource(R.string.update_prompt_body, current),
        onDismiss = onLater,
        primaryLabel = stringResource(R.string.settings_update_action),
        onPrimary = onOpenRelease,
        secondaryLabel = stringResource(R.string.update_prompt_later),
        onSecondary = onLater,
        tertiaryLabel = stringResource(R.string.update_prompt_never),
        onTertiary = onNeverShowAgain,
        icon = AppIcons.Update,
    )
}
