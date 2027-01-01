package com.yehor.finora.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.Dp

/** How the few screens with two layouts arrange what they show. */
sealed interface LayoutLook {
    /** One thing under another. */
    data object Rows : LayoutLook

    /** Cards, squares and pills, two in a row where they fit. */
    data object Widgets : LayoutLook
}

/** Whether this look has layouts of its own for the few screens that may ask; a test lists them. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.widgets: Boolean
    @Composable
    @ReadOnlyComposable
    get() = LocalFinoraStyle.current.layouts == LayoutLook.Widgets

/** Whether this look draws with dots. Shared components ask it to choose a drawing; the drawings are in `nothing/`. */
@Composable
@ReadOnlyComposable
internal fun hasDots(): Boolean = LocalFinoraStyle.current.charts == ChartLook.Dots

/** Whether the details of an operation are a receipt over its keypad here. A form that is one page elsewhere has two steps then. */
@Composable
@ReadOnlyComposable
internal fun hasReceipt(): Boolean = LocalFinoraStyle.current.details == DetailsLook.Receipt

/** From the edge of the screen to what is on a page: 16dp where it is widgets, as the tab bar there, else 20. A sheet has its own. */
val pageMargin: Dp
    @Composable
    @ReadOnlyComposable
    get() = if (MaterialTheme.widgets) FinoraSpacing.lg else FinoraSpacing.xl

/** Between the cards and the sections of a page or a sheet: 12dp where they are widgets, else 16. */
val pageGap: Dp
    @Composable
    @ReadOnlyComposable
    get() = if (MaterialTheme.widgets) FinoraSpacing.md else FinoraSpacing.lg

/** Between the cards of a form. In rows they stand closer to each other than its sections do ([formSectionLead]). */
val formGap: Dp
    @Composable
    @ReadOnlyComposable
    get() = if (MaterialTheme.widgets) FinoraSpacing.md else FinoraSpacing.sm

/** What the start of a section of a form adds to [formGap], so that sections are [pageGap] apart. */
val formSectionLead: Dp
    @Composable
    @ReadOnlyComposable
    get() = pageGap - formGap
