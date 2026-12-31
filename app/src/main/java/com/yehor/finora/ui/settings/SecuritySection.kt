package com.yehor.finora.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.ui.common.openSecuritySettings
import com.yehor.finora.ui.security.AppLockViewModel
import com.yehor.finora.ui.security.rememberPhoneAuthentication

/** The app lock switch. Both ways ask for the phone's lock first: an open app must not be enough to switch it off. */
@Composable
fun SecuritySection(asRow: Boolean = false, viewModel: AppLockViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val authentication = rememberPhoneAuthentication()
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    // Read again on return: the user may come back from setting a screen lock.
    var canLock by remember { mutableStateOf(viewModel.canLock()) }
    LifecycleResumeEffect(Unit) {
        canLock = viewModel.canLock()
        onPauseOrDispose { }
    }
    val title = stringResource(if (enabled) R.string.app_lock_turn_off_title else R.string.app_lock_turn_on_title)
    SecuritySectionContent(
        enabled = enabled && canLock,
        canLock = canLock,
        onChange = { value ->
            if (canLock) authentication.ask(title) { viewModel.setEnabled(value) } else context.openSecuritySettings()
        },
        asRow = asRow,
    )
}

@Composable
internal fun SecuritySectionContent(enabled: Boolean, canLock: Boolean, asRow: Boolean = false, onChange: (Boolean) -> Unit) {
    if (asRow) {
        SwitchRow(
            title = stringResource(R.string.app_lock_short),
            subtitle = stringResource(if (canLock) R.string.app_lock_note else R.string.app_lock_no_lock_note),
            checked = enabled,
            onCheckedChange = onChange,
            icon = AppIcons.Lock,
        )
        return
    }
    TitledSection(stringResource(R.string.settings_section_security)) {
        GroupedCard(Modifier.fillMaxWidth()) {
            SwitchRow(
                title = stringResource(R.string.app_lock_title),
                subtitle = stringResource(if (canLock) R.string.app_lock_help else R.string.app_lock_no_screen_lock),
                checked = enabled,
                onCheckedChange = onChange,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
internal fun SecuritySectionLightPreview() {
    PreviewTheme(dark = false) { SecuritySectionContent(enabled = true, canLock = true) {} }
}

@Preview(showBackground = true)
@Composable
private fun SecuritySectionDarkPreview() {
    PreviewTheme(dark = true) { SecuritySectionContent(enabled = false, canLock = false) {} }
}
