package com.anmol.voyage.ui.visits

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.anmol.voyage.R
import com.anmol.voyage.state.Visit
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.rememberReduceMotion

/**
 * The country's visits as posters, newest first, under the Journey header — iOS's
 * `VisitsSection`.
 *
 * @param gutter the page's side padding, which the row of cards scrolls through.
 * @param frames filled with where each card is on screen, for the page that grows out of it.
 * @param openId the visit open on top, whose card is away.
 */
@Composable
internal fun VisitsSection(
    visits: List<Visit>,
    countryName: String,
    gutter: Dp,
    frames: MutableMap<String, Rect>,
    openId: String?,
    onAdd: () -> Unit,
    onOpen: (Visit, photo: Int) -> Unit,
) {
    var onShow by remember { mutableIntStateOf(0) }
    val light by rememberVisitAmbience(visits.getOrNull(onShow.coerceAtMost(visits.size - 1)))
    val card = @Composable { visit: Visit, distance: () -> Float, modifier: Modifier ->
        VisitCard(
            visit, countryName, distance,
            onOpen = { onOpen(visit, it) },
            modifier = modifier
                .onGloballyPositioned {
                    val end = Offset(it.size.width.toFloat(), it.size.height.toFloat())
                    frames[visit.id] = Rect(it.localToScreen(Offset.Zero), it.localToScreen(end))
                }
                .graphicsLayer { alpha = if (openId == visit.id) 0f else 1f },
        )
    }
    Column(
        modifier = Modifier.glow(gutter) { light },
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.visit_section),
                style = displayStyle(26),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            RoundButton(Icons.Rounded.Add, stringResource(R.string.visit_add), onAdd)
        }
        when (visits.size) {
            0 -> Empty(onAdd)
            1 -> card(visits[0], { 0f }, Modifier.fillMaxWidth())
            else -> Carousel(visits, gutter, onShowChange = { onShow = it }, card)
        }
    }
    if (visits.size <= 1) LaunchedEffect(Unit) { onShow = 0 }
}

@Composable
private fun Carousel(
    visits: List<Visit>,
    gutter: Dp,
    onShowChange: (Int) -> Unit,
    card: @Composable (Visit, distance: () -> Float, Modifier) -> Unit,
) {
    val list = rememberLazyListState()
    val density = LocalDensity.current.density
    val reduceMotion = rememberReduceMotion()
    val step = VisitCardLayout.size.width + VisitCardLayout.SPACING
    var width by remember { mutableIntStateOf(0) }
    val onShow by remember(visits.size, density) {
        derivedStateOf {
            val scrolled = list.firstVisibleItemIndex * step + list.firstVisibleItemScrollOffset / density
            val end = visits.size * step - VisitCardLayout.SPACING - (width / density - 2 * gutter.value)
            VisitCardLayout.onShow(scrolled, visits.size, end)
        }
    }
    LaunchedEffect(onShow) { onShowChange(onShow) }

    // Added or moved, the most recent visit is the one to see: left alone, the row
    // would stay with the card it was on.
    val order = visits.map { it.id }
    var shownOrder by rememberSaveable { mutableStateOf(order) }
    LaunchedEffect(order) {
        if (order != shownOrder) {
            shownOrder = order
            list.animateScrollToItem(0)
        }
    }
    LazyRow(
        state = list,
        flingBehavior = rememberSnapFlingBehavior(list, SnapPosition.Start),
        contentPadding = PaddingValues(horizontal = gutter),
        horizontalArrangement = Arrangement.spacedBy(VisitCardLayout.SPACING.dp),
        modifier = Modifier.reachingInto(gutter).onSizeChanged { width = it.width }.height(VisitCardLayout.size.height.dp),
    ) {
        items(visits, key = { it.id }) { visit ->
            val distance = {
                val item = if (reduceMotion) null else list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == visit.id }
                (item?.offset ?: 0) / density / step
            }
            card(
                visit,
                distance,
                Modifier.width(VisitCardLayout.size.width.dp).graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    scaleX = VisitCardLayout.scale(distance())
                    scaleY = scaleX
                },
            )
        }
    }
}

/** The light the poster on show throws on the page, which [gutter] keeps this clear of. */
private fun Modifier.glow(gutter: Dp, light: () -> Color) = drawBehind {
    val color = light()
    val left = -gutter.toPx()
    val height = size.height + 40.dp.toPx()
    val middle = Offset(size.width / 2, height / 2)
    // Past the edges of a phone, but gone before those of a wider page.
    val radius = if (size.width > 480.dp.toPx()) size.width / 2 + gutter.toPx() else size.width * 0.85f
    val squash = height / 2 / radius
    withTransform({
        clipRect(left, 0f, size.width - left, height)
        scale(1f, squash, middle)
    }) {
        drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), middle, radius), radius, middle)
    }
}

/** As wide as the page, whose [gutter] a parent has already kept clear. */
private fun Modifier.reachingInto(gutter: Dp) = layout { measurable, constraints ->
    val extra = gutter.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = 2 * extra))
    layout(placeable.width - 2 * extra, placeable.height) { placeable.place(-extra, 0) }
}

@Composable
private fun Empty(onAdd: () -> Unit) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(VisitCardLayout.EMPTY_HEIGHT.dp)
            .clip(CARD_SHAPE)
            .clickable(role = Role.Button, onClick = onAdd)
            .drawBehind {
                val line = 2.5.dp.toPx()
                drawRoundRect(
                    color.copy(alpha = 0.6f),
                    topLeft = Offset(line / 2, line / 2),
                    size = Size(size.width - line, size.height - line),
                    cornerRadius = CornerRadius(VisitCardLayout.CORNER_RADIUS.dp.toPx() - line / 2),
                    style = Stroke(
                        line,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(0f, 8.dp.toPx())),
                    ),
                )
            },
    ) {
        Text(stringResource(R.string.visit_add), style = textStyle(16, FontWeight.SemiBold), color = color)
    }
}

@Composable
private fun VisitCard(
    visit: Visit,
    countryName: String,
    distance: () -> Float,
    onOpen: (photo: Int) -> Unit,
    modifier: Modifier,
) {
    val description = "${visit.nameIn(countryName)}, ${visit.period}"
    BoxWithConstraints(
        modifier = modifier
            .height(VisitCardLayout.size.height.dp)
            .shadow(10.dp, CARD_SHAPE)
            .background(VoyagePalette.postcardShade)
            .clickable { onOpen(0) }
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick {
                    onOpen(0)
                    true
                }
            },
    ) {
        val size = Size(maxWidth.value, maxHeight.value)
        VisitPoster(
            visit, countryName, visit.photosHere(),
            size = { size },
            modifier = Modifier.fillMaxSize(),
            distance = distance,
            onTapPhoto = onOpen,
        )
    }
}

private val CARD_SHAPE = RoundedCornerShape(VisitCardLayout.CORNER_RADIUS.dp)
