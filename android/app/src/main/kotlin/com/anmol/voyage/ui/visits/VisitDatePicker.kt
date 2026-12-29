package com.anmol.voyage.ui.visits

import android.icu.text.DateFormatSymbols
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anmol.voyage.R
import com.anmol.voyage.state.VisitDate
import com.anmol.voyage.state.VisitDates
import com.anmol.voyage.state.VisitDates.End
import com.anmol.voyage.state.VisitDates.Mark
import com.anmol.voyage.state.VisitDates.Step
import com.anmol.voyage.ui.theme.Fold
import com.anmol.voyage.ui.theme.LocalVoyageFonts
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.stiffnessFor
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields

/** From and To: a year is enough, then a month, then exact days in a calendar — iOS's `VisitDatePicker`. */
@Composable
internal fun VisitDatePicker(dates: VisitDates, onChange: (VisitDates.() -> VisitDates) -> Unit) {
    val inset = Modifier.padding(horizontal = FORM_INSET)
    Column {
        Ends(dates, onChange, inset)
        Fold(open = dates.step == Step.MONTHS) { Years(dates, onChange) }
        Fold(open = dates.picksMonths) { Months(dates, onChange, inset) }
        Fold(open = dates.from?.month != null) { Links(dates, onChange, inset) }
        Fold(open = dates.step == Step.DAYS) { Calendar(dates, onChange, inset) }
    }
}

// region From and To

@Composable
private fun Ends(dates: VisitDates, onChange: (VisitDates.() -> VisitDates) -> Unit, modifier: Modifier) {
    val slide by animateFloatAsState(if (dates.end == End.TO) 1f else 0f, spring(0.9f, stiffnessFor(0.32f)))
    val pill by animateFloatAsState(if (dates.step == Step.DONE) 0f else 1f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(subtleFill())
            .padding(3.dp)
            .height(ENDS_HEIGHT),
    ) {
        Box(
            Modifier
                .fillMaxWidth(0.5f)
                .fillMaxHeight()
                .graphicsLayer {
                    translationX = slide * size.width
                    alpha = pill
                }
                .shadow(2.dp, RoundedCornerShape(13.dp))
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(13.dp)),
        )
        Row {
            Box(modifier = Modifier.weight(1f)) {
                EndButton(
                    name = stringResource(R.string.visit_from),
                    date = dates.from,
                    placeholder = stringResource(R.string.visit_pick_year),
                    selected = dates.end == End.FROM,
                    onClick = { onChange { focus(End.FROM) } },
                )
                PickArrow(active = dates.end == End.FROM && dates.step != Step.DONE)
            }
            Box(modifier = Modifier.weight(1f)) {
                EndButton(
                    name = stringResource(R.string.visit_to),
                    date = dates.to,
                    placeholder = stringResource(
                        if (dates.step == Step.DAYS && dates.end == End.TO) R.string.visit_last_day else R.string.visit_optional,
                    ),
                    selected = dates.end == End.TO,
                    enabled = dates.from != null,
                    onClick = { onChange { focus(End.TO) } },
                )
                if (dates.to != null) {
                    IconTap(
                        icon = Icons.Rounded.Close,
                        label = stringResource(R.string.visit_remove_end),
                        onClick = { onChange { clearEnd() } },
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                } else {
                    PickArrow(active = dates.end == End.TO && dates.step != Step.DONE)
                }
            }
        }
    }
}

/** Points at the choices below: this is a pick, not a text field. */
@Composable
private fun BoxScope.PickArrow(active: Boolean) {
    Icon(
        Icons.Rounded.KeyboardArrowDown,
        contentDescription = null,
        tint = if (active) visitAccent() else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).size(20.dp),
    )
}

