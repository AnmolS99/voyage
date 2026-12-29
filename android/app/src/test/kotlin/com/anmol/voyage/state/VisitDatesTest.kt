package com.anmol.voyage.state

import com.anmol.voyage.state.VisitDates.End
import com.anmol.voyage.state.VisitDates.Mark
import com.anmol.voyage.state.VisitDates.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors iOS's `VisitDatesTests`, except the written-out periods, which need ICU. */
class VisitDatesTest {

    private fun dates(from: String? = null, to: String? = null) =
        VisitDates.of(from?.let(VisitDate::parse), to?.let(VisitDate::parse), VisitDate(2026, 12, 29))

    private fun picked(dates: VisitDates) = listOf(dates.from?.text, dates.to?.text)

    @Test
    fun `dates read back as exactly as they were written`() {
        for (text in listOf("2025", "2025-04", "2025-04-12")) assertEquals(text, VisitDate.parse(text)?.text)
        assertNull(VisitDate.parse(""))
        assertNull(VisitDate.parse("2025-xx"))
    }

    @Test
    fun `only shared parts are compared`() {
        assertTrue(VisitDate(2024, 12).isBefore(VisitDate(2025, 1)))
        assertTrue(VisitDate(2024, 12).isBefore(VisitDate(2025)))
        assertFalse(VisitDate(2025).isBefore(VisitDate(2025, 4)))
        assertFalse(VisitDate(2025, 4).isBefore(VisitDate(2025, 4, 12)))
    }

    @Test
    fun `a visit can start in one year and end in another`() {
        val started = dates().pickYear(2024).pickMonth(12).focus(End.TO)
        assertEquals(listOf(2024, 2025, 2026), started.years)
        assertNull(started.to)
        assertEquals(listOf("2024-12", "2025-01"), picked(started.pickYear(2025).pickMonth(1)))
    }

    @Test
    fun `the end cannot come first or be in the future`() {
        assertFalse(dates("2025-04").allows(VisitDate(2027)))
        val ending = dates("2025-04").focus(End.TO)
        assertFalse(ending.allows(VisitDate(2025, 3)))
        assertTrue(ending.allows(VisitDate(2025, 5)))
        assertFalse(ending.allows(VisitDate(2026, 12, 30)))
    }

    @Test
    fun `moving the start drops an end that is no longer after it`() {
        val moved = dates("2019-05", "2021-02").pickYear(2020)
        assertEquals(listOf("2020-05", "2021-02"), picked(moved))
        assertEquals(listOf("2022-05", null), picked(moved.pickYear(2022)))
    }

    @Test
    fun `the end is never more exact than the start`() {
        assertEquals(listOf("2019", "2021"), picked(dates("2019-05", "2021-02").pickMonth(5)))
    }

    @Test
    fun `picking again clears`() {
        assertEquals(listOf(null, null), picked(dates("2019-05", "2021-02").pickYear(2019)))
        val cleared = dates("2019", "2021").focus(End.TO).clearEnd()
        assertEquals(listOf("2019", null), picked(cleared))
        assertEquals(End.FROM, cleared.end)
    }

    @Test
    fun `days are picked first to last`() {
        val first = dates("2025-04").showDays().pickDay(VisitDate(2025, 4, 12))
        assertEquals(End.TO, first.end)
        val both = first.pickDay(VisitDate(2025, 4, 20))
        assertEquals(listOf("2025-04-12", "2025-04-20"), picked(both))
        val restarted = both.pickDay(VisitDate(2025, 4, 3))
        assertEquals(listOf("2025-04-03", null), picked(restarted))
        assertEquals(listOf("2025-04-05", null), picked(restarted.focus(End.FROM).pickDay(VisitDate(2025, 4, 5))))
    }

    @Test
    fun `done keeps the days and the month alone drops them`() {
        assertEquals(Step.MONTHS, dates("2024-12").showDays().finishDays().step)
        val done = dates("2024-12").showDays()
            .pickDay(VisitDate(2024, 12, 28))
            .showMonth(1)
            .pickDay(VisitDate(2025, 1, 3))
            .finishDays()
        assertEquals(Step.DONE, done.step)
        assertEquals(listOf("2024-12-28", "2025-01-03"), picked(done))
        val reopened = done.focus(End.TO)
        assertEquals(Step.DAYS, reopened.step)
        assertEquals(VisitDate(2025, 1), reopened.shown)
        assertEquals(listOf("2024-12", "2025-01"), picked(reopened.justTheMonth()))
    }

    @Test
    fun `the calendar stops at this month`() {
        val december = dates("2026-12").showMonth(1)
        assertEquals(VisitDate(2026, 12), december.shown)
        assertFalse(december.canShowNextMonth)
        assertEquals(VisitDate(2025, 12), december.showMonth(-12).shown)
    }

    @Test
    fun `months between the ends are marked`() {
        val dates = dates("2024-11", "2025-02")
        assertEquals(listOf(Mark.NONE, Mark.SELECTED, Mark.BETWEEN), (10..12).map { dates.mark(VisitDate(2024, it)) })
        val ending = dates.focus(End.TO)
        assertEquals(listOf(Mark.BETWEEN, Mark.SELECTED, Mark.NONE), (1..3).map { ending.mark(VisitDate(2025, it)) })
    }

    @Test
    fun `the years go back to 1900`() {
        assertEquals(2026, dates().years.first())
        assertEquals(1900, dates().years.last())
    }
}
