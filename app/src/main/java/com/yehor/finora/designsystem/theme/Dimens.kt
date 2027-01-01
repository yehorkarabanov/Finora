package com.yehor.finora.designsystem.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Every size of the app: the scales ([FinoraSpacing], [FinoraSize], [Corners], [IconSize]) and then [Dimens], the sizes of single
 * components and screens. What only one style draws is in the file of the style. No other file
 * writes a number of dp or sp (`DesignSystemBoundaryTest`).
 */

/**
 * Spacing scale on a 4dp grid: the only values for padding, `spacedBy` gaps and `Spacer`s.
 * The more related two things are, the smaller the gap: 4/8/12 inside a component, 16 between
 * components, 24+ between sections. See `docs/ui-design-system.md`.
 */
object FinoraSpacing {
    /** Tightest links: icon ↔ text, label ↔ value, amount ↔ currency, badge inner padding. */
    val xs: Dp = 4.dp

    /** Related items: gaps between chips/pills, title ↔ subtitle, small button padding. */
    val sm: Dp = 8.dp

    /** Inside grouped lists: vertical row padding, icon ↔ title in rows, fields in a card. */
    val md: Dp = 12.dp

    /** Default: card inner padding, gaps between cards/blocks, dialog and sheet content gaps. */
    val lg: Dp = 16.dp

    /** Screen edge: the horizontal margin against the screen edge. */
    val xl: Dp = 20.dp

    /** Between sections on a screen, dialog padding and the space above its buttons. */
    val xxl: Dp = 24.dp

    /** Large breaks: header ↔ content, space around empty states. */
    val xxxl: Dp = 32.dp

    /** Hero and empty-state vertical spacing, bottom room for FAB / nav bar scroll content. */
    val huge: Dp = 48.dp
}

/**
 * Size scale of the shared elements: the only values for icon circles, pills, buttons, rows and lines. A size of
 * one component is in [Dimens]. See `docs/ui-design-system.md`.
 */
object FinoraSize {
    /** Icon circle of a nested row (third category level) and of the account selector pill. */
    val badgeSm: Dp = 32.dp

    /** Icon circle of every row and form field; the default of `RoundIcon` and `IconBadge`. */
    val badge: Dp = 36.dp

    /** Icon circle of a header: dialogs, category drill-down, the top category level. */
    val badgeLg: Dp = 44.dp

    /** Empty states and hero icons. */
    val badgeXl: Dp = 64.dp

    /** Visible height of a pill or chip. */
    val pill: Dp = 32.dp

    /** Visible height of `SoftButton` and `TextAction`. */
    val buttonSm: Dp = 36.dp

    /** Primary and secondary buttons. */
    val button: Dp = 52.dp

    /** Minimum touch target and its placeholders. */
    val touch: Dp = 48.dp

    /** Minimum height of a `ListRow`, built into it. */
    val row: Dp = 64.dp

    /** The dot beside a label, and the one that marks something new. */
    val dot: Dp = 7.dp

    /** The line of a dot that is a ring. */
    val dotRing: Dp = 1.5.dp

    /** Thickness of a bar that shows a share, and room for a line in a legend. */
    val track: Dp = 4.dp

    /** Lines and borders. */
    val hairline: Dp = 1.dp

    /** Selection rings. */
    val ring: Dp = 2.dp
}

/**
 * Corners, on the same grid: every radius of a corner in the app. A style picks from them ([StyleShapes]), and the app reads
 * them as [FinoraRadius] and [FinoraShape].
 */
object Corners {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp
    val xxl: Dp = 24.dp

    /** Sheets and dialogs, and in the guide the screen of the drawn phone and the foot of Nora's arch. */
    val sheet: Dp = 28.dp

    /** The drawn phone: the corner of its screen and the 10dp rim. */
    val phone: Dp = 38.dp
}

/** Icon size scale. */
object IconSize {
    /** Inside badges. */
    val Tiny: Dp = 12.dp

    /** Inside pills, chips, small buttons and next to small text. */
    val Small: Dp = 16.dp

    /** Trailing dropdown carets in selector pills. */
    val Medium: Dp = 20.dp

    /** IconButtons and list leading icons. */
    val Default: Dp = 24.dp
}

/** Sizes that are on no scale, by the part of the app that they belong to. */
object Dimens {
    /** Charts and their legends. */
    object Chart {
        /** Length of the line sample in the legend. */
        val LegendLineWidth: Dp = 14.dp

