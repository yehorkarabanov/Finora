package com.yehor.finora.ui.analytics

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.FloatExponentialDecaySpec
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.chart.WaveGestures
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.gesture.rubberBand
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.analytics.Bucket
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.ui.common.dateRange
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

/** After the last pan/pinch ends, the visible window becomes the selected period this much later. */
private const val COMMIT_DELAY_MS = 300L

/**
 * Whether the card shows [incoming] data (for that window) instead of what it shows ([shown], null: nothing yet) while
 * its window is [window]: its own window's data always, and during a pan any data of the same length, which the
 * slide offsets to where the window is, so a fast pan that outruns the loads keeps drawing the nearest data.
 */
internal fun keepsTrend(shown: ChartWindow?, incoming: ChartWindow, window: ChartWindow): Boolean =
    shown == null || incoming == window || incoming.days == window.days

/** A pan released slower than this (chart widths per second) just stops; faster carries on gliding. */
private const val MIN_MOMENTUM_WIDTHS_PER_S = 0.3f

/** How far (chart widths) the wave gives when a pan pushes on past today: a rubber-band limit, not a hard stop. */
private const val EDGE_GIVE_WIDTHS = 0.1f

/** How quickly a flicked pan's glide slows: above 1 stops sooner than a plain scroll (~0.45 width per width/s). */
private const val MOMENTUM_FRICTION = 1.5f

/** A bucket-unit switch fades the chart in from this alpha over [FinoraMotion.fade]. */
private const val UNIT_FADE_FROM = 0.15f

/**
 * The trend card: a wave of the selected period that the user drags through time and pinches to show
 * fewer or more days. [committed] is the selected period's window; while the fingers move the card
 * keeps its own window, asks for its data through [onPreview], and [onCommit]s it once the gesture has
 * settled. Tapping a point shows its value; the pill under the chart opens that bucket's transactions.
 *
 * Between data updates the wave slides with the fingers (a horizontal offset of the drawn data from the
 * card's window), so a drag moves every frame even while the next window's data is still loading. There
 * is one chart for the card's lifetime: a bucket-unit switch fades it instead of replacing it, so the
 * gesture in progress survives the switch.
 */
