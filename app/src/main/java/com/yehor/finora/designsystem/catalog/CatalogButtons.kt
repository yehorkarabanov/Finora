package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.button.SoftButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.input.DropdownText
import com.yehor.finora.designsystem.component.input.PickerPill
import com.yehor.finora.designsystem.icon.AppIcons

@Composable
internal fun ButtonsSection(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Actions", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextAction("Undo", onClick = {})
            TextAction("Several", onClick = {}, icon = AppIcons.Linked)
            TextAction("Delete", onClick = {}, destructive = true)
            TextAction("Disabled", onClick = {}, enabled = false)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton("Skip", onClick = {}, modifier = Modifier.weight(1f))
            PrimaryButton("Save", onClick = {}, modifier = Modifier.weight(1f))
        }
        SecondaryButton("Disabled", onClick = {}, modifier = Modifier.fillMaxWidth(), enabled = false)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SoftButton("Restore", onClick = {}, icon = AppIcons.Resume)
            SoftButton("Add", onClick = {})
        }
        SecondaryButton("Back up first", onClick = {}, modifier = Modifier.fillMaxWidth(), icon = AppIcons.Export)
        PickerPill("All accounts", onClick = {})
        PickerPill("A main card", onClick = {}, active = true)
        DropdownText("This month", onClick = {}, onClickLabel = "Period")
    }
}
