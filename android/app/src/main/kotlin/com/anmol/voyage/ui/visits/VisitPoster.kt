package com.anmol.voyage.ui.visits

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.anmol.voyage.R
import com.anmol.voyage.state.Visit
import com.anmol.voyage.state.VisitPhotos
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.isDarkSurface
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * How a visit's photos share its poster: the cover on top, the rest in a row
 * below it — iOS's `VisitCardLayout`, with the same tests. In dp.
 */
internal object VisitCardLayout {
    val size = Size(282f, 376f)
    const val CORNER_RADIUS = 34f
    const val GAP = 3f
    const val SPACING = 12f
    const val COVER_SHARE = 0.66f

    /** How far a cover drifts as its card is scrolled by. */
    const val DRIFT = 13f
    const val YEAR_SIZE = 34f

    /** On the full page the year shrinks into the corner. */
    const val OPEN_YEAR_SCALE = 0.65f
    const val BUTTON_SIZE = 44f

    fun slots(count: Int, size: Size): List<Rect> {
        if (count <= 1) return listOf(Rect(Offset.Zero, size))
        val cover = size.height * COVER_SHARE
        val below = count - 1
        val tile = Size((size.width - GAP * (below - 1)) / below, size.height - cover - GAP)
        return listOf(Rect(0f, 0f, size.width, cover)) +
            List(below) { Rect(Offset(it * (tile.width + GAP), cover + GAP), tile) }
    }

    /** The height all the photos share between the card (0) and the full page (1). */
    fun photosHeight(size: Size, progress: Float): Float = lerp(size.height, size.height * COVER_SHARE, progress)

    /** The bottom of the cover between the card (0) and the full page (1). */
    fun coverHeight(count: Int, size: Size, progress: Float): Float =
        lerp(slots(count, size)[0].height, size.height * COVER_SHARE, progress)

    fun buttonsTop(insetTop: Float): Float = insetTop + 18

    /** The top of the year on the full page, level with the buttons. */
    fun openYearTop(insetTop: Float): Float =
        buttonsTop(insetTop) + (BUTTON_SIZE - YEAR_SIZE * OPEN_YEAR_SCALE) / 2

    /** The outline and meridians of the globe on the placeholder. */
    fun globe(size: Size): List<Rect> {
        val diameter = minOf(size.width, size.height) * 0.62f
        val center = Offset(size.width / 2, size.height * 0.44f)
        return listOf(1f, 0.64f, 0.22f).map { share ->
            Rect(Offset(center.x - diameter * share / 2, center.y - diameter / 2), Size(diameter * share, diameter))
        }
    }

    /**
     * A photo between the card (0) and the full page (1). The one on show grows over
     * the others, which take their places beside it only once it hides them.
     */
    fun photo(index: Int, count: Int, position: Float, size: Size, progress: Float): Rect {
        val page = Rect(Offset((index - position) * (size.width + GAP), 0f), Size(size.width, size.height * COVER_SHARE))
        val isOnShow = index == position.roundToInt()
        if (!isOnShow && progress >= 0.99f) return page
        val slot = slots(count, Size(size.width, photosHeight(size, progress)))[index]
        return if (isOnShow) lerp(slot, page, progress) else slot
    }

    /** The card waiting beside the one on show is a little smaller. [distance] is in cards. */
    fun scale(distance: Float): Float = 1 - 0.05f * distance.coerceIn(0f, 1f)

    fun drift(distance: Float): Float = -DRIFT * distance.coerceIn(-1f, 1f)

    /** The card on show, which at the end of the row is the last one. */
    fun onShow(scrolled: Float, count: Int, end: Float): Int {
        if (count > 1 && scrolled >= end - 4) return count - 1
        return (scrolled / (size.width + SPACING)).roundToInt().coerceIn(0, (count - 1).coerceAtLeast(0))
    }
}

/**
 * A visit's photos with its year, title and dates over the cover, anywhere between
 * its card (0) and its full page (1). What moves is read as it is laid out.
 *
 * @param position the photo on show, with how far it is dragged to the next.
 * @param openYear where the year ends up on the full page, clear of the cutout.
 * @param distance how many cards away from the first place in the row this is.
 */