@Composable
internal fun StatsTrendCard(
    trend: StatsTrend?,
    committed: ChartWindow,
    today: LocalDate,
    currentName: String,
    previousName: String?,
    onPreview: (ChartWindow) -> Unit,
    onCommit: (ChartWindow) -> Unit,
    onOpenBucket: (StatsTrend, Bucket) -> Unit,
    modifier: Modifier = Modifier,
) {
    var window by remember { mutableStateOf(committed) }
    var active by remember { mutableStateOf(false) }
    var gestureEnds by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<Int?>(null) }
    val gesture = remember { WindowGesture() }
    // Sub-day pan not yet turned into a window change, for the frame-by-frame slide.
    var pendingDays by remember { mutableFloatStateOf(0f) }
    val currentToday by rememberUpdatedState(today)

    // A period picked elsewhere (segments, arrows, wheels) or a commit landing moves the card's window.
    LaunchedEffect(committed) {
        if (!active) {
            window = committed
            gesture.reset()
            pendingDays = 0f
        }
    }
    LaunchedEffect(gestureEnds) {
        if (gestureEnds == 0) return@LaunchedEffect
        delay(COMMIT_DELAY_MS)
        if (!active) onCommit(window)
    }
    // The newest data that fits the card's window: its own, or one of the same length that the slide offsets while a
    // fast pan outruns the loads. A different length (a pinch) waits for its own data.
    var shown by remember { mutableStateOf(trend) }
    LaunchedEffect(trend, window) {
        if (trend != null && keepsTrend(shown?.window, trend.window, window)) shown = trend
    }

    fun moveTo(next: ChartWindow) {
        if (next == window) return
        window = next
        selected = null
        onPreview(next)
    }
    val scope = rememberCoroutineScope()
    val reduceMotionPan = rememberReduceMotion()
    // The glide a flicked pan carries on with after release; a new touch stops it where it is.
    var momentum by remember { mutableStateOf<Job?>(null) }
    fun canPan(forward: Boolean) = !forward || window.end.isBefore(currentToday)
    // A pan pushed on past today: the finger's extra travel (chart widths) and the wave's rubber-banded give.
    var edgeTravel by remember { mutableFloatStateOf(0f) }
    // When the window last moved (finger or glide), so data catching up with a pan never replays the draw-in.
    val movedAt = remember { longArrayOf(Long.MIN_VALUE / 2) }
    val edgeGive = remember { Animatable(0f) }
    fun panBy(fraction: Float) {
        active = true
        movedAt[0] = SystemClock.uptimeMillis()
        var rest = fraction
        if (edgeTravel > 0f && rest < 0f) {
            // Pulling back undoes the give before the window moves again.
            val used = maxOf(rest, -edgeTravel)
            edgeTravel += used
            rest -= used
        } else if (rest > 0f && !canPan(true)) {
            edgeTravel += rest
            rest = 0f
        }
        if (!reduceMotionPan) scope.launch { edgeGive.snapTo(rubberBand(edgeTravel, EDGE_GIVE_WIDTHS)) }
        if (rest != 0f) moveTo(gesture.pan(window, rest, currentToday))
        pendingDays = gesture.pendingDays.toFloat()
    }
    fun endGesture() {
        edgeTravel = 0f
        if (edgeGive.value != 0f) scope.launch { edgeGive.animateTo(0f, FinoraMotion.settle()) }
        active = false
        gesture.reset()
        pendingDays = 0f
        gestureEnds++
    }
    fun stopMomentum() {
        momentum?.let {
            momentum = null
            it.cancel()
        }
    }
    val gestures = WaveGestures(
        onPan = { fraction ->
            stopMomentum()
            panBy(fraction)
        },
        onZoom = { scale, focus ->
            stopMomentum()
            active = true
            moveTo(gesture.zoom(window, scale, focus, currentToday))
        },
        onGestureEnd = { velocity ->
            if (reduceMotionPan || abs(velocity) < MIN_MOMENTUM_WIDTHS_PER_S) {
                endGesture()
            } else {
                // A flick keeps the window moving and slows to a stop (exponential decay, like a scroll), then commits.
                momentum = scope.launch {
                    val self = coroutineContext[Job]
                    try {
                        var last = 0f
                        animateDecay(0f, velocity, FloatExponentialDecaySpec(frictionMultiplier = MOMENTUM_FRICTION)) { value, _ ->
                            val step = value - last
                            last = value
                            // Today's edge: nothing more to show, the glide just ends there.
                            if (!canPan(step > 0f)) this.cancel() else panBy(step)
                        }
                    } finally {
                        // Stopped by a new touch: that gesture ends itself. Otherwise the glide ends this one.
                        if (momentum === self) {
                            momentum = null
                            endGesture()
                        }
                    }
                }
            }
        },
        canPan = ::canPan,
    )

    val data = shown
    GroupedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(top = FinoraSpacing.md, bottom = FinoraSpacing.md)) {
            TrendHeader(data, Modifier.padding(horizontal = FinoraSpacing.lg))
            val reduceMotion = rememberReduceMotion()
            // A bucket-unit switch fades the one chart back in (no second instance, no lost gesture).
            val unitAlpha = remember { Animatable(1f) }
            var drawnUnit by remember { mutableStateOf(data?.unit) }
            LaunchedEffect(data?.unit) {
                val unit = data?.unit
                if (unit != null && drawnUnit != null && unit != drawnUnit && !reduceMotion) {
                    unitAlpha.snapTo(UNIT_FADE_FROM)
                    unitAlpha.animateTo(1f, FinoraMotion.fade())
                }
                drawnUnit = unit
            }
            // Days between the drawn data and the card's window (same length only: a pinch just waits).
            val slideDays: () -> Float = {
                val t = data
                if (t == null || t.window.days != window.days) {
                    0f
                } else {
                    val days = java.time.temporal.ChronoUnit.DAYS.between(t.window.start, window.start) + pendingDays
                    days.coerceIn(-window.days.toFloat(), window.days.toFloat())
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    // Clip only sideways (the slide), keeping the chart's vertical glow; the 16dp padding
                    // leaves room for its sideways bleed at rest.
                    .drawWithContent {
                        clipRect(
                            0f,
                            -size.height,
                            size.width,
                            size.height * 2
                        ) { this@drawWithContent.drawContent() }
                    }
                    .padding(horizontal = FinoraSpacing.lg)
                    .padding(top = FinoraSpacing.sm)
                    .height(WaveChartHeight)
                    .graphicsLayer { alpha = unitAlpha.value },
            ) {
                val t = data
                if (t != null && t.values.isNotEmpty()) {
                    val locale = LocalConfiguration.current.locales[0]
                    val none = stringResource(R.string.analytics_none)
                    val live = rememberScreenLive()
                    WaveChart(
                        values = t.values,
                        modifier = Modifier.fillMaxSize(),
                        compare = t.compare,
                        selectedIndex = selected?.takeIf { it in t.values.indices },
                        onSelect = { selected = it },
                        label = { i -> bucketBubble(t, i, locale, today, none) },
                        gestures = gestures,
                        slide = { -slideDays() / (window.days - 1).coerceAtLeast(1) - edgeGive.value },
                        live = live,
                        movedAt = { movedAt[0] },
                    )
                }
            }
            if (data != null && data.buckets.isNotEmpty()) {
                TrendAxis(
                    data,
                    today,
                    Modifier
                        .padding(horizontal = FinoraSpacing.lg, vertical = FinoraSpacing.xs)
                        .graphicsLayer { alpha = unitAlpha.value },
                )
            }
            val pick = selected?.let { i -> data?.buckets?.getOrNull(i) }
            if (data != null && pick != null) {
                val locale = LocalConfiguration.current.locales[0]
                FilterPill(
                    label = stringResource(R.string.stats_open_bucket, bucketName(pick, data.unit, today, locale)),
                    active = false,
                    onClick = { onOpenBucket(data, pick) },
                    modifier = Modifier.padding(horizontal = FinoraSpacing.lg, vertical = FinoraSpacing.xs),
                )
            }
            if (data?.compare != null && previousName != null) {
                TrendLegend(currentName, previousName, Modifier
                    .padding(horizontal = FinoraSpacing.lg)
                    .padding(top = FinoraSpacing.sm))
            }
        }
    }
}

