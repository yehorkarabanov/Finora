package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.display.MarkedWordmark
import com.yehor.finora.designsystem.component.guide.Nora
import com.yehor.finora.designsystem.component.guide.NoraAtArch
import com.yehor.finora.designsystem.component.guide.NoraAvatar
import com.yehor.finora.designsystem.component.guide.NoraPortrait
import com.yehor.finora.designsystem.component.guide.NoraPose
import com.yehor.finora.designsystem.component.guide.NoraVoice
import com.yehor.finora.designsystem.component.guide.PhoneFrame
import com.yehor.finora.designsystem.component.guide.SpeechBubble
import com.yehor.finora.designsystem.component.guide.SpokenText
import com.yehor.finora.designsystem.component.guide.StoryProgress
import com.yehor.finora.designsystem.component.guide.TopicRow
import com.yehor.finora.designsystem.component.guide.TopicSquare
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.NoraPersonality

/** The guide's own pieces: Nora in her poses, her bubble, the drawn phone and the story's progress. */
@Composable
internal fun GuideSection(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Guide", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        StoryProgress(steps = 5, step = 1, description = "Step 2 of 5")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(NoraPose.HELLO, NoraPose.EXPLAIN, NoraPose.THINK).forEach { Nora(it, Modifier.weight(1f)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom) {
            NoraPortrait(NoraPose.DONE, Modifier.height(140.dp), personality = NoraPersonality.TSUNDERE)
            NoraAvatar()
            PhoneFrame(Modifier.size(100.dp, 200.dp)) {
                Box(Modifier.fillMaxSize(), Alignment.BottomCenter) { PrimaryButton("Save", {}, Modifier.offset(y = (-32).dp)) }
            }
        }
        val voice = remember { NoraVoice() }
        Nora(NoraPose.SHOW, Modifier.width(180.dp).offset(y = 20.dp), voice)
        SpeechBubble(Modifier.fillMaxWidth()) {
            Text("The amount", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            SpokenText("Tap Expense and type the amount.", MaterialTheme.typography.bodyMedium, voice)
        }
        NoraAtArch(NoraPose.HELLO, Modifier.width(240.dp), personality = NoraPersonality.CLASSIC)
        MarkedWordmark()
        GroupedCard {
            TopicRow(AppIcons.Info, "Where things are", "Four tabs", seen = true, {}, "Open")
            TopicRow(AppIcons.Expense, "Record an expense", "Amount, category, done", seen = false, {}, "Open")
        }
        WidgetRow(
            { TopicSquare(AppIcons.Info, "Where things are", "Four tabs", 0xFF1E88E5L, seen = true, next = false, {}, "Open") },
            { TopicSquare(AppIcons.Expense, "Record an expense", "Amount, category, done", 0xFF16A34AL, seen = false, next = true, {}, "Open") },
        )
    }
}
