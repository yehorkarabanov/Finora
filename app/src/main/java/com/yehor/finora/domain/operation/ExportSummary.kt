package com.yehor.finora.domain.operation

/** What the CSV export would contain for the current filter. */
data class ExportSummary(
    val count: Int,
    val firstAt: Long?,
    val lastAt: Long?,
    val currencies: List<String>,
) {
    companion object {
        val EMPTY = ExportSummary(0, null, null, emptyList())
    }
}
