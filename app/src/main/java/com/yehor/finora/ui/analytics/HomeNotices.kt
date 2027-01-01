package com.yehor.finora.ui.analytics

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.edit
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yehor.finora.R
import com.yehor.finora.data.capture.PaymentInbox
import com.yehor.finora.data.cloudbackup.CloudBackup
import com.yehor.finora.data.repo.BackupRepository
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.BannerLinks
import com.yehor.finora.designsystem.component.display.BannerTone
import com.yehor.finora.designsystem.component.display.StatusBanner
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.domain.dataio.DataSummary
import com.yehor.finora.ui.common.openSecuritySettings
import com.yehor.finora.ui.data.phoneHasLock
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** What Home has to say besides the numbers. */
data class HomeNoticesState(
    /** The Google backup makes no copies, because the phone has no screen lock. */
    val notBackedUp: Boolean = false,
    /** Payments from notifications that wait to be added. New ones come here after their popup is gone. */
    val payments: Int = 0,
)

/** Enough to be sorry about: a few days of use or a dozen entries. Not on the first launch. */
internal fun worthBackingUp(summary: DataSummary, now: Long): Boolean {
    val first = summary.firstOperationAt ?: return false
    return summary.transactions + summary.transfers >= 10 || now - first >= TimeUnit.DAYS.toMillis(7)
}

@HiltViewModel
class HomeNoticesViewModel @Inject constructor(
    private val cloudBackup: CloudBackup,
    private val backups: BackupRepository,
    inbox: PaymentInbox,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    /** Of this phone: a new one without a lock is worth a new warning. */
    private val prefs = context.getSharedPreferences("home_notices", Context.MODE_PRIVATE)

    private val notBackedUp = MutableStateFlow(false)
    val state: StateFlow<HomeNoticesState> =
        combine(notBackedUp, inbox.pending, inbox.fresh) { warn, all, fresh -> HomeNoticesState(warn, (all.size - fresh.size).coerceAtLeast(0)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeNoticesState())

    fun refresh() {
        viewModelScope.launch {
            notBackedUp.value = withContext(Dispatchers.IO) {
                !prefs.getBoolean(KEY_NO_LOCK_DISMISSED, false) && cloudBackup.enabled && !context.phoneHasLock() &&
                    worthBackingUp(backups.getLiveSummary(), System.currentTimeMillis())
            }
        }
    }

    fun dismissNotBackedUp() {
        prefs.edit { putBoolean(KEY_NO_LOCK_DISMISSED, true) }
        notBackedUp.value = false
    }

    private companion object {
        const val KEY_NO_LOCK_DISMISSED = "no_lock_dismissed"
    }
}

/** Home's notices as items of its list. Null where there is nothing: an empty item would still take a gap. */
internal class HomeNotices(
    /** Above everything: something is wrong. */
    val warning: (@Composable () -> Unit)?,
    /**
     * Under the quick actions, where the popup of a new payment has just been: it takes the popup's place, and nothing
     * above it moves.
     */
    val payments: (@Composable () -> Unit)?,
) {
    companion object {
        val None = HomeNotices(null, null)
    }
}

@Composable
internal fun rememberHomeNotices(onOpenPayments: () -> Unit, viewModel: HomeNoticesViewModel = hiltViewModel()): HomeNotices {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    return HomeNotices(
        warning = if (state.notBackedUp) {
            { NotBackedUpNotice(onSetScreenLock = context::openSecuritySettings, onDismiss = viewModel::dismissNotBackedUp) }
        } else {
            null
        },
        payments = if (state.payments > 0) {
            { PaymentsNotice(state.payments, onOpenPayments) }
        } else {
            null
        },
    )
}

@Composable
private fun PaymentsNotice(count: Int, onOpen: () -> Unit) {
    GroupedCard(Modifier.fillMaxWidth()) {
        NavigationRow(
            icon = AppIcons.Merchant,
            title = pluralStringResource(R.plurals.payments_waiting, count, count),
            subtitle = stringResource(R.string.payments_waiting_help),
            onClick = onOpen,
        )
    }
}

@Composable
private fun NotBackedUpNotice(onSetScreenLock: () -> Unit, onDismiss: () -> Unit) {
    StatusBanner(
        text = stringResource(R.string.cloud_backup_no_lock_notice),
        tone = BannerTone.Neutral,
        icon = AppIcons.Warning,
        action = {
            BannerLinks {
                TextAction(stringResource(R.string.cloud_backup_notice_dismiss), onDismiss)
                TextAction(stringResource(R.string.cloud_backup_no_lock_action), onSetScreenLock)
            }
        },
    )
}

@Preview(showBackground = true)
@Composable
internal fun HomeNoticesLightPreview() = HomeNoticesPreview(dark = false)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412)
@Composable
private fun HomeNoticesDarkPreview() = HomeNoticesPreview(dark = true)

@Composable
private fun HomeNoticesPreview(dark: Boolean) {
    PreviewTheme(dark = dark) {
        // The margins of Home, where the notices are items of its list.
        Column(Modifier.padding(horizontal = pageMargin, vertical = FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            NotBackedUpNotice({}, {})
            PaymentsNotice(2) {}
        }
    }
}