        /** Dash of the "previous" sample; two and a half dashes fit its length. */
        val LegendDash: Dp = 3.dp

        /** Gap between the dashes. */
        val LegendGap: Dp = 2.dp

        /** The donut across. */
        val DonutDiameter: Dp = 176.dp

        /** Thickness of the donut. */
        val DonutStroke: Dp = 18.dp

        /** Height of `TrendBars`. */
        val BarsHeight: Dp = 120.dp

        /** A bar with any money in it is never flatter. */
        val BarMinHeight: Dp = 2.dp

        /** Thickness of a split bar. */
        val SplitHeight: Dp = 10.dp

        /** The line of a wave. */
        val WaveStroke: Dp = 2.75.dp

        /** The line of a sparkline. */
        val SparklineStroke: Dp = 2.dp

        /** Radius of the glow of the live point, before it spreads. */
        val LivePulse: Dp = 8.dp

        /** Radius of the rim around the live point. */
        val LiveRim: Dp = 6.dp

        /** Radius of the live point. */
        val LiveDot: Dp = 4.dp

        /** Radius of the glow of the picked point. */
        val PickedGlow: Dp = 9.dp

        /** Radius of the picked point. */
        val PickedDot: Dp = 5.dp

        /** The ring around the picked point. */
        val PickedRing: Dp = 2.5.dp

        /** The line of the previous period. */
        val CompareStroke: Dp = 1.5.dp

        /** Dashes of the guide and of the previous period, of the line of zero, and the wider gap between them. */
        val Dash: Dp = 3.dp
        val ZeroDash: Dp = 4.dp
        val DashGap: Dp = 5.dp

        /** How far the glow under the line is blurred. */
        val GlowBlur: Dp = 10.dp
    }

    /** Buttons. */
    object Button {
        /** Depth of the mint glow under the button. */
        val Glow: Dp = 8.dp

        /** Circle of a quick action: bigger than a row icon, it is the target itself. */
        val QuickAction: Dp = 56.dp

        /** Visible circle inside the touch target. */
        val RoundIconButton: Dp = 40.dp
    }

    /** Badges, spinners, texts and other parts that only show something. */
    object Display {
        /** The red dot, smaller than a `LabelDot` beside a label of ordinary size. */
        val BetaDotSize: Dp = 5.dp

        /** Height of the badge, and its width for one digit. */
        val CountBadgeSize: Dp = 20.dp

        /** A flick down this fast closes the popup whatever the distance. */
        val PopupFlingVelocity: Dp = 400.dp

        /** How far the popup can be pulled up, where there is nothing to reach. */
        val PopupPullLimit: Dp = 24.dp

        /** Diameter of a spinner that stands on its own. */
        val Spinner: Dp = 40.dp

        /** Stroke of a spinner that stands on its own. */
        val SpinnerStroke: Dp = 3.dp

        /** Diameter of a spinner beside text: the size of a small icon. */
        val SpinnerSmall: Dp = 16.dp

        /** Stroke of a spinner beside text. */
        val SpinnerSmallStroke: Dp = 2.dp

        /** Enough lines to see what the text is, not so many that it pushes the page away. */
        val ScrollableTextHeight: Dp = 180.dp
    }

    /** Fields, pickers, wheels and the calendar. */
    object Input {
        /** Circle of the selected day and height of the range band, inside a `CellHeight` cell. */
        val CalendarDay: Dp = 40.dp

        /** The row of weekday letters above the grid. */
        val CalendarWeekdays: Dp = 32.dp

        /** Outline of today: heavier than a hairline, lighter than a selection ring. */
        val CalendarTodayRing: Dp = 1.5.dp

        /** The dot under a day. */
        val CalendarDayMark: Dp = 3.dp

        /** A look of the app in small, to choose it by. */
        val LookSketch: Dp = 112.dp

        /** A card on it. */
        val LookSketchCard: Dp = 18.dp

        /** The button on it. */
        val LookSketchButton: Dp = 10.dp

        /** Outline of the look that is chosen. */
        val LookRing: Dp = 1.5.dp

        /** A person in a pill. */
        val PillPerson: Dp = 24.dp

        /** Between the two headline sizes: large, and a name of three words still fits on two lines. */
        val HeadlineTextSize: TextUnit = 26.sp

        /** Column of one shortcut: its badge and a one-line name. */
        val ShortcutWidth: Dp = 68.dp

