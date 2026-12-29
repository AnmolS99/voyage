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

        /** How many months it lasted, when that is as exactly as it is known. */
        fun months(from: VisitDate, to: VisitDate): Int? {
            if (!from.isBefore(to) || from.precision != 2 || to.precision != 2) return null
            return (to.year - from.year) * 12 + (to.month ?: return null) - (from.month ?: return null) + 1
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

/**
 * The dates of a visit while the dial turns: a year is enough, an end is optional,
 * and both are equally exact — iOS's `VisitDates`, with the same tests.
 *
 * @property start a whole day, of which the first [precision] parts are picked. The
 *   rest is where the dial lands when it zooms in.
 * @property precision 1 turns years, 2 months, 3 days.
 * @property end the end the dial turns.
 */
@Serializable
@ConsistentCopyVisibility
data class VisitDates private constructor(
    val today: VisitDate,
    private val start: VisitDate,
    private val finish: VisitDate?,
    val precision: Int,
    val end: End,
) {
    enum class End { FROM, TO }

    val from: VisitDate get() = start.upTo(precision)

    /** Never before [from], but it can be the same. */
    val to: VisitDate? get() = finish?.upTo(precision)
    private val picked: VisitDate get() = if (end == End.FROM) start else finish ?: start
    val current: VisitDate get() = picked.upTo(precision)
    val isUntouched: Boolean get() = this == of(null, null, today)

    /** The first and last mark the dial can stop at, as days. */
    val bounds: IntRange
        get() {
            val first = if (end == End.FROM) VisitDate(FIRST_YEAR) else from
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
        val moved = VisitDate(date.year, if (precision > 1) date.month else picked.month, if (precision > 2) date.day else picked.day)
            .inItsMonth()
        return (if (end == End.TO) copy(finish = moved) else copy(start = moved)).inOrder()
    }

    fun zoom(precision: Int): VisitDates =
        copy(start = start.noLaterThan(today), finish = finish?.noLaterThan(today), precision = precision).inOrder()

    fun focus(end: End) = copy(end = end, finish = if (end == End.TO) finish ?: start else finish)

    fun clearEnd() = copy(finish = null, end = End.FROM)

    /** Moving the start past the end takes the end along. */
    private fun inOrder(): VisitDates = if (to?.isBefore(from) == true) copy(finish = start) else this

    companion object {
        const val FIRST_YEAR = 1900

        fun of(from: VisitDate?, to: VisitDate?, today: VisitDate = VisitDate.today()): VisitDates {
            val start = from ?: today.upTo(1)
            val finish = to?.takeIf(start::isBefore)
            return VisitDates(
                today, start.wholeDay(today), finish?.wholeDay(today),
                precision = minOf(start.precision, finish?.precision ?: 3), end = End.FROM,
            )
        }

        private fun VisitDate.wholeDay(today: VisitDate): VisitDate =
            VisitDate(year, month ?: today.month, if (month == null) today.day else day ?: 1).inItsMonth()

        private fun VisitDate.noLaterThan(today: VisitDate): VisitDate = if (today.isBefore(this)) today else this

        /** 31 February is the 28th or 29th. */
        private fun VisitDate.inItsMonth(): VisitDate {
            val month = upTo(2)
            return copy(day = day?.coerceAtMost(month.nextFirstDay - month.firstDay))
        }
    }
}
