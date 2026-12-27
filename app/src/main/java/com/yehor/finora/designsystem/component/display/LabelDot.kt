package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** The dot beside a label. */
private val DotSize = 7.dp

/** Gives a label the colour of what it names, while its text and figure stay in the colour of text. Silent: the words say it. */
@Composable
fun LabelDot(color: Color, modifier: Modifier = Modifier) = Spacer(modifier.size(DotSize).background(color, CircleShape))
