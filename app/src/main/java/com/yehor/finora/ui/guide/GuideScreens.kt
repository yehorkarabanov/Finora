package com.yehor.finora.ui.guide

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
import com.yehor.finora.designsystem.chart.ProgressLine
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.guide.NoraAtArch
import com.yehor.finora.designsystem.component.guide.NoraPose
import com.yehor.finora.designsystem.component.guide.NoraVoice
import com.yehor.finora.designsystem.component.guide.SpeechBubble
import com.yehor.finora.designsystem.component.guide.SpokenText
import com.yehor.finora.designsystem.component.guide.TopicRow
import com.yehor.finora.designsystem.component.guide.TopicSquare
import com.yehor.finora.designsystem.component.layout.PageScaffold
import com.yehor.finora.designsystem.component.layout.pageBackground
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.component.widget.FigureTile
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.component.widget.widgetFigure
import com.yehor.finora.designsystem.theme.AmountHeroStyle
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.domain.guide.GuideSection
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.guide.NoraPersonality
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.navigation.shellBottomPadding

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
    PageScaffold(
        topBar = { TopBar(stringResource(R.string.guide_title), onBack) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = pageMargin, end = pageMargin, bottom = shellBottomPadding + FinoraSpacing.xxl),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xxl),
        ) {
            Greeting(finished = opened.containsAll(GuideTopic.shown))
            val offers = @Composable {
                SwitchRow(
                    stringResource(R.string.guide_offers_title),
                    checked = offersOn,
                    onCheckedChange = onOffersChange,
                    subtitle = stringResource(R.string.guide_offers_subtitle),
                )
            }
            if (MaterialTheme.widgets) {
                Column(verticalArrangement = Arrangement.spacedBy(WidgetGap)) {
                    WidgetRow(start = { PersonalitySquare(onChoosePersonality) }, end = { SeenTopics(opened) })
                    GroupedCard(Modifier.fillMaxWidth()) { offers() }
                }
            } else {
                GroupedCard(Modifier.fillMaxWidth()) {
                    PersonalityRow(onChoosePersonality)
                    FinoraDivider(start = ListRowInset, end = ListRowInset)
                    offers()
                }
            }
            val next = nextTopic(GuideTopic.shown, opened)
            GuideSection.entries.forEach { section ->
                val topics = GuideTopic.shown.filter { it.section == section }
                if (topics.isNotEmpty()) TopicSection(section, topics, opened, next, onOpenTopic)
            }
        }
    }
}

/** Nora and what she says: in a bubble, or in a look with widgets on a card she stands on. */
@Composable
private fun Greeting(finished: Boolean) {
    val voice = remember { NoraVoice() }
    val onCard = MaterialTheme.widgets
    val words = @Composable {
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
    Column(Modifier.fillMaxWidth()) {
        NoraAtArch(
            if (finished) NoraPose.DONE else NoraPose.HELLO,
            voice = voice,
            stands = onCard,
            modifier = Modifier.align(Alignment.CenterHorizontally).width(Dimens.Guide.HostWidth)
                .offset(y = if (onCard) 0.dp else FinoraSpacing.sm),
        )
        if (onCard) {
            GroupedCard(Modifier.fillMaxWidth()) { Box(Modifier.padding(FinoraSpacing.lg)) { words() } }
        } else {
            SpeechBubble(Modifier.fillMaxWidth(), tailAt = Dimens.Guide.HostWidth / 2) { words() }
        }
    }
}

/** How many of the topics have been opened, in dots, and the same as a line. */
@Composable
private fun SeenTopics(opened: Set<GuideTopic>) {
    val all = GuideTopic.shown
    val seen = all.count { it in opened }
    FigureTile(
        stringResource(R.string.guide_seen),
        spoken = stringResource(R.string.guide_seen_spoken, seen, all.size),
        below = { ProgressLine(seen, all.size) },
    ) {
        MainFigure("$seen/${all.size}", FigureSize.Hero, AmountHeroStyle, MaterialTheme.colorScheme.onSurface, Modifier.widgetFigure())
    }
}

/** The topics of a [section]: rows on a card, or in a look with widgets squares, two in a row. */
@Composable
private fun TopicSection(
    section: GuideSection,
    topics: List<GuideTopic>,
    opened: Set<GuideTopic>,
    next: GuideTopic?,
    onOpenTopic: (GuideTopic) -> Unit,
) = TitledSection(stringResource(section.titleRes)) {
    if (MaterialTheme.widgets) {
        val square = @Composable { topic: GuideTopic, modifier: Modifier ->
            val chapter = topic.chapter
            val seen = topic in opened
            TopicSquare(
                chapter.icon(), stringResource(chapter.title), stringResource(chapter.summary), section.color, seen, next = topic == next,
                { onOpenTopic(topic) }, openLabel(seen), modifier,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(WidgetGap)) {
            topics.chunked(2).forEach { pair ->
                // The last one has the row to itself when their number is odd.
                if (pair.size == 2) WidgetRow(start = { square(pair[0], Modifier) }, end = { square(pair[1], Modifier) })
                else square(pair[0], Modifier.fillMaxWidth())
            }
        }
    } else {
        GroupedCard(Modifier.fillMaxWidth()) {
            topics.forEachIndexed { index, topic ->
                if (index > 0) FinoraDivider(start = ListRowInset, end = ListRowInset)
                val chapter = topic.chapter
                val seen = topic in opened
                TopicRow(chapter.icon(), stringResource(chapter.title), stringResource(chapter.summary), seen, { onOpenTopic(topic) }, openLabel(seen))
            }
        }
    }
}

@Composable
private fun openLabel(seen: Boolean): String = stringResource(if (seen) R.string.guide_topic_again else R.string.guide_topic_open)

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
    Box(Modifier.fillMaxSize().pageBackground()) {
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
internal fun GuideLightPreview() = GuidePreviewBody(dark = false)

@Preview(name = "Guide dark", showBackground = true, heightDp = 1400)
@Composable
private fun GuideDarkPreview() = GuidePreviewBody(dark = true)
