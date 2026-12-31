package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** What only the Nothing style shows: the package `nothing/`, and the screens made of widgets. In the other style the catalog has none of it. */
@Composable
internal fun OnlyNothingSection(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text("Only in Nothing", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        CatalogCapsule()
        DotsSection()
        WidgetsSection()
    }
}
