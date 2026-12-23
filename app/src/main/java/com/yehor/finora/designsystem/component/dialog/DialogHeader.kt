package com.yehor.finora.designsystem.component.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing

/** Top of every dialog: an optional [icon] circle (red when [destructive]) over the title, a screen reader heading. */
@Composable
internal fun DialogHeader(title: String, icon: ImageVector? = null, destructive: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Column {
        if (icon != null) {
            RoundIcon(icon, if (destructive) scheme.error else scheme.primary, size = FinoraSize.badgeLg)
            Spacer(Modifier.height(FinoraSpacing.lg))
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            color = scheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
    }
}
