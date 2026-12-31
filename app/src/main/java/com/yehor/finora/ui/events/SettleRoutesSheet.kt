package com.yehor.finora.ui.events

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.display.Avatar
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.layout.PillFlow
import com.yehor.finora.designsystem.component.list.ExpandRow
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.event.DebtOf
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.SettleRoutes
import com.yehor.finora.domain.event.SettleRoutes.Companion.ME
import com.yehor.finora.domain.event.owed
import com.yehor.finora.domain.event.paymentsAlong
import com.yehor.finora.domain.event.resettled
import com.yehor.finora.ui.split.BillNote

/** Survives a rotation: who and through whom, in turns. */
private val RoutesSaver: Saver<SettleRoutes, Any> = listSaver(
    save = { routes -> routes.through.flatMap { (who, through) -> listOf(who, through) } },
    restore = { saved -> SettleRoutes(saved.chunked(2).associate { (who, through) -> who to through }) },
)

/**
 * Who of [event] settles up through whom. Nothing is moved before "Done", which gives the choice to [onDone]; until then
 * the sheet shows what would come of it. [debtOf] is the balance of an account now.
 */
@Composable
internal fun SettleRoutesSheet(event: Event, debtOf: DebtOf, onDone: (SettleRoutes) -> Unit, onDismiss: () -> Unit) {
    // Outside of the sheet's window, so it is kept with the screen that opened it.
    var routes by rememberSaveable(stateSaver = RoutesSaver) { mutableStateOf(event.routes) }
    var opened by rememberSaveable { mutableStateOf<Long?>(null) }
    FinoraSheet(onDismiss = onDismiss) {
        SettleRoutesContent(event, routes, debtOf, opened, onOpen = { opened = it }, onChange = { routes = it }, onDone = { onDone(routes) })
    }
}

/** What the guide's marker can be told apart by in [SettleRoutesContent]. */
internal class RoutesModifiers(
    val row: (who: Long) -> Modifier = { Modifier },
    val pill: (who: Long, through: Long?) -> Modifier = { _, _ -> Modifier },
    val done: Modifier = Modifier,
)

/** The sheet's content without its window, for tests, previews and the guide. [opened] is whose choice is open. */
@Composable
internal fun SettleRoutesContent(
    event: Event,
    routes: SettleRoutes,
    debtOf: DebtOf,
    opened: Long?,
    onOpen: (Long?) -> Unit,
    onChange: (SettleRoutes) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    modifiers: RoutesModifiers = RoutesModifiers(),
) {
    val everybody = listOf(ME) + event.people.map { it.id }
    Column(modifier) {
        SheetHeader(stringResource(R.string.debt_transfer))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            BillNote(R.string.event_routes_note)
            Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg)) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    everybody.forEachIndexed { i, who ->
                        if (i > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                        RouteRow(event, who, routes, everybody, opened == who, { onOpen(who.takeIf { opened != who }) }, onChange, modifiers)
                    }
                }
                // A debt can only be moved to one in the same currency.
                if (event.people.mapNotNull { it.account?.currency }.distinct().size > 1) OwedNote(stringResource(R.string.event_routes_currency))
                RoutesResult(event, routes, debtOf)
            }
        }
        PrimaryButton(stringResource(R.string.transaction_form_tags_done), onDone, modifiers.done.padding(vertical = FinoraSpacing.lg))
    }
}

/** One of the people, me included, and through whom they settle up; a tap opens the choice. */
@Composable
private fun RouteRow(
    event: Event,
    who: Long,
    routes: SettleRoutes,
    everybody: List<Long>,
    isOpen: Boolean,
    onToggle: () -> Unit,
    onChange: (SettleRoutes) -> Unit,
    modifiers: RoutesModifiers,
) {
    val reduceMotion = rememberReduceMotion()
    val person = avatarOf(event.person(who))
    val through = routes.through[who]
    Column {
        ExpandRow(
            icon = { Avatar(person) },
            title = person.name,
            subtitle = when (through) {
                null -> stringResource(R.string.event_route_direct)
                ME -> stringResource(R.string.event_route_through_me)
                else -> stringResource(R.string.event_route_through, event.person(through)?.name.orEmpty())
            },
            expanded = isOpen,
            onToggle = onToggle,
            modifier = modifiers.row(who),
            quiet = false,
            subtitleColor = if (through == null) Color.Unspecified else MaterialTheme.colorScheme.primary,
        )
        AnimatedVisibility(isOpen, enter = FinoraMotion.expandIn(reduceMotion), exit = FinoraMotion.collapseOut(reduceMotion)) {
            PillFlow(Modifier.padding(start = ListRowInset, end = ListRowInset, bottom = FinoraSpacing.sm)) {
                FilterPill(stringResource(R.string.event_route_direct), through == null, { onChange(routes.with(who, null)) }, modifiers.pill(who, null))
                routes.choices(who, everybody).forEach { id ->
                    val other = avatarOf(event.person(id))
                    FilterPill(other.name, through == id, { onChange(routes.with(who, id)) }, modifiers.pill(who, id), person = other)
                }
            }
        }
    }
}

/** Who will owe whom with these [routes], and how many payments that saves, or costs. */
@Composable
private fun RoutesResult(event: Event, routes: SettleRoutes, debtOf: DebtOf) {
    val direct = remember(event, debtOf) { event.paymentsAlong(SettleRoutes(), debtOf) }
    val (then, debts) = remember(event, routes, debtOf) { event.copy(routes = routes).resettled(debtOf) }
    val owed = then.owed()
    if (owed.isEmpty()) return
    val now = event.paymentsAlong(routes, debtOf)
    TitledSection(stringResource(R.string.event_split_result)) {
        if (now != direct) {
            Text(
                stringResource(R.string.event_routes_payments, now, direct),
                Modifier.padding(start = FinoraSpacing.xs, bottom = FinoraSpacing.sm),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OwedLists(owed, debtNow = { person -> person.account?.id?.let(debts) })
    }
}

private fun Event.person(id: Long) = people.find { it.id == id }

/** "Anna → Denys, Denys → me": who settles through whom; null when everybody does it directly. */
@Composable
internal fun routesText(event: Event): String? {
    val me = stringResource(R.string.split_me)
    val toMe = stringResource(R.string.event_owes_me)
    return event.routes.through.map { (who, through) ->
        stringResource(R.string.event_owes, event.person(who)?.name ?: me, event.person(through)?.name ?: toMe)
    }.joinToString().ifEmpty { null }
}

// ---- Previews ----

@Composable
private fun SettleRoutesPreview(dark: Boolean) = PreviewTheme(dark) {
    val event = previewEvent(split = true)
    val (vadym, anna, denys) = event.people
    var routes by remember { mutableStateOf(SettleRoutes(mapOf(anna.id to denys.id, denys.id to vadym.id))) }
    var opened by remember { mutableStateOf<Long?>(anna.id) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        SettleRoutesContent(event, routes, { null }, opened, { opened = it }, { routes = it }, {}, Modifier.padding(horizontal = FinoraSpacing.xl))
    }
}

@Preview(name = "Who settles through whom · light", widthDp = 380, heightDp = 900)
@Composable
private fun SettleRoutesLightPreview() = SettleRoutesPreview(dark = false)

@Preview(name = "Who settles through whom · dark", widthDp = 380, heightDp = 900)
@Composable
private fun SettleRoutesDarkPreview() = SettleRoutesPreview(dark = true)
