package com.yehor.finora.ui.analytics

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize

/** After an amount that some currencies are not in, because there is no rate for them. */
@Composable
internal fun PartialMark(size: Dp = IconSize.Small) = Icon(
    AppIcons.Warning,
    contentDescription = stringResource(R.string.analytics_partial_warning),
    tint = MaterialTheme.colorScheme.error,
    modifier = Modifier.padding(start = FinoraSpacing.xs).size(size),
)