@Composable
internal fun VisitPoster(
    visit: Visit,
    countryName: String,
    photos: List<String>,
    size: () -> Size,
    modifier: Modifier = Modifier,
    progress: () -> Float = { 0f },
    position: () -> Float = { 0f },
    openYear: Offset = Offset(20f, 0f),
    distance: () -> Float = { 0f },
    onTapPhoto: ((Int) -> Unit)? = null,
) {
    val onShow by remember(position) { derivedStateOf { position().roundToInt() } }
    val cover = { VisitCardLayout.coverHeight(photos.size, size(), progress()) }
    // A little wider than its place, and moving inside it as the card is scrolled by.
    val drifting = Modifier
        .layout { measurable, constraints ->
            val bleed = (VisitCardLayout.DRIFT * (1 - progress())).coerceAtLeast(0f).dp.roundToPx()
            val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth + 2 * bleed, constraints.maxHeight))
            layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-bleed, 0) }
        }
        .graphicsLayer { translationX = VisitCardLayout.drift(distance()).dp.toPx() }
    Box(modifier = modifier.clipToBounds()) {
        if (photos.isEmpty()) {
            Box(Modifier.placed { Rect(0f, 0f, size().width, cover()) }.clipToBounds()) { VisitPlaceholder(drifting) }
        }
        photos.forEachIndexed { index, name ->
            Box(
                Modifier
                    .zIndex(if (index == onShow) 1f else 0f)
                    .placed { VisitCardLayout.photo(index, photos.size, position(), size(), progress()) }
                    .clipToBounds()
                    // The whole card opens the cover.
                    .then(if (index > 0 && onTapPhoto != null) Modifier.clickable { onTapPhoto(index) } else Modifier),
            ) { VisitPhoto(name, if (index == 0) drifting else Modifier) }
        }
        Words(
            visit, countryName, openYear, progress,
            width = { size().width },
            bottom = if (photos.size > 1) 14f else 18f,
            modifier = Modifier.zIndex(2f).placed { Rect(0f, 0f, size().width, cover()) },
        )
    }
}

@Composable
private fun Words(
    visit: Visit,
    countryName: String,
    openYear: Offset,
    progress: () -> Float,
    width: () -> Float,
    bottom: Float,
    modifier: Modifier,
) {
    val density = LocalDensity.current
    // Part of the picture, so it does not follow the text size.
    val yearSize = with(density) { VisitCardLayout.YEAR_SIZE.dp.toSp() }
    val shadow = with(density) { Shadow(VoyagePalette.postcardShade.copy(alpha = 0.3f), Offset(0f, 1.dp.toPx()), 6.dp.toPx()) }
    Box(modifier = modifier.background(SHADE)) {
        BasicText(
            text = visit.year,
            style = textStyle(34, FontWeight.Bold).copy(
                fontSize = yearSize,
                lineHeight = yearSize,
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
                color = Color.White,
                shadow = shadow,
            ),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.graphicsLayer {
                val enlarged = lerp(1f, VisitCardLayout.OPEN_YEAR_SCALE, progress())
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = enlarged
                scaleY = enlarged
                translationX = lerp(20f, openYear.x, progress()).dp.toPx()
                translationY = lerp(18f, openYear.y, progress()).dp.toPx()
            },
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .graphicsLayer {
                    translationX = lerp(0f, openYear.x - 20, progress()).dp.toPx()
                    translationY = -lerp(bottom, 20f, progress()).dp.toPx()
                }
                .padding(horizontal = 20.dp),
        ) {
            BasicText(
                text = visit.nameIn(countryName),
                style = displayStyle(24).copy(color = Color.White, lineHeight = 1.08.em),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 19.sp, maxFontSize = 24.sp, stepSize = 1.sp),
                modifier = Modifier.layout { measurable, constraints ->
                    val room = (width() - 40 - lerp(0f, openYear.x - 20, progress())).coerceAtLeast(0f).dp.roundToPx()
                    val placeable = measurable.measure(Constraints(maxWidth = room, maxHeight = constraints.maxHeight))
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                },
            )
            visit.cardLine()?.let { dates ->
                BasicText(
                    text = dates,
                    style = textStyle(14, FontWeight.SemiBold).copy(color = Color.White),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 14.sp, stepSize = 0.5.sp),
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }
}

/** Measured and placed by [rect], in dp, read as it is laid out so it can move every frame. */
internal fun Modifier.placed(rect: () -> Rect) = layout { measurable, constraints ->
    val place = rect()
    val placeable = measurable.measure(
        Constraints.fixed(place.width.dp.roundToPx().coerceAtLeast(0), place.height.dp.roundToPx().coerceAtLeast(0)),
    )
    layout(constraints.constrainWidth(placeable.width), constraints.constrainHeight(placeable.height)) {
        placeable.place(place.left.dp.roundToPx(), place.top.dp.roundToPx())
    }
}

/** Stands in for the photos of a visit without any, the same for every country. */
@Composable
private fun VisitPlaceholder(modifier: Modifier) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(VoyagePalette.visitPlaceholderTop, VoyagePalette.visitPlaceholderBottom)))
        VisitCardLayout.globe(size).forEach {
            drawOval(Color.White, it.topLeft, it.size, alpha = 0.16f, style = Stroke(1.5.dp.toPx()))
        }
    }
}

