package com.anmol.voyage.ui.visits

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import com.anmol.voyage.R
import com.anmol.voyage.state.Visit
import com.anmol.voyage.state.VisitPhotos
import com.anmol.voyage.ui.country.ExploreSectionHeader
import com.anmol.voyage.ui.theme.LocalVoyageFonts
import com.anmol.voyage.ui.theme.VoyagePalette
import kotlin.math.roundToInt

/**
 * How a visit's photos share its card: the cover on top, the rest below it —
 * iOS's `VisitCardLayout`. In dp.
 */
internal object VisitCardLayout {
    val size = Size(286f, 352f)
    const val CORNER_RADIUS = 22f
    const val GAP = 3f

    fun slots(count: Int): List<Rect> {
        if (count <= 1) return listOf(Rect(Offset.Zero, size))
        val cover = if (count == 2) 212f else 232f
        val below = count - 1
        val tile = Size((size.width - GAP * (below - 1)) / below, size.height - cover - GAP)
        return listOf(Rect(0f, 0f, size.width, cover)) +
            List(below) { Rect(Offset(it * (tile.width + GAP), cover + GAP), tile) }
    }

    /** A slot while the card's photos stretch to [pager] as the visit opens. */
    fun stretched(slot: Rect, pager: Size, progress: Float): Rect {
        val x = lerp(1f, pager.width / size.width, progress)
        val y = lerp(1f, pager.height / size.height, progress)
        return Rect(slot.left * x, slot.top * y, slot.right * x, slot.bottom * y)
    }

    /**
     * A photo between the card (0) and the pager (1). The one on show grows over
     * the others, which take their places beside it only once it hides them.
     */
    fun photo(index: Int, count: Int, position: Float, pager: Size, progress: Float): Rect {
        val slot = slots(count)[index]
        val page = Rect(Offset((index - position) * (pager.width + GAP), 0f), pager)
        return when {
            index == position.roundToInt() -> lerp(slot, page, progress)
            progress >= 0.99f -> page
            else -> stretched(slot, pager, progress)
        }
    }
}

/**
 * The country's visits, newest first, under the Journey header — iOS's `VisitsSection`.
 *
 * @param painting the cover of a visit without photos.
 * @param gutter the page's side padding, which the row of cards scrolls through.
 * @param frames filled with where each card is on screen, for the page that grows out of it.
 * @param openId the visit open on top, whose card is away.
 */
@Composable
internal fun VisitsSection(
    visits: List<Visit>,
    countryName: String,
    painting: ImageBitmap?,
    gutter: Dp,
    frames: MutableMap<String, Rect>,
    openId: String?,
    onAdd: () -> Unit,
    onOpen: (Visit, photo: Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ExploreSectionHeader(title = stringResource(R.string.visit_section), icon = Icons.Rounded.Luggage)
        if (visits.isEmpty()) {
            AddTile(onAdd, Modifier.fillMaxWidth().height(96.dp))
            return@Column
        }
        val list = rememberLazyListState()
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
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.reachingInto(gutter).height(VisitCardLayout.size.height.dp),
        ) {
            items(visits, key = { it.id }) { visit ->
                VisitCard(
                    visit = visit,
                    countryName = countryName,
                    painting = painting,
                    onOpen = { onOpen(visit, it) },
                    modifier = Modifier
                        .onGloballyPositioned { frames[visit.id] = Rect(it.positionOnScreen(), it.size.toSize()) }
                        .graphicsLayer { alpha = if (openId == visit.id) 0f else 1f },
                )
            }
            item { AddTile(onAdd, Modifier.width(116.dp).height(VisitCardLayout.size.height.dp)) }
        }
    }
}

/** As wide as the page, whose [gutter] a parent has already kept clear. */
private fun Modifier.reachingInto(gutter: Dp) = layout { measurable, constraints ->
    val extra = gutter.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = 2 * extra))
    layout(placeable.width - 2 * extra, placeable.height) { placeable.place(-extra, 0) }
}

