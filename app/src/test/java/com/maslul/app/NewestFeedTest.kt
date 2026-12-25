package com.maslul.app

import com.maslul.app.data.TransitRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** The line feed's days load late at times: lines are looked up in its newest one. */
class NewestFeedTest {
    private val today = LocalDate.of(2026, 3, 10)
    private val asked = mutableListOf<LocalDate>()

    private fun find(newest: LocalDate?, vararg loaded: LocalDate) = runBlocking {
        TransitRepository.newestFeed(today, { newest }) { d -> asked += d; if (d in loaded) listOf(d) else emptyList() }
    }

    @Test fun `today's feed is used when it's there`() {
        assertEquals(listOf(today), find(today, today, today.minusDays(1)))
        assertEquals(listOf(today), asked)
    }

    @Test fun `yesterday's until today's is loaded`() {
        assertEquals(listOf(today.minusDays(1)), find(today.minusDays(1), today.minusDays(1)))
    }

    @Test fun `a feed days behind still finds lines`() {
        val old = today.minusDays(4)
        assertEquals(listOf(old), find(old, old))
    }

    @Test fun `a line that doesn't exist isn't looked for twice on a day`() {
        assertEquals(emptyList<LocalDate>(), find(today))
        assertEquals(listOf(today, today.minusDays(1)), asked)
    }

    @Test fun `nothing when the feed can't be reached`() {
        assertEquals(emptyList<LocalDate>(), find(null))
    }
}
