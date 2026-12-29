package com.anmol.voyage.ui.visits

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anmol.voyage.R
import com.anmol.voyage.state.VisitDate
import com.anmol.voyage.state.VisitDates
import com.anmol.voyage.ui.theme.LocalVoyageFonts
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.isDarkSurface
import com.anmol.voyage.ui.theme.rememberFrameClock
import com.anmol.voyage.ui.theme.rememberReduceMotion
import java.text.DateFormatSymbols
import kotlin.math.abs

/** The timeline a visit's dates are picked on — iOS's `VisitDial`. */
@Composable
internal fun VisitDial(dates: VisitDates, onChange: ((VisitDates) -> VisitDates) -> Unit, modifier: Modifier = Modifier) {
    val motion = remember { VisitDialMotion(dates.current.firstDay, dates.precision) }
    val clock = rememberFrameClock()
    val haptics = LocalHapticFeedback.current
    val reduceMotion = rememberReduceMotion()
    val current by rememberUpdatedState(dates)
    val change by rememberUpdatedState(onChange)
    // Only a turn by hand picks what it passes, not a zoom or a switch of ends.
    var isTurning by remember { mutableStateOf(false) }

    val pickMark = {
        if (isTurning && !motion.isZooming) {
            val mark = current.markNearest(motion.position)
            if (mark != current.current.firstDay) {
                change { it.pick(mark) }
                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
        }
    }
    val aim = { day: Int, settle: Double ->
        motion.aim(day, current.precision, settle)
        clock.run { seconds ->
            val moves = motion.step(seconds.toDouble(), reduceMotion)
            pickMark()
            moves
        }
    }
    LaunchedEffect(dates.end, dates.precision) {
        isTurning = false
        aim(current.current.firstDay, 0.13)
    }

    val isDark = isDarkSurface()
    val ink = if (isDark) Color.White else VoyagePalette.textPrimary(false)
    val accent = visitAccent()
    val measurer = rememberTextMeasurer(cacheSize = 96)
    val labels = TextStyle(fontFamily = LocalVoyageFonts.current.text, fontWeight = FontWeight.SemiBold)
    val months = remember { DateFormatSymbols.getInstance().shortMonths.take(12) }
    val name = stringResource(if (dates.end == VisitDates.End.FROM) R.string.visit_from else R.string.visit_to)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(DIAL_HEIGHT)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(EDGES, blendMode = BlendMode.DstIn)
            }
            .semantics {
                contentDescription = name
                stateDescription = dates.current.label(longMonth = true)
                // A twentieth of the range is TalkBack's step, so that is one mark either way.
                progressBarRangeInfo = ProgressBarRangeInfo(0f, -10f..10f)
                setProgress { target ->
                    val day = current.markBeside(current.current.firstDay, if (target > 0) 1 else -1)
                    change { it.pick(day) }
                    aim(day, 0.13)
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val velocity = VelocityTracker()
                    velocity.addPointerInputChange(down)
                    motion.grab()
                    isTurning = true
                    var moved = 0f
                    var isTurned = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val finger = event.changes.firstOrNull { it.id == down.id }
                        if (finger == null || finger.isConsumed) {
                            // The page scrolls instead.
                            aim(current.markNearest(motion.position), 0.12)
                            break
                        }
                        velocity.addPointerInputChange(finger)
                        moved += finger.positionChange().x
                        if (abs(moved) > 4.dp.toPx()) isTurned = true
                        if (abs(moved) > viewConfiguration.touchSlop) finger.consume()
                        motion.drag(moved.toDp().value.toDouble(), current.bounds, size.width.toDp().value.toDouble())
                        pickMark()
                        if (finger.pressed) continue
                        if (isTurned) {
                            val speed = velocity.calculateVelocity().x.toDp().value.toDouble()
                            val isThrown = abs(speed) > 250
                            aim(current.markNearest(motion.landing(if (isThrown) speed else 0.0)), if (isThrown) 0.325 else 0.12)
                        } else {
                            val tapped = motion.position + (finger.position.x - size.width / 2).toDp().value / motion.scale
                            aim(current.markNearest(tapped), 0.12)
                        }
                        break
                    }
                }
            },
    ) {
        val strip = Strip(this, dates, motion, measurer, labels, months, ink, accent, isDark)
        val lens = Rect(Offset(center.x - 31.dp.toPx(), 6.dp.toPx()), Size(62.dp.toPx(), 86.dp.toPx()))
        val shape = Path().apply { addRoundRect(RoundRect(lens, CornerRadius(26.dp.toPx()))) }
        clipPath(shape, ClipOp.Difference) { strip.draw(reach = center.x.toDp(), isMagnified = false) }
        clipPath(shape) {
            drawRect(Color.White.copy(alpha = if (isDark) 0.13f else 0.62f), lens.topLeft, lens.size)
            val edge = if (isDark) Color.White.copy(alpha = 0.2f) else VoyagePalette.buttonColor.copy(alpha = 0.18f)
            drawRect(
                Brush.radialGradient(0.35f to edge.copy(alpha = 0f), 1f to edge, center = lens.center, radius = 52.dp.toPx()),
                lens.topLeft, lens.size,
            )
            scale(1.22f, pivot = Offset(center.x, 52.dp.toPx())) { strip.draw(reach = 60.dp, isMagnified = true) }
        }
        if (!isDark) drawPath(shape, Color.Black.copy(alpha = 0.14f), style = Stroke(2.dp.toPx()))
        drawPath(
            shape,
            Brush.linearGradient(
                0f to Color.White.copy(alpha = 0.95f), 0.35f to Color.White.copy(alpha = 0.18f),
                0.65f to Color.White.copy(alpha = 0.12f), 1f to Color.White.copy(alpha = 0.8f),
                start = lens.topLeft, end = lens.bottomRight,
            ),
            style = Stroke(1.3.dp.toPx()),
        )
    }
}