/**
 * True only while this screen's back stack entry is RESUMED: not while it is still entering (the
 * transition has not settled) or already leaving. Gates the WaveChart "today" pulse so an idle or
 * off-screen Statistics or Home requests no frames.
 */
@Composable
internal fun rememberScreenLive(): Boolean {
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return state.isAtLeast(Lifecycle.State.RESUMED)
}

/** "Daily spending" and "Avg 47.00 zł / day". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrendHeader(trend: StatsTrend?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val monthly = trend?.unit == BucketUnit.MONTH
    val income = trend?.measure == Measure.INCOME
    val title = stringResource(
        when {
            income && monthly -> R.string.stats_monthly_income
            income -> R.string.stats_daily_income
            monthly -> R.string.stats_monthly_spending
            else -> R.string.stats_daily_spending
        },
    )
    // FlowRow, not Row + weight: on a narrow screen or a large font the average drops to its own
    // line instead of squeezing the title to a letter or two per line.
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(end = FinoraSpacing.sm),
        )
        val average = trend?.average
        if (average != null) {
            val amount = (if (average.basis.usesConversion) "≈ " else "") + average.format()
            val line = stringResource(if (monthly) R.string.stats_avg_month else R.string.stats_avg_day, amount)
            val at = line.indexOf(amount)
            Text(
                buildAnnotatedString {
                    if (at < 0) {
                        append(line)
                    } else {
                        append(line.substring(0, at))
                        withStyle(SpanStyle(color = scheme.onSurface)) {
                            append(amount)
                        }
                        append(line.substring(at + amount.length))
                    }
                },
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** First, middle and last bucket dates under the wave. */
@Composable
internal fun TrendAxis(trend: StatsTrend, today: LocalDate, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val buckets = trend.buckets
    val picks = listOf(0, buckets.lastIndex / 2, buckets.lastIndex).distinct()
    Row(modifier.fillMaxWidth(), horizontalArrangement = if (picks.size == 1) Arrangement.Center else Arrangement.SpaceBetween) {
        picks.forEach { i ->
            Text(
                axisName(buckets[i], trend.unit, buckets, today, locale),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Solid mint "This period" next to dashed grey "previous". */
@Composable
internal fun TrendLegend(current: String, previous: String, modifier: Modifier = Modifier) {
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.finance.income
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LegendSwatch(line, dashed = false)
        Text(current, style = MaterialTheme.typography.labelSmall, color = variant, modifier = Modifier.padding(start = FinoraSpacing.xs))
        Spacer(Modifier.width(FinoraSpacing.md))
        LegendSwatch(variant, dashed = true)
        Text(previous, style = MaterialTheme.typography.labelSmall, color = variant, modifier = Modifier.padding(start = FinoraSpacing.xs))
    }
}

/** Length of the line sample in the legend. */
private val LegendLineWidth = 14.dp

/** Room for the line sample's stroke. */
private val LegendLineHeight = 4.dp

/** Dash of the "previous" sample; two and a half dashes fit its length. */
private val LegendDash = 3.dp

/** Gap between the dashes. */
private val LegendGap = 2.dp

@Composable
private fun LegendSwatch(color: Color, dashed: Boolean) {
    Canvas(Modifier.size(LegendLineWidth, LegendLineHeight)) {
        drawLine(
            color,
            Offset(0f, size.height / 2),
            Offset(size.width, size.height / 2),
            strokeWidth = FinoraSize.ring.toPx(),
            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(LegendDash.toPx(), LegendGap.toPx())) else null,
        )
    }
}

/** "Nov 18" for a day, "November 2026" for a month (clipped months show their date range). */
private fun bucketName(bucket: Bucket, unit: BucketUnit, today: LocalDate, locale: Locale): String = when (unit) {
    BucketUnit.DAY -> shortDate(bucket.fromDate, today, locale)
    else -> {
        val wholeMonth = bucket.fromDate.dayOfMonth == 1 && bucket.toDateInclusive == bucket.fromDate.withDayOfMonth(bucket.fromDate.lengthOfMonth())
        if (wholeMonth) {
            monthYearName(bucket.fromDate, locale)
        } else {
            dateRange(
                shortDate(bucket.fromDate, today, locale),
                shortDate(bucket.toDateInclusive, today, locale)
            )
        }
    }
}

private fun axisName(bucket: Bucket, unit: BucketUnit, all: List<Bucket>, today: LocalDate, locale: Locale): String = when (unit) {
    BucketUnit.DAY -> shortDate(bucket.fromDate, today, locale)
    else -> {
        val spansYears = all.first().fromDate.year != all.last().fromDate.year || all.first().fromDate.year != today.year
        bucket.fromDate.format(bestPattern(locale, if (spansYears) "MMMyy" else "LLL"))
    }
}

/** "Nov 18 · 210.00 zł". */
private fun bucketBubble(trend: StatsTrend, index: Int, locale: Locale, today: LocalDate, none: String): String {
    val bucket = trend.buckets.getOrNull(index) ?: return none
    val minor = trend.values.getOrNull(index)
    val amount = if (minor == null) none else Estimate(minor, trend.currency, EstimateBasis.NATIVE).format()
    return "${bucketName(bucket, trend.unit, today, locale)} · $amount"
}
