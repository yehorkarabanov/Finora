package com.yehor.finora.ui.analytics

import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.DrillRow
import com.yehor.finora.domain.analytics.Share
import com.yehor.finora.domain.analytics.TopSplit
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import org.junit.Assert.assertEquals
import org.junit.Test

class CategorySplitTest {
    private val pln = CurrencyRegistry.get("PLN")

    private fun cell(minor: Long) = Cell(Estimate(minor, pln, EstimateBasis.NATIVE), 1, emptySet(), false, null)

    private fun category(id: Long) = Category(id, "C$id", null, null, CategoryType.EXPENSE, null, 0L)

    private fun line(id: Long?, minor: Long?) = CategoryLine(
        DrillRow(id, id?.let(::category), if (minor == null) Cell.NONE else cell(minor), isDirect = false, hasChildren = false),
        minor?.let { Share(it.toInt()) },
        previous = null,
        delta = null,
    )

    private fun report(vararg lines: CategoryLine) = CategoryReport(
        total = cell(1000),
        previousTotal = null,
        totalDelta = null,
        levelTotal = cell(1000),
        breadcrumb = emptyList(),
        lines = lines.toList(),
        split = TopSplit(emptyList(), null, null),
        emptyChildren = emptyList(),
        allDirect = false,
        drillShare = null,
    )

    @Test fun topThreeAndMore() {
        val legend = splitLegend(report(line(1, 500), line(2, 200), line(3, 100), line(4, 100), line(5, 100)))
        assertEquals(listOf<Long?>(1, 2, 3), legend.top.map { it.row.categoryId })
        assertEquals(2, legend.more)
    }

    @Test fun emptyLinesSkipped() {
        val legend = splitLegend(report(line(1, 500), line(2, null), line(3, 300)))
        assertEquals(2, legend.top.size)
        assertEquals(0, legend.more)
    }

    @Test fun uncategorizedCounts() {
        val legend = splitLegend(report(line(1, 500), line(null, 300)))
        assertEquals(listOf<Long?>(1, null), legend.top.map { it.row.categoryId })
    }

    @Test fun maxRespected() {
        val legend = splitLegend(report(line(1, 500), line(2, 200), line(3, 100)), max = 1)
        assertEquals(1, legend.top.size)
        assertEquals(2, legend.more)
    }
}