/** The marks, names and trip, drawn once around the lens and once larger inside it. */
private class Strip(
    private val scope: DrawScope,
    private val dates: VisitDates,
    motion: VisitDialMotion,
    private val measurer: TextMeasurer,
    private val labels: TextStyle,
    private val months: List<String>,
    private val ink: Color,
    private val accent: Color,
    private val isDark: Boolean,
) {
    private val position = motion.position
    private val scale = motion.scale
    private val today = dates.today.firstDay
    private val start = VisitDate(VisitDates.FIRST_YEAR).firstDay

    fun draw(reach: Dp, isMagnified: Boolean) = with(scope) {
        val first = (position - reach.value / scale).toInt() - 40
        val last = (position + reach.value / scale).toInt() + 40
        fun distance(day: Int) = ((day - position) * scale).toFloat()
        fun x(day: Int) = center.x + distance(day).dp.toPx()

        fun bar(left: Float, top: Float, width: Float, height: Float, radius: Float, color: Color) = drawRoundRect(
            color,
            Offset(left, top.dp.toPx()),
            Size(width, height.dp.toPx()),
            CornerRadius(radius.dp.toPx()),
        )

        fun tick(day: Int, height: Float, opacity: Float) {
            if (opacity <= 0 || day < start) return
            val color = ink.copy(alpha = opacity * if (day > today) 0.25f else 1f)
            bar(x(day) - 1.dp.toPx(), 46 - height / 2, 2.dp.toPx(), height, 1f, color)
        }

        // Names fade out at the edge of the lens rather than being cut by it.
        fun name(text: String, day: Int, opacity: Float, isAbove: Boolean = false) {
            val away = abs(distance(day))
            val visible = opacity * if (isMagnified) 1 - ease(away, 8f, 22f) else ease(away, 38f, 54f)
            if (visible <= 0 || day < start) return
            val layout = measurer.measure(text, labels.copy(fontSize = (if (isAbove) 13 else 14).dp.toSp()), maxLines = 1)
            val baseline = if (isMagnified) (if (isAbove) 27 else 77) else if (isAbove) 20 else 84
            drawText(
                layout,
                ink.copy(alpha = visible * if (day > today) 0.3f else 1f),
                Offset(x(day) - layout.size.width / 2f, baseline.dp.toPx() - layout.firstBaseline),
            )
        }

        val to = dates.to
        if (to != null && dates.from.firstDay < to.firstDay) {
            val left = x(dates.from.firstDay) - 3.dp.toPx()
            bar(left, 30f, x(to.firstDay) + 3.dp.toPx() - left, 32f, 12f, VoyagePalette.buttonColor.copy(alpha = if (isDark) 0.42f else 0.38f))
        }

        val dayWidth = scale.toFloat()
        val monthWidth = dayWidth * 30.44f
        val yearWidth = dayWidth * 365.25f
        if (dayWidth > 2) {
            for (day in first..last) {
                val number = VisitDate.ofDay(day).day ?: 1
                if (number > 1) tick(day, 14f, 0.55f * ease(dayWidth, 4f, 14f))
                name(number.toString(), day, 0.85f * ease(dayWidth, 16f, 30f))
            }
        }
        for (year in maxOf(VisitDates.FIRST_YEAR, VisitDate.ofDay(first).year)..VisitDate.ofDay(last).year) {
            if (monthWidth > 4) {
                for (month in 1..12) {
                    val day = VisitDate(year, month).firstDay
                    if (day !in first..last) continue
                    if (month > 1) tick(day, if (dayWidth > 8) 24f else 18f, 0.7f * ease(monthWidth, 5f, 16f))
                    name(months[month - 1], day, 0.85f * ease(monthWidth, 24f, 42f) * (1 - ease(dayWidth, 8f, 20f)))
                    name(months[month - 1], day, 0.7f * ease(dayWidth, 10f, 24f), isAbove = true)
                }
            }
            val day = VisitDate(year).firstDay
            val isFifth = year % 5 == 0
            tick(day, if (isFifth) 28f else 20f, if (isFifth) 0.9f else 0.6f)
            name(year.toString(), day, if (isFifth || isMagnified) 0.85f * (1 - ease(yearWidth, 168f, 360f)) else 0f)
            name(year.toString(), day, 0.7f * ease(monthWidth, 20f, 40f) * (1 - ease(dayWidth, 8f, 16f)), isAbove = true)
        }

        for (end in listOfNotNull(dates.from, dates.to)) bar(x(end.firstDay) - 2.5.dp.toPx(), 30f, 5.dp.toPx(), 32f, 2.5f, accent)
    }

    private fun ease(value: Float, from: Float, to: Float) = ((value - from) / (to - from)).coerceIn(0f, 1f)
}

private val DIAL_HEIGHT = 104.dp

private val EDGES = Brush.horizontalGradient(
    0f to Color.Transparent, 0.16f to Color.Black, 0.84f to Color.Black, 1f to Color.Transparent,
)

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
