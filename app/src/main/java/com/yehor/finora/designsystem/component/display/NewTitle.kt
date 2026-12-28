package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.hasDots

/**
 * The `titleContent` of a row about something that the app shows for the first time: a [NewMark] before [title], and "new" to a
 * screen reader. Null in a look without dots and when it is not [new]: then the row has its plain title.
 */
@Composable
fun newTitle(title: String, new: Boolean): (@Composable () -> Unit)? = if (!new || !hasDots()) null else ({
    val spoken = stringResource(R.string.mark_new, title)
    Row(
        Modifier.clearAndSetSemantics { contentDescription = spoken },
        Arrangement.spacedBy(FinoraSpacing.sm),
        Alignment.CenterVertically,
    ) {
        NewMark()
        Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
})