        /** One row of a wheel; five of them are visible. */
        val WheelItemHeight: Dp = 44.dp

        /** Text of the row in the band; its neighbours are a step smaller, like a drum turning away. */
        val WheelTextSize: TextUnit = 20.sp

        /** Text of the rows around the band. */
        val WheelNeighbourTextSize: TextUnit = 17.sp
    }

    /** Pages and what sticks to their top. */
    object Layout {
        /** Three segments of 48dp in their track. */
        val CompactSwitcherWidth: Dp = 152.dp

        /** Below this width a name and an amount do not stand on one line. */
        val NarrowScreen: Dp = 350.dp

        /** A sheet on a screen lower than this has room for little more than its own title and button. */
        val LowScreen: Dp = 440.dp

        /** The pill of a header in a look of glass cards. */
        val StickyPillHeight: Dp = 34.dp
    }

    /** Rows and their dragging. */
    object Lists {
        /** Depth of the zones at the top and bottom of the host's visible window that scroll it. */
        val AutoScrollEdge: Dp = 64.dp

        /** Scroll speed per second at the zone's outer edge (and beyond). */
        val AutoScrollMaxSpeed: Dp = 1200.dp

        /** Shadow of the row being dragged. */
        val LiftElevation: Dp = 8.dp

        /** An outcome belongs to the row above it and stands closer. */
        val OutcomeHeight: Dp = 34.dp

        /** The least height of a condition: a few of them stand closer than the rows of a list. */
        val ConditionHeight: Dp = 52.dp

        /** The dot of what a row names. */
        val TintDot: Dp = 9.dp
    }

    /** The "more" menu. */
    object Menu {
        /** The least height of a tile. */
        val TileHeight: Dp = 72.dp
    }

    /** The tab bar and the add button. */
    object Slider {
        val Handle: Dp = 20.dp
        val Line: Dp = 4.dp
    }

    object Navigation {
        /** How far the button slides down while it hides. */
        val AddFabHideDistance: Dp = 80.dp

        /** Shadow of the closed button. */
        val AddFabElevation: Dp = 8.dp

        /** How far a speed dial row rises into place. */
        val DialRise: Dp = 20.dp

        /** Circle of a speed dial row: a little smaller than the button it grows from. */
        val DialCircle: Dp = 46.dp

        /** So far in one direction before the bar changes: a finger that only rests does not move it. */
        val FoldSlack: Dp = 8.dp

        /** A list has to be this far from its top. */
        val FoldStart: Dp = 12.dp

        /** The pill, 56dp, and the room under it. */
        val PillTop: Dp = 72.dp

        /** How wide the ring of light is. */
        val HoldWaveWidth: Dp = 46.dp

        /** The whole floating bar. */
        val BarHeight: Dp = 56.dp

        /** Pill of the active tab, inside its touch target. */
        val ActiveTabHeight: Dp = 42.dp

        /** The scrim starts just above the floating bar. */
        val FadeHeight: Dp = 96.dp

        /** Gap between the last list row and the top of the shell FAB. */
        val AddFabGap: Dp = 24.dp

        /** The add button sits this far above the system nav inset: the nav bar (16dp margin + 56dp) and a 12dp gap. */
        val AddFabBottom: Dp = 84.dp

        /** Minimum height of the add button. */
        val AddFabHeight: Dp = 52.dp
    }

    /** Sheets, and the details of an operation. */
    object Sheet {
        /** The line between the two ends of an amount: a label and a large number. */
        val AmountEnds: Dp = 52.dp

        /** How far the amount block rises while a sheet covers the keypad. */
        val AmountLift: Dp = 24.dp

        /** Shadow of the sheet over the keypad behind it. */
        val SheetElevation: Dp = 16.dp

        /** Tappable strip around the drag handle. */
        val HandleArea: Dp = 28.dp

        /** Length of the drag handle. */
        val HandleWidth: Dp = 36.dp

        /** Thickness of the drag handle. */
        val HandleThickness: Dp = 4.dp

        /** Column of the arrow between the two month wheels, and of the gap above it. */
        val WheelsArrowWidth: Dp = 24.dp

        /** Column of the codes in the list of currencies. */
        val CurrencyCodeWidth: TextUnit = 48.sp

        /** Dragged down this far, the sheet closes when let go. */
        val DragDismissDistance: Dp = 80.dp

