package com.anmol.voyage.ui.country

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anmol.voyage.R
import com.anmol.voyage.ui.theme.DisplayCapitalsCentre
import com.anmol.voyage.ui.theme.LocalVoyageFonts
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.displayCapitalsCentre
import com.anmol.voyage.ui.theme.rememberReduceMotion
import java.io.IOException
import java.io.InputStream
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream

/**
 * Painted header art for the country sheet, one day (light theme) and one night
 * (dark theme) image per country, made by `scripts/journey_art.py` and packaged
 * from `shared/data/journey/` as `<ISO>_day.webp` / `<ISO>_night.webp` — the
 * same files iOS bundles for `CountryExploreView`. Countries without art yet
 * keep the plain header.
 */
internal object JourneyArt {

    /** The banner's shape: the Journey design's 390 x 240 header. */
    const val ASPECT_RATIO = 390f / 240f

    fun assetPath(isoCode: String, isDark: Boolean): String =
        "journey/${isoCode}_${if (isDark) "night" else "day"}.webp"

    /** The art for [isoCode], or null when that country has none yet. */
    fun load(assets: AssetManager, isoCode: String, isDark: Boolean): ImageBitmap? = try {
        assets.open(assetPath(isoCode, isDark)).use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
    } catch (_: IOException) {
        null
    }

    /** The painting for the asked-for time of day, or the other one when that is missing. */
    fun loadEither(assets: AssetManager, isoCode: String, isDark: Boolean): ImageBitmap? =
        load(assets, isoCode, isDark) ?: load(assets, isoCode, !isDark)

    /** What each painting shows, keyed by ISO code — written by `journey_art.py export`. */
    const val PLACES = "journey/places.json"

    private val placesSerializer = MapSerializer(String.serializer(), String.serializer())

    @OptIn(ExperimentalSerializationApi::class)
    fun parsePlaces(input: InputStream): Map<String, String> =
        input.use { Json.decodeFromStream(placesSerializer, it) }

    /** Parsed on first use and kept, as iOS's `JourneyArt.places` is. */
    @Volatile private var places: Map<String, String>? = null

    private fun places(assets: AssetManager): Map<String, String> = places ?: try {
        parsePlaces(assets.open(PLACES))
    } catch (_: IOException) {
        emptyMap()
    }.also { places = it }

    fun codes(assets: AssetManager) = places(assets).keys.sorted()

    fun place(assets: AssetManager, isoCode: String): String? = places(assets)[isoCode]
}

/** The name of the place [isoCode]'s art shows, or null when it has none. */
@Composable
internal fun rememberJourneyPlace(isoCode: String?): String? {
    val assets = LocalContext.current.assets
    return remember(assets, isoCode) { isoCode?.let { JourneyArt.place(assets, it) } }
}

/**
 * The country's art, or null when it has none. Decoded during composition, not
 * after: whether there is art decides the sheet's layout (and its drag handle),
 * so loading it late would make the sheet jump. A 1170 x 720 WebP decodes in a
 * few milliseconds.
 */
@Composable
internal fun rememberJourneyArt(isoCode: String?, isDark: Boolean): ImageBitmap? {
    val assets = LocalContext.current.assets
    return remember(assets, isoCode, isDark) {
        isoCode?.let { JourneyArt.load(assets, it, isDark) }
    }
}