@Composable
private fun AddTile(onClick: () -> Unit, modifier: Modifier) {
    val line = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    Column(
        modifier = modifier
            .clip(CARD_SHAPE)
            .clickable(role = Role.Button, onClick = onClick)
            .drawBehind {
                val stroke = 1.5.dp.toPx()
                drawRoundRect(
                    color = line,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(VisitCardLayout.CORNER_RADIUS.dp.toPx() - stroke / 2),
                    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))),
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Icon(Icons.Rounded.Add, contentDescription = null, tint = visitAccent(), modifier = Modifier.size(26.dp))
        Text(stringResource(R.string.visit_add), style = textStyle(15, FontWeight.SemiBold), color = visitAccent())
    }
}

@Composable
private fun VisitCard(visit: Visit, countryName: String, painting: ImageBitmap?, onOpen: (photo: Int) -> Unit, modifier: Modifier) {
    val photos = visit.photosHere()
    val slots = VisitCardLayout.slots(photos.size)
    val description = "${visit.nameIn(countryName)}, ${visit.period}"
    Box(
        modifier = modifier
            .size(VisitCardLayout.size.width.dp, VisitCardLayout.size.height.dp)
            .clip(CARD_SHAPE)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick {
                    onOpen(0)
                    true
                }
            },
    ) {
        if (photos.isEmpty()) VisitPainting(painting, Modifier.fillMaxSize().clickable { onOpen(0) })
        photos.forEachIndexed { index, name ->
            VisitPhoto(name, Modifier.inSlot(slots[index]).clickable { onOpen(index) })
        }
        VisitCaption(visit, countryName, Modifier.inSlot(slots[0]))
    }
}

private fun Modifier.inSlot(slot: Rect) = this
    .padding(start = slot.left.dp, top = slot.top.dp)
    .size(slot.width.dp, slot.height.dp)

/** The title and dates over the bottom of the cover. */
@Composable
internal fun VisitCaption(visit: Visit, countryName: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.background(CAPTION_SHADE), contentAlignment = Alignment.BottomStart) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = visit.nameIn(countryName),
                fontFamily = LocalVoyageFonts.current.display,
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
                lineHeight = 25.sp,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(visit.cardLine(), style = textStyle(14), color = Color.White.copy(alpha = 0.92f))
        }
    }
}

/** The country's painting stands in for the cover of a visit without photos. */
@Composable
internal fun VisitPainting(painting: ImageBitmap?, modifier: Modifier = Modifier) = Picture(painting, modifier)

/** A restored backup has the photos' names without the files. */
internal fun Visit.photosHere(): List<String> = photos.filter(VisitPhotos.shared::exists)

internal fun Visit.nameIn(country: String): String = title.ifEmpty { country }

@Composable
internal fun Visit.cardLine(): String =
    if (photosHere().isEmpty() && photos.isNotEmpty()) {
        "$period · ${stringResource(R.string.visit_photos_elsewhere)}"
    } else {
        period
    }

/** One photo, filling the size it is given. */
@Composable
internal fun VisitPhoto(name: String, modifier: Modifier = Modifier) {
    val image by produceState(VisitPhotos.shared.cached(name)?.asImageBitmap(), name) {
        value = VisitPhotos.shared.image(name)?.asImageBitmap()
    }
    Picture(image, modifier.fillMaxSize())
}

@Composable
private fun Picture(image: ImageBitmap?, modifier: Modifier) {
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        image?.let {
            Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

private val CARD_SHAPE = RoundedCornerShape(VisitCardLayout.CORNER_RADIUS.dp)

private val CAPTION_SHADE = Brush.verticalGradient(
    0.38f to VoyagePalette.postcardShade.copy(alpha = 0f),
    0.74f to VoyagePalette.postcardShade.copy(alpha = 0.62f),
    1f to VoyagePalette.postcardShade.copy(alpha = 0.84f),
)