        /** A downward fling at least this fast (per second) dismisses from anywhere. In dp, so it feels the same on any screen. */
        val DragDismissVelocity: Dp = 440.dp

        /** Let go while pushing back up at least this fast (per second) and the sheet stays, even below [DragDismissDistance]. */
        val DragKeepVelocity: Dp = 100.dp

        /** How far the sheet can be pulled above its resting place: a rubber-band limit, not a hard stop. */
        val OverscrollLimit: Dp = 32.dp

        /** A sheet dismissed by a slow drag still leaves at least this fast (per second), so it never crawls off. */
        val MinFlyOutVelocity: Dp = 720.dp
    }

    /** The shared swipe. */
    object Gesture {
        /** A fling must also cover at least this horizontal distance, so a quick twitch is not a swipe. */
        val SwipeFlingDistance: Dp = 24.dp

        /**
         * A fling must be at least this fast (per second) to swipe short of `SWIPE_DISTANCE_FRACTION`. The platform's
         * minimum fling (~50dp/s) let almost any slow release switch; this matches a pager's snap threshold.
         */
        val SwipeFlingVelocity: Dp = 400.dp
    }

    /** How far things move. */
    object Motion {
        /** How far the holes are from each other. */
        val HoleStep: Dp = 15.dp

        /** How far a drill-down level slides as it fades: a short shift, not a full-width page turn. */
        val DrillShift: Dp = 30.dp

        /** From how far below its place a tile of a menu rises. */
        val MenuRise: Dp = 12.dp
    }

    /** Accounts. */
    object Accounts {
        /** The balance trend at the bottom of the header card. */
        val TrendHeight: Dp = 56.dp

        /** The same with a board of dots, which needs its rows. */
        val DottedTrendHeight: Dp = 78.dp

        /** Fixed slot of a row's sparkline. */
        val SparklineWidth: Dp = 52.dp

        /** Height of a row's sparkline: as tall as the balance beside it. */
        val SparklineHeight: Dp = 22.dp

        /** Column of the balance and its change, so the sparklines of all rows line up. */
        val BalanceMinWidth: Dp = 78.dp

    }

    /** Home and Statistics. */
    object Analytics {
        /** Height of the small balance wave. */
        val BalanceWaveHeight: Dp = 72.dp

        /** Height of the main wave on Home and Statistics. */
        val WaveChartHeight: Dp = 150.dp

        /** Color dot before a legend entry. */
        val LegendDotSize: Dp = 8.dp

        /** Page dot. */
        val PageDot: Dp = 6.dp

        /** The current page's dot, stretched to a pill. */
        val OpenPageDotWidth: Dp = 18.dp

        /** The chart under a line with its amount: seven rows of dots, so that the actions under it are clear of the bar on 360x800. */
        val ReadoutChartHeight: Dp = 64.dp

        /** Horizontal travel that steps the Statistics period by one. */
        val PeriodSwipeThreshold: Dp = 48.dp

        /** How far the title gives when dragged forward with no later period: a rubber-band limit. */
        val PeriodSwipeEdgeLimit: Dp = 24.dp

        /** Width of the Spent | Earned switch beside a title. */
        val TwoMeasuresWidth: Dp = 184.dp

        /** Width of the Any | All switch beside its label. */
        val MatchModeWidth: Dp = 220.dp

        /** Width of the Spent | Earned | Moved switch beside a title. */
        val ThreeMeasuresWidth: Dp = 232.dp

        /** Height of the "Over time" wave, smaller than the tab's main chart. */
        val OverTimeChartHeight: Dp = 110.dp

        /** Columns of dots need less room than a line and its bubble. */
        val DottedChartHeight: Dp = 112.dp
    }

    /** Categories. */
    object Categories {
        /** Moves the icon down to the middle of the first text line. */
        val ImpactIconDrop: Dp = 2.dp

        /** The circle of a category that the form is about. */
        val FaceSize: Dp = 74.dp

        /** The icon on it. */
        val FaceIcon: Dp = 32.dp
    }

    /** Pickers of several screens. */
    object Common {
        /** Column width of the icon grid: a touch target and some air. */
        val IconCell: Dp = 56.dp

        /** The circle of the chosen icon in a grid of bare icons. */
        val ChosenIcon: Dp = 44.dp

        /** The widest that a value at the end of a row is. */
        val RowValue: Dp = 200.dp

        /** The pencil on the edge of an emblem that can be changed. */
        val EditMark: Dp = 24.dp

