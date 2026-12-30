package com.yehor.finora.designsystem.component.layout

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import com.yehor.finora.designsystem.theme.Dimens

/** From this font scale on a row has no room for a name and an amount (or a pill) side by side: "Mai…", "Ba-nk". */
private const val LARGE_TEXT_SCALE = 1.5f

/** Whether rows should drop or move what stands beside a name, so the name stays readable. */
@Composable
fun isLargeText(): Boolean = LocalDensity.current.fontScale >= LARGE_TEXT_SCALE

/** Whether an amount belongs under the name of its row: beside it one of them would be cut. */
@Composable
fun isTight(): Boolean = isLargeText() || LocalConfiguration.current.screenWidthDp < Dimens.Layout.NarrowScreen.value

/** A phone on its side: what stands over a list has to scroll with it, or there is no room for the list. */
@Composable
fun isLowScreen(): Boolean = LocalConfiguration.current.screenHeightDp < Dimens.Layout.LowScreen.value
