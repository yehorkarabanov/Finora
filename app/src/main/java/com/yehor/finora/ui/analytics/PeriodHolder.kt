package com.yehor.finora.ui.analytics

import androidx.lifecycle.SavedStateHandle
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/** Text form of a [PeriodState] for a navigation key or a SavedStateHandle: `KIND|offset|start|end`. */
object PeriodStateCodec {
    fun encode(state: PeriodState): String =
        "${state.kind.name}|${state.offset}|${state.customStart ?: ""}|${state.customEnd ?: ""}"

    fun decode(text: String): PeriodState? {
        val parts = text.split('|')
        if (parts.size != 4) return null
        val kind = PeriodKind.entries.firstOrNull { it.name == parts[0] } ?: return null
        return runCatching {
            PeriodState(
                kind = kind,
                offset = parts[1].toInt(),
                customStart = parts[2].takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
                customEnd = parts[3].takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
            )
        }.getOrNull()
    }
}

/**
 * The period of one statistics screen. Created by the screen's ViewModel and kept in its
 * [SavedStateHandle], so it survives process death. [initial] only applies when nothing is saved.
 */
class PeriodHolder(
    private val savedState: SavedStateHandle,
    initial: PeriodState?,
    private val today: () -> LocalDate = { LocalDate.now() },
) {
    private val _period = MutableStateFlow(
        savedState.get<String>(KEY)?.let(PeriodStateCodec::decode) ?: initial ?: PeriodState(),
    )
    val period: StateFlow<PeriodState> = _period.asStateFlow()

    /** Choosing a preset goes back to the current period of that kind. */
    fun select(kind: PeriodKind) = set(PeriodState.preset(kind))

    fun setCustom(start: LocalDate, end: LocalDate) = set(PeriodState.custom(start, end))

    /** Sets an exact state, e.g. the window the Statistics trend was panned or pinched to. */
    fun set(state: PeriodState) {
        _period.value = state
        savedState[KEY] = PeriodStateCodec.encode(state)
    }

    fun shift(delta: Int) = set(_period.value.shifted(delta, today()))

    fun resetToDefault() = set(PeriodState())

    companion object {
        const val KEY = "period_state"
    }
}