/**
 * The Journey design's header, as on iOS: the art full-bleed with the flag and
 * name over its top-left, which the art keeps as calm sky, fading at the bottom
 * into the sheet instead of ending on a hard edge.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JourneyHeader(
    art: ImageBitmap,
    flag: String,
    countryName: String,
    place: String?,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(JourneyArt.ASPECT_RATIO),
    ) {
        Image(
            bitmap = art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(JourneyArt.ASPECT_RATIO),
        )

        val sheet = BottomSheetDefaults.ContainerColor
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(56.dp)
                .background(
                    Brush.verticalGradient(
                        0f to sheet.copy(alpha = 0f),
                        0.55f to sheet.copy(alpha = 0.55f),
                        1f to sheet,
                    ),
                ),
        )

        val measurer = rememberTextMeasurer()
        val display = LocalVoyageFonts.current.display
        val density = LocalDensity.current
        BoxWithConstraints(modifier = Modifier.align(Alignment.TopStart).fillMaxWidth()) {
            val rowWidth = constraints.maxWidth
            val title = remember(countryName, flag, rowWidth, display, density) {
                val flagWidth = measurer.measure(flag, TextStyle(fontSize = TITLE_SIZE)).size.width
                val insets = with(density) { (TITLE_START + TITLE_END + FLAG_GAP).toPx() }
                JourneyTitle.fit(countryName, rowWidth - insets - flagWidth) { text ->
                    measurer.measure(
                        text,
                        TextStyle(fontFamily = display, fontWeight = FontWeight.Medium, fontSize = TITLE_SIZE),
                        softWrap = false,
                        maxLines = 1,
                    ).size.width.toFloat()
                }
            }
            val titleSize = title.size.sp
            Row(
                modifier = Modifier.padding(start = TITLE_START, end = TITLE_END, top = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(FLAG_GAP),
            ) {
                FlagText(
                    flag = flag,
                    country = countryName,
                    fontSize = TITLE_SIZE,
                    modifier = Modifier.alignBy { it.measuredHeight / 2 },
                )
                Text(
                    text = title.lines.joinToString("\n"),
                    fontFamily = display,
                    fontWeight = FontWeight.Medium,
                    fontSize = titleSize,
                    lineHeight = (title.size * TITLE_LINE_HEIGHT).sp,
                    color = VoyagePalette.textPrimary(isDark),
                    maxLines = title.lines.size,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .alignBy(DisplayCapitalsCentre)
                        .displayCapitalsCentre(titleSize)
                        .semantics { contentDescription = countryName },
                )
            }
        }

        if (place != null) {
            JourneyPlaceButton(
                place = place,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    // Above the fade, and clear of both edges when the name is long.
                    .padding(start = 12.dp, end = 12.dp, bottom = 24.dp),
            )
        }
    }
}

private val TITLE_SIZE = JourneyTitle.FULL_SIZE.sp
private const val TITLE_LINE_HEIGHT = 1.1f
private val TITLE_START = 20.dp
private val TITLE_END = 20.dp
private val FLAG_GAP = 12.dp

/**
 * How the Journey header sets a country's name beside its flag — iOS
 * `JourneyTitle`, same sizes and same rule. One line at 40 sp, shrunk to fit
 * down to 30 sp; a name still too long for that ("Democratic Republic of the
 * Congo") goes on two lines at 30 sp, broken where the two come out most even,
 * and shrunk only if its wider line still doesn't fit. Two lines at 30 sp stay
 * in the art's top third, which every painting keeps as open sky.
 */
internal object JourneyTitle {
    const val FULL_SIZE = 40f
    const val SMALLEST_SINGLE_LINE = 30f
    const val TWO_LINE_SIZE = 30f

    data class Fit(val size: Float, val lines: List<String>)

    /**
     * The size and lines for [name] in [width], where [widthAtFullSize] is how
     * wide a piece of it is set at [FULL_SIZE], in the same unit as [width].
     * Sizes are floored to half points so measuring and drawing never disagree
     * by a fraction.
     */
    fun fit(name: String, width: Float, widthAtFullSize: (String) -> Float): Fit {
        val oneLine = floorToHalf(minOf(FULL_SIZE, FULL_SIZE * width / widthAtFullSize(name)))
        val words = name.split(' ').filter { it.isNotEmpty() }
        if (oneLine >= SMALLEST_SINGLE_LINE || words.size < 2) return Fit(oneLine, listOf(name))
        val best = (1 until words.size)
            .map { i ->
                val first = words.take(i).joinToString(" ")
                val second = words.drop(i).joinToString(" ")
                Triple(first, second, maxOf(widthAtFullSize(first), widthAtFullSize(second)))
            }
            .minBy { it.third }
        return Fit(
            floorToHalf(minOf(TWO_LINE_SIZE, FULL_SIZE * width / best.third)),
            listOf(best.first, best.second),
        )
    }

