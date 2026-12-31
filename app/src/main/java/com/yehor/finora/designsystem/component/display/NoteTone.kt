package com.yehor.finora.designsystem.component.display

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hasDots

/** What a short note under an amount is about. The look decides how loud it says so. */
enum class NoteTone {
    /** Nothing is left to do. */
    Quiet,

    /** Something is still open. Where a [NewMark] can say so, the text keeps quiet. */
    Waits,

    /** The user owes somebody. */
    Owing,
}

val NoteTone.color: Color
    @Composable
    @ReadOnlyComposable
    get() {
        val scheme = MaterialTheme.colorScheme
        return when {
            this == NoteTone.Quiet -> scheme.onSurfaceVariant
            !hasDots() -> scheme.primary
            this == NoteTone.Owing -> MaterialTheme.finance.negative
            else -> scheme.onSurfaceVariant
        }
    }