        /** With less height than this an emblem would leave no room for what is under it. */
        val EmblemRoom: Dp = 400.dp
    }

    /** Copies and restore. */
    object Data {
        /** The comparison table needs more room than a platform dialog; on a tablet it stops here. */
        val DialogMaxWidth: Dp = 420.dp
    }

    /** The editor of an operation: its amount, keys and shelf. */
    object Editor {
        /** Smallest error text, used only when a large font scale meets a short screen: still about 16dp there. */
        val MinErrorSize: TextUnit = 8.sp

        /** Step for up to 11 characters ("−12 345.67 $"). */
        val LongAmountSize: TextUnit = 46.sp

        /** Step for up to 14 characters. */
        val LongerAmountSize: TextUnit = 38.sp

        /** The last step, for the longest numbers. */
        val LongestAmountSize: TextUnit = 30.sp

        /** Width of the keypad caret. */
        val CaretWidth: Dp = 2.dp

        /** Key height on a tall screen. */
        val DefaultKeyHeight: Dp = 58.dp

        /** Brings the brackets up to the optical middle of the key. */
        val BracketLift: Dp = 2.dp

        /** A longer account name is cut, so the balance beside it always fits. */
        val PillNameMaxWidth: Dp = 180.dp

        /** Room from which the full layout fits. */
        val TallScreen: Dp = 660.dp

        /** Room from which the quick-amount pills still fit, over smaller keys. */
        val MediumScreen: Dp = 600.dp

        /** Key height between the tall layout and the touch minimum. */
        val MediumKeyHeight: Dp = 52.dp

        /** The editor's amount on a tall screen; long numbers step down from it, see `EditorAmount`. */
        val LargeAmountSize: TextUnit = 56.sp

        /** The amount on a medium screen. */
        val MediumAmountSize: TextUnit = 48.sp

        /** The amount on the shortest screens and in the details header. */
        val SmallAmountSize: TextUnit = 44.sp

        /** The shelf never gets shorter than this, however little room is left. */
        val ShelfMinHeight: Dp = 240.dp

        /** Room kept above the shelf for the shrunken top bar, amount and account pill. */
        val ShelfTopClearance: Dp = 190.dp

        /** Top spacer + 48dp top bar: the area the scrim leaves uncovered. */
        val TopBarClearance: Dp = 56.dp
    }

    /** Recurring payments. */
    object Recurring {
        /** Room for `INTERVAL_DIGITS` digits between the step buttons. */
        val IntervalFieldWidth: Dp = 56.dp
    }

    /** Settings. */
    object Settings {
        /** The two ways to show a converted amount, at the end of their row. */
        val RoundingChoice: Dp = 104.dp
    }

    /** Split bills. */
    object Split {
        /** Above this room the title stays while the keypad is open. */
        val RoomForHeader: Dp = 600.dp

        /** What the keypad half needs besides its four rows of keys, with one row of the list. */
        val RoomBesideKeys: Dp = 380.dp

        /** Room for the symbol and "%"; the segments scroll at a large font scale. */
        val UnitWidth: Dp = 88.dp
    }

    /** The guide: Nora, the drawn phone and the scenes. Measures of a drawing, not of the app. */
    object Guide {
        /** Width the drawn screen is laid out at: a common phone, so the app's own components look as they do for real. */
        val PhoneScreenWidth: Dp = 360.dp

        /** Height the drawn screen is laid out at. */
        val PhoneScreenHeight: Dp = 740.dp

        /** The dark rim around the screen. */
        val Bezel: Dp = 10.dp

        /** The status bar above the drawn screen. */
        val PhoneStatusBarHeight: Dp = 36.dp

        /** The camera hole in the middle of the status bar. */
        val CameraHole: Dp = 12.dp

        /** The battery in the status bar. */
        val BatteryWidth: Dp = 22.dp

        /** Its height. */
        val BatteryHeight: Dp = 11.dp

        /** The battery's charge, inside its outline. */
        val BatteryInset: Dp = 2.dp

        /** The gesture line at the bottom of the screen. */
        val GestureLineWidth: Dp = 108.dp

        /** Its thickness. */
        val GestureLineHeight: Dp = 4.dp

        /** How far the bubble's tail sticks out above it. */
        val BubbleTailHeight: Dp = 10.dp

        /** Width of the tail where it leaves the bubble. */
        val BubbleTailWidth: Dp = 22.dp

