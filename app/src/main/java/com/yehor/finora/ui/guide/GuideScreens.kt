package com.yehor.finora.ui.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.guide.Nora
import com.yehor.finora.designsystem.component.guide.NoraPose
import com.yehor.finora.designsystem.component.guide.NoraVoice
import com.yehor.finora.designsystem.component.guide.SpeechBubble
import com.yehor.finora.designsystem.component.guide.SpokenText
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.guide.GuideSection
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.guide.NoraPersonality
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.navigation.shellBottomPadding

/** Nora above her greeting in the table of contents. */
private val HostWidth = 280.dp

/** The guide's table of contents. */
@Composable
internal fun GuideScreen(
    onBack: () -> Unit,
    onOpenTopic: (GuideTopic) -> Unit,
    viewModel: GuideViewModel = hiltViewModel(),
) {
    val opened by viewModel.openedTopics.collectAsStateWithLifecycle()
    val offersOn by viewModel.offersOn.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.onGuideOpened() }
    GuideContent(opened, onBack, onOpenTopic, viewModel::onPersonalityChosen, offersOn, viewModel::onOffersChanged)
}

@Composable
internal fun GuideContent(
    opened: Set<GuideTopic>,
    onBack: () -> Unit,
    onOpenTopic: (GuideTopic) -> Unit,
    onChoosePersonality: (NoraPersonality) -> Unit,
    offersOn: Boolean,
    onOffersChange: (Boolean) -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopBar(stringResource(R.string.guide_title), onBack) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = FinoraSpacing.xl, end = FinoraSpacing.xl, bottom = shellBottomPadding + FinoraSpacing.xxl),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xxl),
        ) {
            Greeting(finished = opened.containsAll(GuideTopic.shown))
            GroupedCard(Modifier.fillMaxWidth()) {
                PersonalityRow(onChoosePersonality)
                FinoraDivider(start = ListRowInset, end = ListRowInset)
                SwitchRow(
                    stringResource(R.string.guide_offers_title),
                    checked = offersOn,
                    onCheckedChange = onOffersChange,
                    subtitle = stringResource(R.string.guide_offers_subtitle),
                )
            }
            GuideSection.entries.forEach { section ->
                val topics = GuideTopic.shown.filter { it.section == section }
                if (topics.isNotEmpty()) TopicSection(section, topics, opened, onOpenTopic)
            }
        }
    }
}

@Composable
private fun Greeting(finished: Boolean) {
    val voice = remember { NoraVoice() }
    Column(Modifier.fillMaxWidth()) {
        Nora(
            if (finished) NoraPose.DONE else NoraPose.HELLO,
            voice = voice,
            modifier = Modifier.align(Alignment.CenterHorizontally).width(HostWidth).offset(y = FinoraSpacing.sm),
        )
        SpeechBubble(Modifier.fillMaxWidth(), tailAt = HostWidth / 2) {
            SpokenText(
                if (finished) {
                    withRemark(NoraLine.FINISHED.remark(), stringResource(R.string.guide_greeting_finished))
                } else {
                    withRemark(NoraLine.HELLO.remark(), stringResource(R.string.guide_greeting))
                }.tidied(),
                MaterialTheme.typography.bodyMedium.forWords(),
                voice,
            )
        }
    }
}

@Composable
private fun TopicSection(section: GuideSection, topics: List<GuideTopic>, opened: Set<GuideTopic>, onOpenTopic: (GuideTopic) -> Unit) {
    TitledSection(stringResource(section.titleRes)) {
        GroupedCard(Modifier.fillMaxWidth()) {
            topics.forEachIndexed { index, topic ->
                if (index > 0) FinoraDivider(start = ListRowInset, end = ListRowInset)
                val chapter = topic.chapter
                val seen = topic in opened
                NavigationRow(
                    icon = chapter.icon,
                    title = stringResource(chapter.title),
                    subtitle = stringResource(chapter.summary),
                    onClick = { onOpenTopic(topic) },
                    onClickLabel = stringResource(if (seen) R.string.guide_topic_again else R.string.guide_topic_open),
                    tint = if (seen) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    trailingIcon = if (seen) AppIcons.Check else AppIcons.Next,
                )
            }
        }
    }
}

/** One chapter, full screen. The last step leads to the next topic. */
@Composable
internal fun GuideChapterScreen(
    topic: GuideTopic,
    onBack: () -> Unit,
    onNextTopic: (GuideTopic) -> Unit,
    onAction: (GuideAction) -> Unit,
    viewModel: GuideViewModel = hiltViewModel(),
) {
    LaunchedEffect(topic) { viewModel.onTopicOpened(topic) }
    val chapter = topic.chapter
    val following = GuideTopic.after(topic)
    var step by rememberSaveable(topic) { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        GuidePlayer(
            chapter = chapter,
            step = step,
            onStep = { step = it },
            doneLabel = stringResource(if (following != null) R.string.guide_next else R.string.guide_done),
            onDone = { if (following != null) onNextTopic(following) else onBack() },
            onClose = onBack,
            action = chapter.action,
            onAction = onAction,
        )
    }
}

@Composable
private fun GuidePreviewBody(dark: Boolean) = PreviewTheme(dark) {
    GuideContent(
        setOf(GuideTopic.TOUR, GuideTopic.EXPENSE),
        onBack = {},
        onOpenTopic = {},
        onChoosePersonality = {},
        offersOn = true,
        onOffersChange = {},
    )
}

@Preview(name = "Guide light", showBackground = true, heightDp = 1400)
@Composable
private fun GuideLightPreview() = GuidePreviewBody(dark = false)

@Preview(name = "Guide dark", showBackground = true, heightDp = 1400)
@Composable
private fun GuideDarkPreview() = GuidePreviewBody(dark = true)
