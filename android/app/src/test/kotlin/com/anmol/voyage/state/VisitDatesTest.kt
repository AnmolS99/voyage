package com.anmol.voyage.state

import com.anmol.voyage.state.VisitDates.End
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors iOS's `VisitDatesTests`, except the written-out periods, which need ICU. */
class VisitDatesTest {

    private fun dates(from: String? = null, to: String? = null) =
        VisitDates.of(from?.let(VisitDate::parse), to?.let(VisitDate::parse), VisitDate(2026, 12, 29))

    private fun picked(dates: VisitDates) = listOf(dates.from.text, dates.to?.text)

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
    fun `days are counted from 1970`() {
        assertEquals(0, VisitDate(1970, 1, 1).firstDay)
        assertEquals(19783, VisitDate(2024, 3).firstDay)
        for (date in listOf(VisitDate(1900, 1, 1), VisitDate(2000, 2, 29), VisitDate(2024, 12, 31))) {
            assertEquals(date, VisitDate.ofDay(date.firstDay))
        }
        assertEquals(29, VisitDate(2024, 2).nextFirstDay - VisitDate(2024, 2).firstDay)
    }

    @Test
    fun `it starts on this year`() {
        val dates = dates()
        assertEquals(listOf("2026", null), picked(dates))
        assertTrue(dates.isUntouched)
        assertEquals(VisitDate(1900).firstDay..VisitDate(2026).firstDay, dates.bounds)
    }

    @Test
    fun `the dial stops at the nearest mark`() {
        val years = dates("2014")
        assertEquals(VisitDate(2014).firstDay, years.markNearest(VisitDate(2014, 5).firstDay.toDouble()))
        assertEquals(VisitDate(2015).firstDay, years.markNearest(VisitDate(2014, 9).firstDay.toDouble()))
        assertEquals(VisitDate(2026).firstDay, years.markNearest(1_000_000.0))
        assertEquals(VisitDate(2013).firstDay, years.markBeside(VisitDate(2014).firstDay, -1))
        val months = years.zoom(2)
        assertEquals(VisitDate(2015, 1).firstDay, months.markBeside(VisitDate(2014, 12).firstDay, 1))
        assertEquals(VisitDate(2026, 12).firstDay, months.markBeside(VisitDate(2026, 12).firstDay, 1))
    }

    @Test
    fun `zooming keeps what was picked`() {
        val year = dates("2025-04-12").zoom(1)
        assertEquals("2025", year.from.text)
        assertEquals("2024-04-12", year.pick(VisitDate(2024).firstDay).zoom(3).from.text)
        assertEquals("2026-12-29", dates().zoom(3).from.text)
    }

    @Test
    fun `a short month takes the last day`() {
        val dates = dates("2025-01-31").zoom(2).pick(VisitDate(2025, 2).firstDay).zoom(3)
        assertEquals("2025-02-28", dates.from.text)
    }

    @Test
    fun `a visit can start in one year and end in another`() {
        val ending = dates("2024-12").focus(End.TO)
        assertEquals(listOf("2024-12", "2024-12"), picked(ending))
        assertEquals(listOf("2024-12", "2025-01"), picked(ending.pick(VisitDate(2025, 1).firstDay)))
    }

    @Test
    fun `the end cannot come first or be in the future`() {
        val ending = dates("2025-04-12").focus(End.TO)
        assertEquals("2025-04-12", ending.pick(VisitDate(2025, 4, 1).firstDay).to?.text)
        val last = ending.pick(VisitDate(2027, 1, 1).firstDay)
        assertEquals("2026-12-29", last.to?.text)
        assertEquals(VisitDate(2025).firstDay..VisitDate(2026).firstDay, last.zoom(1).bounds)
    }

    @Test
    fun `moving the start past the end takes it along`() {
        val moved = dates("2019-05", "2021-02").pick(VisitDate(2020, 5).firstDay)
        assertEquals(listOf("2020-05", "2021-02"), picked(moved))
        assertEquals(listOf("2022-05", "2022-05"), picked(moved.pick(VisitDate(2022, 5).firstDay)))
    }

    @Test
    fun `removing the end turns the start again`() {
        val ending = dates("2019", "2021").focus(End.TO)
        assertEquals("2021", ending.current.text)
        val cleared = ending.clearEnd()
        assertEquals(listOf("2019", null), picked(cleared))
        assertEquals(End.FROM, cleared.end)
    }

    @Test
    fun `both ends are equally exact`() {
        val start = dates("2024-06-29").focus(End.TO)
        assertEquals(listOf("2024-06-29", "2024-06-29"), picked(start))
        val months = start.pick(VisitDate(2024, 7, 14).firstDay).zoom(2)
        assertEquals(listOf("2024-06", "2024-07"), picked(months))
        assertEquals(listOf("2024-06-29", "2024-07-14"), picked(months.focus(End.FROM).zoom(3)))
    }

    @Test
    fun `an earlier mix of precisions takes the less exact`() {
        assertEquals(listOf("2026-06", "2026-12"), picked(dates("2026-06-29", "2026-12")))
        assertEquals(listOf("2024", "2025"), picked(dates("2024-12", "2025")))
    }

    @Test
    fun `zooming in keeps the order and stays out of the future`() {
        val years = dates("2024-10-20").focus(End.TO).pick(VisitDate(2025, 3, 5).firstDay).zoom(1)
        assertEquals(listOf("2024-10-20", "2024-10-20"), picked(years.pick(VisitDate(2024).firstDay).zoom(3)))
        val thisYear = dates("2025-12-31").zoom(1).pick(VisitDate(2026).firstDay)
        assertEquals("2026-12-29", thisYear.zoom(3).from.text)
    }

    @Test
    fun `the length is shown for months only`() {
        fun months(from: String, to: String) = VisitDate.months(VisitDate.parse(from)!!, VisitDate.parse(to)!!)
        assertEquals(2, months("2024-12", "2025-01"))
        assertNull(months("2025-04-12", "2025-05-03"))
        assertNull(months("2019", "2021"))
        assertNull(months("2025-04", "2025-04"))
        assertNull(months("2025-04", "2025-05-03"))
    }
}