/**
 * The country's painting, behind the invitation to add a first visit: by night when
 * the header above shows the day.
 */
@Composable
internal fun VisitPainting(painting: ImageBitmap?, modifier: Modifier = Modifier) =
    Picture(painting, VoyagePalette.postcardAccent, modifier.fillMaxSize())

/** One photo, filling the size it is given. */
@Composable
internal fun VisitPhoto(name: String, modifier: Modifier = Modifier) {
    val image by produceState(VisitPhotos.shared.cached(name)?.asImageBitmap(), name) {
        value = VisitPhotos.shared.image(name)?.asImageBitmap()
    }
    Picture(image, VoyagePalette.track(isDarkSurface()), modifier.fillMaxSize())
}

@Composable
private fun Picture(image: ImageBitmap?, behind: Color, modifier: Modifier) {
    Box(modifier = modifier.background(behind)) {
        image?.let {
            Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/** A restored backup has the photos' names without the files. */
internal fun Visit.photosHere(): List<String> = photos.filter(VisitPhotos.shared::exists)

internal fun Visit.nameIn(country: String): String = title.ifEmpty { country }

/** The dates beside the large year, if there is more to say than that. */
@Composable
internal fun Visit.cardLine(): String? {
    val elsewhere = stringResource(R.string.visit_photos_elsewhere).takeIf { photos.isNotEmpty() && photosHere().isEmpty() }
    return listOfNotNull(periodBesideYear, elsewhere).joinToString(" · ").ifEmpty { null }
}

/** The colour a visit lends the page around it, taken from its cover — iOS's `VisitAmbience`. */
internal object VisitAmbience {
    private const val SAMPLES = 24

    fun strength(isDark: Boolean): Float = if (isDark) 0.58f else 0.26f

    suspend fun color(visit: Visit?, painting: ImageBitmap?): Color? {
        val photo = visit?.photosHere()?.firstOrNull()
        if (visit != null && photo == null) return VoyagePalette.visitPlaceholderTop
        val cover = if (photo != null) VisitPhotos.shared.image(photo) else painting?.asAndroidBitmap()
        return cover?.let { withContext(Dispatchers.Default) { vivid(average(it)) } }
    }

    private fun average(image: Bitmap): Color {
        var red = 0f
        var green = 0f
        var blue = 0f
        for (row in 0 until SAMPLES) for (column in 0 until SAMPLES) {
            val pixel = Color(image.getPixel(image.width * column / SAMPLES, image.height * row / SAMPLES))
            red += pixel.red
            green += pixel.green
            blue += pixel.blue
        }
        val count = SAMPLES * SAMPLES
        return Color(red / count, green / count, blue / count)
    }

    /** An average is greyer than the picture feels. */
    private fun vivid(color: Color): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.RGBToHSV(
            (color.red * 255).roundToInt(), (color.green * 255).roundToInt(), (color.blue * 255).roundToInt(), hsv,
        )
        return Color.hsv(hsv[0], (hsv[1] * 1.5f).coerceAtMost(1f), hsv[2].coerceIn(0.35f, 0.7f))
    }
}

/** The light [visit] throws, changing slowly from the one before. */
@Composable
internal fun rememberVisitAmbience(visit: Visit?, painting: ImageBitmap? = null): State<Color> {
    val isDark = isDarkSurface()
    val color = remember { mutableStateOf<Color?>(null) }
    LaunchedEffect(visit?.id, visit?.photos?.firstOrNull(), painting) {
        color.value = VisitAmbience.color(visit, painting)
    }
    val light = color.value?.copy(alpha = VisitAmbience.strength(isDark)) ?: Color.Transparent
    return animateColorAsState(light, tween(durationMillis = 600), label = "visit ambience")
}

private val SHADE = Brush.verticalGradient(
    0f to VoyagePalette.postcardShade.copy(alpha = 0.36f),
    0.28f to VoyagePalette.postcardShade.copy(alpha = 0f),
    0.6f to VoyagePalette.postcardShade.copy(alpha = 0f),
    1f to VoyagePalette.postcardShade.copy(alpha = 0.74f),
)
