# Task: Statistics keeps rendering while idle

**Status:** agreed (2026-11-19). **Measure first, then fix only what the measurement shows.**
Overview: [overview.md](overview.md).

## Observation

The screen was left idle for 3 s on the debug build, on the emulator:

| Screen       | Frames rendered in 3 s idle    |
|--------------|--------------------------------|
| Statistics   | 183 (about 60 fps, continuous) |
| Dashboard    | 0                              |
| Transactions | 0                              |
| Accounts     | 0                              |

The source is the infinite pulse of the "today" dot in `designsystem/chart/WaveChart.kt`, around
lines 139-146:

```kotlin
pulse.animateTo(
    1f,
    infiniteRepeatable(tween(PULSE_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse)
)
```

It runs while `pulsing = live && !sparkline && !instant`:

- **Dashboard** passes `live = pagerState.settledPage == index`
  (`ui/analytics/HomeChartPager.kt:117`). Its pulse only runs on the settled page, and Dashboard
  still measured 0 idle frames.
- **Statistics** uses `StatisticsTrendCard.kt:185`. It does not pass `live`, so it uses the default
  `true` and the pulse always runs.
- **The Statistics tags chart** (`StatisticsTags.kt:341`) also uses `WaveChart`. Whether it pulses
  as well still needs checking.

## What we want (user's decisions)

- **Keep the pulse.** The user likes how the dot pulses.
- **Redraw only the pulse.** The chart itself does not change while idle, so it should not be
  redrawn every frame. Only the pulsing dot should be.
- **Keep the gestures as they are.** That means the Dashboard chart pager swiping and the Statistics
  borderless/infinite scrolling of the trend chart (pan, zoom and slide).
- **No other work on idle.** Nothing else should run on an idle screen.

## What the code already does

`WaveChart` is already built to do this:

- **Chart body:** the fill, grain, blur glow, line and dots are drawn in one `Canvas` with
  `graphicsLayer(compositingStrategy = Offscreen)`. Its draw lambda does not read `progress` or
  `pulse`, so it should be recorded once and reused.
- **Draw-in:** the reveal clip and the zero line sit in a `drawWithContent` outside that layer.
- **Per-frame layer:** the pulse dot and selection marker live in a second `Canvas` with its own
  `graphicsLayer()` (around lines 300-335). They read `pulse.value` and `progress.value` only in the
  draw phase. Each pulse frame should re-record only this small layer, with no recomposition or
  layout.

So in theory an idle Statistics frame costs only a few circles. The 60 fps is expected, since the
pulse is an animation. What we don't know yet is **how expensive each of those frames really is**.

## Check first

On an idle Statistics screen, measure:

1. **Main-thread work per frame.** Is there `Recomposer:recompose` or `measureAndLayout` on each
   frame? There should be none, only `draw`.
2. **RenderThread and GPU time per frame.** Use the Perfetto trace, or "Profile HWUI rendering" bars
   in Developer options. Is the offscreen chart layer re-rendered, with grain and blur glow, on
   every frame? That would be the expensive case.
3. **Is it only the dot layer?** If the pulse is temporarily disabled, does the idle frame count
   drop to 0? That would prove nothing else is animating, such as the `unitAlpha` graphicsLayer, the
   `slide` lambda or the second chart in `StatisticsTags`.
4. **Does it continue off screen?** Does the pulse keep running while Statistics is fading out after
   a switch to another tab? That links to the cross-fade point in [overview.md](overview.md): the
   screen that is leaving should stop working.

Ideally, measure on a release build too. The release crash was fixed on 2026-11-20, so this is no
longer blocked.

## Possible fixes (pick by the measurement, not up front)

- **If the chart layer is re-rendered each frame:** find what invalidates it. Candidates are a state
  read inside the offscreen `Canvas`, the `slideLayer`/`bleed` modifiers shared by both canvases, or
  a parent `graphicsLayer` that re-records its children. Fix that so only the dot layer redraws.
- **If recomposition happens per frame:** move the offending state read into the draw phase, the
  same way the recent "read animated values in draw/layout phases" perf commit did.
- **If it's only the dot and the cost is tiny:** maybe nothing needs changing, apart from pausing
  the pulse while the screen is leaving or not visible.
- **Out of scope unless the user asks:** stopping the pulse after a few cycles. The user wants it to
  keep pulsing.
