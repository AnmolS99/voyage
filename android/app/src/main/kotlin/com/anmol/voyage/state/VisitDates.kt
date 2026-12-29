package com.anmol.voyage.state

import android.icu.text.DateFormat
import android.icu.text.DateIntervalFormat
import android.icu.util.DateInterval
import android.icu.util.TimeZone
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale
import kotlinx.serialization.Serializable

/**
 * When a visit began or ended, as exactly as it is remembered: "2025", "2025-04"
 * or "2025-04-12" — iOS's `VisitDate`.
 */
@Serializable
data class VisitDate(val year: Int, val month: Int? = null, val day: Int? = null) {

    val text: String
        get() = listOfNotNull(
            "%04d".format(Locale.ROOT, year),
            month?.let { "%02d".format(Locale.ROOT, it) },
            day?.let { "%02d".format(Locale.ROOT, it) },
        ).joinToString("-")

    /** 1 for a year, 2 for a month, 3 for a day. */
    val precision: Int get() = if (day != null) 3 else if (month != null) 2 else 1

    fun upTo(precision: Int) = VisitDate(year, month.takeIf { precision > 1 }, day.takeIf { precision > 2 })

    /** Compares only the parts both have, so neither of "2025" and "2025-04" is before the other. */
    fun isBefore(other: VisitDate): Boolean {
        if (year != other.year) return year < other.year
        if (month == null || other.month == null) return false
        if (month != other.month) return month < other.month
        if (day == null || other.day == null) return false
        return day < other.day
    }

    fun label(longMonth: Boolean = false, locale: Locale = Locale.getDefault()): String =
        DateFormat.getInstanceForSkeleton(if (longMonth && precision == 2) "yMMMM" else skeleton, locale)
            .apply { timeZone = UTC }
            .format(Date(noonMillis()))

    private val skeleton: String get() = listOf("y", "yMMM", "yMMMd")[precision - 1]

    private fun noonMillis(): Long =
        LocalDate.of(year, month ?: 1, day ?: 1).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    companion object {
        private val UTC: TimeZone get() = TimeZone.getTimeZone("UTC")

        fun parse(text: String): VisitDate? {
            val parts = text.split("-").map { it.toIntOrNull() ?: return null }
            if (parts.size > 3) return null
            return VisitDate(parts[0], parts.getOrNull(1), parts.getOrNull(2))
        }

        fun today(): VisitDate = LocalDate.now().let { VisitDate(it.year, it.monthValue, it.dayOfMonth) }

        /** "Nov – Dec 2024", "12 – 20 Apr 2025" or, with no end, "April 2025", in the device's own style. */
        fun period(from: VisitDate, to: VisitDate?, locale: Locale = Locale.getDefault()): String = when {
            to == null || !from.isBefore(to) -> from.label(longMonth = true, locale)
            from.precision != to.precision -> "${from.label(locale = locale)} – ${to.label(locale = locale)}"
            else -> DateIntervalFormat.getInstance(from.skeleton, locale)
                .apply { timeZone = UTC }
                .format(DateInterval(from.noonMillis(), to.noonMillis()))
        }
    }
}

/**
 * The dates of a visit while they are picked: only a year is needed, and an end
 * is optional — iOS's `VisitDates`, with the same tests.
 *
 * @property pickedTo the end as picked so far, which may not be after [from] yet.
 * @property shown the calendar's month.
 */
