package com.yehor.finora.designsystem

import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry

/** Runs [block] with the system's animations on, or off, which is how a phone asks for reduced motion. The emulator keeps what it had. */
internal fun withAnimations(on: Boolean, block: () -> Unit) {
    val before = shell("settings get global animator_duration_scale").toFloatOrNull() ?: 1f
    shell("settings put global animator_duration_scale ${if (on) 1 else 0}")
    try {
        block()
    } finally {
        shell("settings put global animator_duration_scale $before")
    }
}

private fun shell(command: String): String {
    val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
    return ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }.decodeToString().trim()
}