@Composable
private fun EndButton(
    name: String,
    date: VisitDate?,
    placeholder: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .alpha(if (enabled) 1f else 0.5f)
            .clip(RoundedCornerShape(13.dp))
            .clickable(enabled = enabled, role = Role.Tab, onClick = onClick)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .padding(start = 14.dp, end = 40.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(name, style = textStyle(12), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = date?.label() ?: placeholder,
            style = textStyle(15, FontWeight.SemiBold),
            color = with(MaterialTheme.colorScheme) { if (date == null) onSurfaceVariant else onSurface },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// endregion

// region Years and months

@Composable
private fun Years(dates: VisitDates, onChange: (VisitDates.() -> VisitDates) -> Unit) {
    val list = rememberLazyListState()
    val before = with(LocalDensity.current) { 120.dp.roundToPx() }
    LaunchedEffect(dates.end, dates.step) {
        list.scrollToItem(dates.years.indexOf(dates.current?.year).coerceAtLeast(0), -before)
    }
    LazyRow(
        state = list,
        contentPadding = PaddingValues(horizontal = FORM_INSET),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 10.dp),
    ) {
        items(dates.years) { year ->
            Chip("$year", dates, VisitDate(year), Modifier.defaultMinSize(minWidth = 64.dp)) { onChange { pickYear(year) } }
        }
    }
}

@Composable
private fun Months(dates: VisitDates, onChange: (VisitDates.() -> VisitDates) -> Unit, modifier: Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val names = remember(locale) {
        DateFormatSymbols.getInstance(locale).getMonths(DateFormatSymbols.STANDALONE, DateFormatSymbols.ABBREVIATED)
    }
    val year = dates.current?.year ?: dates.today.year
    Column(modifier = modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in (1..12).chunked(6)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (month in row) {
                    Chip(names[month - 1], dates, VisitDate(year, month), Modifier.weight(1f), fontSize = 14) {
                        onChange { pickMonth(month) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Chip(
    name: String,
    dates: VisitDates,
    date: VisitDate,
    modifier: Modifier,
    fontSize: Int = 15,
    onClick: () -> Unit,
) {
    Marked(dates, date, idle = subtleFill(), radius = 14.dp, modifier = modifier.height(44.dp), onClick = onClick) { color ->
        Text(
            text = name,
            style = textStyle(fontSize, if (dates.mark(date) == Mark.SELECTED) FontWeight.SemiBold else FontWeight.Medium),
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** A year, month or day that is picked, between the two ends, or neither. */
@Composable
private fun Marked(
    dates: VisitDates,
    date: VisitDate,
    idle: Color,
    radius: Dp,
    modifier: Modifier,
    onClick: () -> Unit,
    content: @Composable (Color) -> Unit,
) {
    val mark = dates.mark(date)
    val fill by animateColorAsState(
        when (mark) {
            Mark.NONE -> idle
            Mark.SELECTED -> VoyagePalette.buttonColor
            Mark.BETWEEN -> VoyagePalette.buttonColor.copy(alpha = 0.28f)
        },
    )
    val allowed = dates.allows(date)
    Box(
        modifier = modifier
            .alpha(if (allowed) 1f else 0.35f)
            .clip(RoundedCornerShape(radius))
            .background(fill)
            .clickable(enabled = allowed, role = Role.Button, onClick = onClick)
            .semantics { selected = mark == Mark.SELECTED },
        contentAlignment = Alignment.Center,
    ) {
        content(if (mark == Mark.SELECTED) Color.White else MaterialTheme.colorScheme.onSurface)
    }
}

// endregion

// region Exact days

@Composable
private fun Links(dates: VisitDates, onChange: (VisitDates.() -> VisitDates) -> Unit, modifier: Modifier) {
    // The text sits on the form's edge, its touch area a little outside.
    Row(modifier = modifier.fillMaxWidth().padding(top = 2.dp)) {
        when (dates.step) {
            Step.MONTHS -> Link(stringResource(R.string.visit_add_days)) { onChange { showDays() } }
            Step.DAYS -> Link(stringResource(R.string.visit_just_month)) { onChange { justTheMonth() } }
            Step.DONE -> Link(stringResource(R.string.visit_change_days)) { onChange { focus(End.FROM) } }
        }
        Spacer(Modifier.weight(1f))
        if (dates.step == Step.DAYS) Link(stringResource(R.string.visit_done)) { onChange { finishDays() } }
    }
}

@Composable
private fun Link(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.height(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = textStyle(15, FontWeight.SemiBold), color = visitAccent()) }
}

@Composable
private fun Calendar(dates: VisitDates, onChange: (VisitDates.() -> VisitDates) -> Unit, modifier: Modifier) {
    val shown = YearMonth.of(dates.shown.year, dates.shown.month ?: 1)
    val locale = LocalConfiguration.current.locales[0]
    val firstWeekday = WeekFields.of(locale).firstDayOfWeek
    // ICU counts weekdays from Sunday at 1, java.time from Monday at 1.
    val weekdays = DateFormatSymbols.getInstance(locale).getWeekdays(DateFormatSymbols.STANDALONE, DateFormatSymbols.NARROW)
    val leading = Math.floorMod(shown.atDay(1).dayOfWeek.value - firstWeekday.value, 7)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTap(
                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                stringResource(R.string.visit_previous_month),
                onClick = { onChange { showMonth(-1) } },
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(dates.shown.label(longMonth = true), style = textStyle(15, FontWeight.SemiBold))
            }
            IconTap(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                stringResource(R.string.visit_next_month),
                enabled = dates.canShowNextMonth,
                onClick = { onChange { showMonth(1) } },
            )
        }
        Row(modifier = Modifier.clearAndSetSemantics { }) {
            repeat(7) { column ->
                Box(modifier = Modifier.weight(1f).height(20.dp), contentAlignment = Alignment.Center) {
                    Text(
                        weekdays[firstWeekday.plus(column.toLong()).value % 7 + 1],
                        style = textStyle(12),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // Always six weeks, so the arrows stay put from month to month.
        repeat(6) { week ->
            Row {
                repeat(7) { column ->
                    val day = week * 7 + column - leading + 1
                    val cell = Modifier.weight(1f).height(34.dp)
                    if (shown.isValidDay(day)) Day(dates, shown.atDay(day), cell, onChange) else Spacer(cell)
                }
            }
        }
    }
}

@Composable
private fun Day(dates: VisitDates, day: LocalDate, modifier: Modifier, onChange: (VisitDates.() -> VisitDates) -> Unit) {
    val date = VisitDate(day.year, day.monthValue, day.dayOfMonth)
    val label = date.label()
    Marked(
        dates,
        date,
        idle = Color.Transparent,
        radius = 12.dp,
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = label },
        onClick = { onChange { pickDay(date) } },
    ) { color ->
        Text(
            "${day.dayOfMonth}",
            style = textStyle(14, if (dates.mark(date) == Mark.SELECTED) FontWeight.SemiBold else FontWeight.Medium),
            color = color,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}

@Composable
private fun IconTap(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

// endregion

private val ENDS_HEIGHT = 58.dp

@Composable
internal fun textStyle(size: Int, weight: FontWeight = FontWeight.Medium) = TextStyle(
    fontFamily = LocalVoyageFonts.current.text,
    fontSize = size.sp,
    fontWeight = weight,
)

/** Newsreader, for the question and the title. */
@Composable
internal fun displayStyle(size: Int) = TextStyle(
    fontFamily = LocalVoyageFonts.current.display,
    fontSize = size.sp,
    fontWeight = FontWeight.SemiBold,
)