@Serializable
data class VisitDates(
    val today: VisitDate,
    val from: VisitDate? = null,
    private val pickedTo: VisitDate? = null,
    val end: End = End.FROM,
    val step: Step = Step.MONTHS,
    val shown: VisitDate = (from ?: today).upTo(2),
) {
    enum class End { FROM, TO }

    /** Years and months, a calendar, or exact days already picked. */
    enum class Step { MONTHS, DAYS, DONE }

    enum class Mark { NONE, SELECTED, BETWEEN }

    /** The end, once it is after the start. */
    val to: VisitDate? get() = pickedTo?.takeIf { from?.isBefore(it) == true }

    val current: VisitDate? get() = if (end == End.FROM) from else pickedTo

    /** Every year since [FIRST_YEAR], newest first; for the end, from the start's year on. */
    val years: List<Int>
        get() = if (end == End.TO && from != null) {
            (from.year..maxOf(from.year, today.year)).toList()
        } else {
            (today.year downTo FIRST_YEAR).toList()
        }

    val picksMonths: Boolean
        get() = step == Step.MONTHS && current != null && (end == End.FROM || from?.month != null)

    val canShowNextMonth: Boolean get() = shown.isBefore(today.upTo(2))

    fun allows(date: VisitDate): Boolean = when {
        today.isBefore(date) -> false
        end == End.TO && date.precision < 3 && from != null -> !date.isBefore(from)
        else -> true
    }

    fun mark(date: VisitDate): Mark {
        val precision = date.precision
        val selected = if (precision == 3) date == from || date == to else date == current?.upTo(precision)
        if (selected) return Mark.SELECTED
        val first = from ?: return Mark.NONE
        val last = to ?: return Mark.NONE
        if (minOf(first.precision, last.precision) < precision) return Mark.NONE
        return if (date.isBefore(first) || last.isBefore(date)) Mark.NONE else Mark.BETWEEN
    }

    fun focus(end: End): VisitDates {
        if (end == End.TO && from == null) return this
        val focused = copy(
            end = end,
            pickedTo = if (end == End.TO) pickedTo ?: from?.upTo(1) else pickedTo,
            step = if (step == Step.DONE) Step.DAYS else step,
        )
        val month = listOfNotNull(focused.current, from).firstOrNull { it.month != null }
        return focused.copy(shown = month?.upTo(2) ?: shown)
    }

    fun pickYear(year: Int): VisitDates = when {
        end == End.TO -> if (pickedTo?.year == year) this else copy(pickedTo = VisitDate(year))
        from?.year == year -> withFrom(null)
        else -> withFrom(VisitDate(year, from?.month).takeIf(::allows) ?: VisitDate(year))
    }

    fun pickMonth(month: Int): VisitDates {
        val current = current ?: return this
        val picked = VisitDate(current.year, month.takeIf { it != current.month })
        return if (end == End.TO) copy(pickedTo = picked) else withFrom(picked)
    }

    /** The first tap is the first day, the next one the last; an earlier day starts over. */
    fun pickDay(date: VisitDate): VisitDates {
        if (end == End.TO && from?.day != null && from.isBefore(date)) return copy(pickedTo = date)
        val keepsEnd = end == End.FROM && pickedTo?.day != null && date.isBefore(pickedTo)
        return copy(from = date, pickedTo = pickedTo.takeIf { keepsEnd }, end = End.TO)
    }

    fun clearEnd() = copy(pickedTo = null, end = End.FROM)

    fun showDays(): VisitDates =
        if (from?.month == null) this else copy(step = Step.DAYS, end = End.FROM, shown = from.upTo(2))

    fun finishDays() =
        copy(step = if (from?.day == null) Step.MONTHS else Step.DONE, pickedTo = to, end = End.FROM)

    fun justTheMonth() = copy(step = Step.MONTHS, end = End.FROM).withFrom(from?.upTo(2))

    fun showMonth(offset: Int): VisitDates {
        val index = shown.year * 12 + (shown.month ?: 1) - 1 + offset
        val month = VisitDate(index / 12, index % 12 + 1)
        return if (today.isBefore(month)) this else copy(shown = month)
    }

    /** The end stays only while it is after the start, and never more exact than it. */
    private fun withFrom(date: VisitDate?): VisitDates {
        val moved = copy(from = date)
        val shortened = moved.copy(pickedTo = date?.let { moved.to?.upTo(it.precision) })
        return shortened.copy(pickedTo = shortened.to)
    }

    companion object {
        const val FIRST_YEAR = 1900

        fun of(from: VisitDate?, to: VisitDate?, today: VisitDate = VisitDate.today()) = VisitDates(
            today = today,
            from = from,
            pickedTo = to?.takeIf { from?.isBefore(it) == true },
            step = if (from?.day == null) Step.MONTHS else Step.DONE,
        )
    }
}