    private fun floorToHalf(size: Float): Float = floor(size * 2) / 2
}

/**
 * A small pin over the Journey art that opens into the name of the place the
 * painting shows, and closes again on a second tap — iOS `JourneyPlaceButton`.
 * Kept faint so the art stays the subject.
 */
@Composable
private fun JourneyPlaceButton(place: String, modifier: Modifier = Modifier) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.journey_place)
    // One spring for the padding and the text, so the pill grows and shrinks in
    // a single motion — iOS animates all of it with one withAnimation. Fading the
    // text out before shrinking left the pill wide and empty for a moment.
    val padding by animateDpAsState(if (isOpen) 10.dp else 0.dp, placeSpring(), label = "place padding")
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(VoyagePalette.journeyChipBackground)
            .clickable(role = Role.Button, onClickLabel = label) { isOpen = !isOpen }
            .semantics { stateDescription = place }
            .defaultMinSize(minWidth = 26.dp, minHeight = 26.dp)
            .padding(horizontal = padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Place,
            contentDescription = label,
            tint = VoyagePalette.journeyChipContent,
            modifier = Modifier.size(13.dp),
        )
        AnimatedVisibility(
            visible = isOpen,
            enter = fadeIn(placeSpring()) + expandHorizontally(placeSpring(), expandFrom = Alignment.Start),
            exit = fadeOut(placeSpring()) + shrinkHorizontally(placeSpring(), shrinkTowards = Alignment.Start),
        ) {
            // The gap to the pin, inside the text so it shrinks away with it.
            BackAndForthText(text = place, modifier = Modifier.padding(start = 5.dp))
        }
    }
}

/**
 * The place's name on one line. A name too long for the pill — "The Bahrain
 * World Trade Center and Financial Harbour, Manama" — scrolls to its end and
 * back again, pausing at each, so all of it can be read — iOS
 * `BackAndForthText`, same pace and pauses. With animations off it stays still
 * and ends in an ellipsis.
 */
@Composable
private fun BackAndForthText(text: String, modifier: Modifier = Modifier) {
    val style = TextStyle(
        fontFamily = LocalVoyageFonts.current.text,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        color = VoyagePalette.journeyChipContent,
    )
    if (rememberReduceMotion()) {
        Text(text = text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
        return
    }
    var overflow by remember { mutableIntStateOf(0) }
    val offset = remember { Animatable(0f) }
    val density = LocalDensity.current.density
    LaunchedEffect(overflow) {
        offset.snapTo(0f)
        if (overflow <= 0) return@LaunchedEffect
        val travel = tween<Float>(
            durationMillis = (overflow / density / PLACE_SCROLL_DP_PER_SECOND * 1000).roundToInt(),
            easing = LinearEasing,
        )
        while (true) {
            delay(PLACE_SCROLL_PAUSE_MILLIS)
            offset.animateTo(overflow.toFloat(), travel)
            delay(PLACE_SCROLL_PAUSE_MILLIS)
            offset.animateTo(0f, travel)
        }
    }
    Text(
        text = text,
        style = style,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
            .clipToBounds()
            .layout { measurable, constraints ->
                // Measured at full length, then shown through a window no wider
                // than there is room for.
                val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
                val width = placeable.width.coerceIn(constraints.minWidth, constraints.maxWidth)
                (placeable.width - width).coerceAtLeast(0).let { if (it != overflow) overflow = it }
                layout(width, placeable.height) {
                    placeable.place(-offset.value.roundToInt(), 0)
                }
            },
    )
}

/** The place name's scrolling pace and its pause at each end — iOS `BackAndForthText`. */
private const val PLACE_SCROLL_DP_PER_SECOND = 30f
private const val PLACE_SCROLL_PAUSE_MILLIS = 1_500L

/**
 * The pin's spring: iOS `JourneyPlaceButton`'s pace, without its slight bounce.
 * A bouncing spring swings the closing padding and text width past zero, which
 * Compose rejects ("Padding must be non-negative").
 */
private fun <T> placeSpring() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
