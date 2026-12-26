package com.maslul.app

import com.maslul.app.data.LineRoute
import com.maslul.app.data.StrideApi
import com.maslul.app.data.TransitMode
import com.maslul.app.data.groupLines
import org.junit.Assert.assertEquals
import org.junit.Test

/** The line feed's day has only the lines running on it: each line is taken from the last day it ran. */
class LastRunTest {
    private val friday = "2026-03-06"
    private val saturday = "2026-03-07"
    private val tuesday = "2026-03-10"
    private val wednesday = "2026-03-11"

    private fun route(lineRef: Long, date: String, mkt: String = "$lineRef", alternative: String = "#", direction: String = "1") = LineRoute(
        gtfsRouteId = 0, lineRef = lineRef, operatorRef = 1, shortName = mkt, longName = "", mkt = mkt,
        direction = direction, alternative = alternative, agency = "", mode = TransitMode.BUS, date = date,
    )

    @Test fun `a line comes from its newest day, whatever the order`() {
        val days = listOf(route(1, tuesday), route(1, wednesday), route(1, friday))
        assertEquals(listOf(route(1, wednesday)), StrideApi.lastRuns(days))
    }

    @Test fun `a weekend line is found on a weekday`() {
        val days = listOf(route(1, wednesday), route(1, saturday), route(2, saturday))
        assertEquals(listOf(route(1, wednesday), route(2, saturday)), StrideApi.lastRuns(days))
    }

    @Test fun `weekend and weekday lines of one number are all listed`() {
        val lines = groupLines(listOf(route(1, wednesday), route(2, saturday)))
        assertEquals(listOf(1L, 2L), lines.map { it.main.lineRef })
    }

    @Test fun `a line that has run since keeps its Friday alternative out`() {
        val lines = groupLines(listOf(route(1, wednesday, mkt = "10", alternative = "1"), route(2, friday, mkt = "10")))
        assertEquals(listOf(listOf(1L)), lines.map { l -> l.routes.map { it.lineRef } })
    }

    @Test fun `a line going out on Friday and back on Saturday has both directions, the last one first`() {
        val lines = groupLines(listOf(route(1, friday, mkt = "10"), route(2, saturday, mkt = "10", direction = "2")))
        assertEquals(listOf(listOf(2L, 1L)), lines.map { l -> l.routes.map { it.lineRef } })
    }

    @Test fun `directions of the same day keep their order`() {
        val lines = groupLines(listOf(route(2, friday, mkt = "10", direction = "2"), route(3, friday, mkt = "10", alternative = "1"), route(1, friday, mkt = "10")))
        assertEquals(listOf(listOf(1L, 3L, 2L)), lines.map { l -> l.routes.map { it.lineRef } })
    }

    @Test fun `nothing when no line matches`() {
        assertEquals(emptyList<LineRoute>(), StrideApi.lastRuns(emptyList()))
    }
}