        /** How far the tip leans towards the speaker. */
        val BubbleTailLean: Dp = 6.dp

        /** Thickness of a segment. */
        val SegmentHeight: Dp = 4.dp

        /** The player keeps a phone's proportions on a tablet or a folded-out screen. */
        val PlayerMaxWidth: Dp = 480.dp

        /** Nora beside the phone: wide enough to read her face, narrow enough to leave the phone its room. */
        val NoraWidth: Dp = 196.dp

        /** On a low screen (landscape, split screen) the phone stands beside the text instead of above it. */
        val SideBySideBelow: Dp = 520.dp

        /** Below this the picture would only be a smudge: large text on a small phone leaves room for Nora alone. */
        val StageMinHeight: Dp = 140.dp

        /** Nora above her greeting in the table of contents. */
        val HostWidth: Dp = 280.dp

        /** The pages keep a phone's width on a tablet. */
        val PageMaxWidth: Dp = 480.dp

        /** Nora's portrait on the first and the last page, at its largest. */
        val PortraitMaxHeight: Dp = 380.dp

        /** Below this there is more hair than face: then the words have the page to themselves. */
        val PortraitMinHeight: Dp = 96.dp

        /** Nora in the sheet that changes her: the names and what she says need the rest of it. */
        val SheetPortraitHeight: Dp = 220.dp

        /** Where the menu of the first category opens: at its button. */
        val MenuTop: Dp = 60.dp

        /** What stands above the rows of `CloudSection`. */
        val SectionTitleHeight: Dp = 32.dp

        /** Its switch with the line about the last copy. */
        val SwitchRowHeight: Dp = 61.dp

        /** The same as a tile: the icon over the two lines. */
        val SwitchTileHeight: Dp = 130.dp

        /** The warning that there is no lock: two lines and what a tap does. */
        val WarningRowHeight: Dp = 82.dp

        /** Height of a `SearchField`. */
        val SearchHeight: Dp = 56.dp

        /** How far the middle row of the add button's choices is above the button's foot: the button, one row and two gaps. */
        val MiddleDialRow: Dp = 122.dp

        /** What the drawn phone has room for of the text for the AI. */
        val PromptHeight: Dp = 120.dp

        /** The chart on the drawn Home: lower than the real one, so the recent entries fit below. */
        val HomeChartHeight: Dp = 120.dp

        /** An app's icon on a phone's home screen. */
        val AppIconSize: Dp = 60.dp

        /** Launchers cut an adaptive icon's 72dp out of its 108dp picture; the same proportion for [AppIconSize]. */
        val AppPictureSize: Dp = 90.dp

        /** The widest a message gets, so both sides of the chat stay apart. */
        val MessageMaxWidth: Dp = 280.dp

        /** The fingerprint on `UnlockPrompt`: as large as a fingertip. */
        val FingerprintSize: Dp = 72.dp

        /** How thick its lines are. */
        val FingerprintLine: Dp = 4.dp

        /** Height of a line with its amount and share. */
        val SpentLineHeight: Dp = 72.dp

        /** The chart on the drawn Stats tab. */
        val StatsChartHeight: Dp = 110.dp

        /** Keys of the drawn keypad: the smallest the app itself uses, so an amount and its button fit below each other. */
        val SceneKeyHeight: Dp = 52.dp

        /** The grab handle of a drawn sheet. */
        val SheetHandleWidth: Dp = 32.dp

        /** Its thickness. */
        val SheetHandleHeight: Dp = 4.dp

        /** How far the icons of `RecentCategoriesRow` are below its top: its gap, its label and the gap under it. */
        val RecentTop: Dp = 40.dp

        /** The room of one category in `RecentCategoriesRow`. */
        val RecentItem: Dp = 68.dp

        /** How far "Several" is under the top of the picker: the search and the gap below it. */
        val SeveralTop: Dp = 55.dp

        /** Room of the word with its icon. */
        val SeveralWidth: Dp = 112.dp

        /** The lock on the last picture. */
        val LockSize: Dp = 104.dp

        /** The soft ring around the lock. */
        val LockRing: Dp = 156.dp

        /** How far below its place a promise on the last picture starts. */
        val PromiseRise: Dp = 16.dp

        /** The marker: about the size of a fingertip on a real phone. */
        val MarkerRadius: Dp = 20.dp

        /** How far the ring of a tap spreads. */
        val RippleRadius: Dp = 38.dp
    }
}
