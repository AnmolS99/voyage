package com.anmol.voyage.state

import android.icu.text.DateFormat
import android.icu.text.DateIntervalFormat
import android.icu.util.DateInterval
import android.icu.util.TimeZone
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale
import kotlin.math.floor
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

    private val start: LocalDate get() = LocalDate.of(year, month ?: 1, day ?: 1)

    /** The first day it covers, counted from 1 January 1970. */
    val firstDay: Int get() = start.toEpochDay().toInt()

    /** The first day after it. */
    val nextFirstDay: Int
        get() = when (precision) {
            1 -> start.plusYears(1)
            2 -> start.plusMonths(1)
            else -> start.plusDays(1)
        }.toEpochDay().toInt()

    /** The date without its year, which stands on its own: "12 Apr", "Apr" or "2025". */
    fun shortLabel(locale: Locale = Locale.getDefault()): String =
        if (precision == 1) year.toString() else format(if (precision == 2) "LLL" else "MMMd", locale)

    fun label(longMonth: Boolean = false, locale: Locale = Locale.getDefault()): String =
        format(if (longMonth && precision == 2) "yMMMM" else skeleton, locale)

    private fun format(skeleton: String, locale: Locale): String =
        DateFormat.getInstanceForSkeleton(skeleton, locale).apply { timeZone = UTC }.format(Date(noonMillis()))

    private val skeleton: String get() = listOf("y", "yMMM", "yMMMd")[precision - 1]

    private fun noonMillis(): Long =
        start.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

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
            else -> interval(from, to, from.skeleton, locale)
        }

        /**
         * The period beside [from]'s year in large type: null when the year says it all,
         * and without the year when that is the only one.
         */
        fun periodBesideYear(from: VisitDate, to: VisitDate?, locale: Locale = Locale.getDefault()): String? {
            val end = to?.takeIf(from::isBefore)
            return when {
                end != null && (end.year != from.year || end.precision != from.precision) -> period(from, end, locale)
                from.precision == 1 -> null
                end == null -> from.shortLabel(locale)
                else -> interval(from, end, if (from.precision == 2) "MMM" else "MMMd", locale)
            }
        }

        private fun interval(from: VisitDate, to: VisitDate, skeleton: String, locale: Locale): String =
            DateIntervalFormat.getInstance(skeleton, locale)
                .apply { timeZone = UTC }
                .format(DateInterval(from.noonMillis(), to.noonMillis()))

        /** Exactly the day this many days after 1 January 1970. */
        fun ofDay(index: Int): VisitDate =
            LocalDate.ofEpochDay(index.toLong()).let { VisitDate(it.year, it.monthValue, it.dayOfMonth) }
    }
}

/** How long a visit lasted, when its dates say — iOS's `VisitLength`. */
sealed interface VisitLength {
    data class Days(val count: Int) : VisitLength
    data class Months(val count: Int) : VisitLength

    companion object {
        fun of(from: VisitDate, to: VisitDate): VisitLength? = when {
            !from.isBefore(to) || from.precision != to.precision || from.month == null || to.month == null -> null
            from.day == null -> Months((to.year - from.year) * 12 + to.month - from.month + 1)
            else -> Days(to.firstDay - from.firstDay + 1)
        }
    }
}

/**
 * The dates of a visit while the dial turns: a year is enough, and an end is
 * optional — iOS's `VisitDates`, with the same tests.
 *
 * @property end the end the dial turns.
 */
@Serializable
@ConsistentCopyVisibility
data class VisitDates private constructor(
    val today: VisitDate,
    private val start: Pick,
    private val finish: Pick?,
    val end: End,
) {
    enum class End { FROM, TO }

    /**
     * A whole day, of which the first [precision] parts are picked. The rest is where
     * the dial lands when it zooms in.
     */
    @Serializable
    private data class Pick(val day: VisitDate, val precision: Int) {
        val date: VisitDate get() = day.upTo(precision)
    }

    val from: VisitDate get() = start.date

    /** Never before [from], but it can be the same. */
    val to: VisitDate? get() = finish?.date
    private val picked: Pick get() = if (end == End.FROM) start else finish ?: start
    val current: VisitDate get() = picked.date

    /** 1 turns years, 2 months, 3 days. */
    val precision: Int get() = picked.precision
    val isUntouched: Boolean get() = this == of(null, null, today)

    /** The first and last mark the dial can stop at, as days. */
    val bounds: IntRange
        get() {
            val first = if (end == End.FROM) VisitDate(FIRST_YEAR) else from.upTo(minOf(precision, from.precision))
            return first.firstDay..maxOf(first.firstDay, today.upTo(precision).firstDay)
        }

    /** The mark nearest a place on the dial. */
    fun markNearest(day: Double): Int {
        val within = day.coerceIn(bounds.first.toDouble(), bounds.last.toDouble())
        val mark = VisitDate.ofDay(floor(within).toInt()).upTo(precision)
        val isPastHalf = within - mark.firstDay >= mark.nextFirstDay - within
        return (if (isPastHalf) mark.nextFirstDay else mark.firstDay).coerceIn(bounds)
    }

    /** The next mark, or with -1 the one before. */
    fun markBeside(day: Int, offset: Int): Int {
        val date = VisitDate.ofDay(day).upTo(precision)
        val mark = if (offset > 0) date.nextFirstDay else VisitDate.ofDay(date.firstDay - 1).upTo(precision).firstDay
        return mark.coerceIn(bounds)
    }

    fun pick(day: Int): VisitDates {
        val date = VisitDate.ofDay(day.coerceIn(bounds))
        val old = picked.day
        val moved = VisitDate(date.year, if (precision > 1) date.month else old.month, if (precision > 2) date.day else old.day)
        return withPicked(picked.copy(day = moved.inItsMonth()))
    }

    fun zoom(precision: Int): VisitDates {
        val zoomed = withPicked(picked.copy(precision = precision))
        val day = zoomed.current.firstDay
        return if (day in zoomed.bounds) zoomed else zoomed.pick(day)
    }

    fun focus(end: End) = copy(end = end, finish = if (end == End.TO) finish ?: start else finish)

    fun clearEnd() = copy(finish = null, end = End.FROM)

    /** Moving the start past the end takes the end along. */
    private fun withPicked(pick: Pick): VisitDates =
        if (end == End.TO) copy(finish = pick)
        else copy(start = pick, finish = finish?.let { if (it.date.isBefore(pick.date)) pick else it })

    companion object {
        const val FIRST_YEAR = 1900

        fun of(from: VisitDate?, to: VisitDate?, today: VisitDate = VisitDate.today()): VisitDates {
            val start = from ?: today.upTo(1)
            return VisitDates(today, pick(start, today), to?.takeIf(start::isBefore)?.let { pick(it, today) }, End.FROM)
        }

        private fun pick(date: VisitDate, today: VisitDate): Pick {
            val day = if (date.month == null) today.day else date.day ?: 1
            return Pick(VisitDate(date.year, date.month ?: today.month, day).inItsMonth(), date.precision)
        }

        /** 31 February is the 28th or 29th. */
        private fun VisitDate.inItsMonth(): VisitDate {
            val month = upTo(2)
            return copy(day = day?.coerceAtMost(month.nextFirstDay - month.firstDay))
        }
    }
}
