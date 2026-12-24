package com.yehor.finora.ui.common

import android.content.Context
import android.content.Intent
import android.provider.Settings

/** Where a screen lock is set; the exact screen differs between phones. */
internal fun Context.openSecuritySettings() {
    runCatching { startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
        .recoverCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
}
