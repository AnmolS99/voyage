package com.anmol.voyage.ui.daily

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withMatrix
import androidx.core.graphics.withTranslation
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.anmol.voyage.daily.PhoneTilt
import com.anmol.voyage.daily.PostcardLight
import com.anmol.voyage.daily.PostcardMotion
import com.anmol.voyage.daily.PostcardPoint
import com.anmol.voyage.daily.PostcardPose
import com.anmol.voyage.daily.PostcardTuning
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.rememberReduceMotion
import kotlin.math.roundToInt

/** The finished postcard as a stiff card hovering over the page — iOS's `FloatingPostcard`. */
@Composable
internal fun FloatingPostcard(image: Bitmap, description: String, modifier: Modifier = Modifier) {
    val calm = rememberReduceMotion()
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val motion = remember(calm) { PostcardMotion(calm) }
    var shown by remember { mutableStateOf(image) }
    var previous by remember { mutableStateOf<Bitmap?>(null) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(image) {
        if (image === shown) return@LaunchedEffect
        fade.snapTo(0f)
        previous = shown
        shown = image
        fade.animateTo(1f, tween(200))
        previous = null
    }
    val turnRate = if (calm) null else rememberTurnRate()
    var pose by remember { mutableStateOf(PostcardPose()) }
    LaunchedEffect(motion, turnRate) {
        val tilt = PhoneTilt()
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val seconds = (now - last) / 1e9
                last = now
                turnRate?.let {
                    tilt.turn(it.onScreen, seconds)
                    motion.lean(tilt.lean)
                }
                motion.advance(seconds)
                pose = motion.pose
            }
        }
    }
    Spacer(
        modifier
            .aspectRatio((1 / PostcardTuning.standard.aspect).toFloat())
            .semantics {
                contentDescription = description
                role = Role.Image
            }
            .pointerInput(motion) { dip(motion) }
            .drawWithCache {
                val painter = PostcardPainter(shown, previous, size, corner = 12.dp.toPx(), density, isDark)
                onDrawBehind { drawIntoCanvas { painter.draw(it.nativeCanvas, pose, fade.value) } }
            },
    )
}

/** Dips the card under a finger, letting go when the page or the sheet takes the touch to scroll. */
private suspend fun PointerInputScope.dip(motion: PostcardMotion) = awaitEachGesture {
    val finger = awaitFirstDown().position
    motion.press(PostcardPoint((finger.x - size.width / 2.0) / size.width, (finger.y - size.height / 2.0) / size.width))
    try {
        waitForUpOrCancellation()
    } finally {
        motion.release()
    }
}

private class PostcardPainter(image: Bitmap, previous: Bitmap?, size: Size, private val corner: Float, density: Float, isDark: Boolean) {
    private val width = size.width
    private val card = RectF(0f, 0f, size.width, size.height)
    private val corners = floatArrayOf(0f, 0f, card.right, 0f, card.right, card.bottom, 0f, card.bottom)
    private val projected = FloatArray(corners.size)
    private val matrix = Matrix()
    private val face = facePaint(image)
    private val oldFace = previous?.let(::facePaint)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = RadialGradient(0f, 0f, 1f, Color.White.toArgb(), Color.White.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP)
    private val glowPlace = Matrix()
    private val contact = Shadow(blur = 6 * density)
    private val cast = Shadow(blur = 26 * density)
    private val shadowInk = if (isDark) Color.Black else VoyagePalette.textPrimaryLight
    private val shadowStrength = if (isDark) 0.5 else 0.2

    fun draw(canvas: Canvas, pose: PostcardPose, fade: Float) {
        val light = PostcardLight.of(pose)
        cast.draw(canvas, light.cast)
        contact.draw(canvas, light.contact)

        for (i in corners.indices step 2) {
            val seen = pose.project(
                PostcardPoint(((corners[i] - card.centerX()) / width).toDouble(), ((corners[i + 1] - card.centerY()) / width).toDouble()),
            )
            projected[i] = card.centerX() + seen.x.toFloat() * width
            projected[i + 1] = card.centerY() + seen.y.toFloat() * width
        }
        matrix.setPolyToPoly(corners, 0, projected, 0, 4)
        shade.color = VoyagePalette.textPrimaryLight.copy(alpha = light.shade.toFloat()).toArgb()
        glowPlace.setScale(width * 0.836f, card.bottom * 0.836f)
        glowPlace.postTranslate(card.centerX() + light.sheen.x.toFloat() * width, card.centerY() + light.sheen.y.toFloat() * width)
        glow.setLocalMatrix(glowPlace)
        sheen.shader = glow
        sheen.alpha = opacity(light.sheen.opacity)
        canvas.withMatrix(matrix) {
            if (oldFace != null) drawRoundRect(card, corner, corner, oldFace)
            face.alpha = if (oldFace == null) 255 else opacity(fade.toDouble())
            drawRoundRect(card, corner, corner, face)
            drawRoundRect(card, corner, corner, shade)
            drawRoundRect(card, corner, corner, sheen)
        }
    }

    private fun facePaint(image: Bitmap) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        shader = BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(card.right / image.width, card.bottom / image.height) })
        }
    }

    private fun opacity(value: Double) = (value * 255).roundToInt().coerceIn(0, 255)

    /** Blurred once at a quarter of its size, since blurring every frame would be too slow. */
    private inner class Shadow(blur: Float) {
        private val margin = blur * 3
        private val area = RectF(-card.centerX() - margin, -card.centerY() - margin, card.centerX() + margin, card.centerY() + margin)
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val image = createBitmap((area.width() / 4).roundToInt(), (area.height() / 4).roundToInt(), Bitmap.Config.ALPHA_8)

        init {
            // Skia turns a blur radius into a deviation of 0.577 times its length.
            val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(blur / 4 / 0.577f, BlurMaskFilter.Blur.NORMAL) }
            Canvas(image).run {
                scale(0.25f, 0.25f)
                translate(margin, margin)
                drawRoundRect(card, corner, corner, brush)
            }
        }

        fun draw(canvas: Canvas, place: PostcardLight.Shadow) {
            paint.color = shadowInk.toArgb()
            paint.alpha = opacity(place.opacity * shadowStrength)
            canvas.withTranslation(card.centerX() + place.x.toFloat() * width, card.centerY() + place.y.toFloat() * width) {
                scale(place.scaleX.toFloat(), place.scaleY.toFloat())
                drawBitmap(image, null, area, paint)
            }
        }
    }
}

private class TurnRate(private val rotation: () -> Int) : SensorEventListener {
    private var x = 0.0
    private var y = 0.0

    /** The sensor's axes are fixed to the device, so they turn with the screen. */
    val onScreen
        get() = when (rotation()) {
            Surface.ROTATION_90 -> PostcardPoint(-y, x)
            Surface.ROTATION_180 -> PostcardPoint(-x, -y)
            Surface.ROTATION_270 -> PostcardPoint(y, -x)
            else -> PostcardPoint(x, y)
        }

    override fun onSensorChanged(event: SensorEvent) {
        x = event.values[0].toDouble()
        y = event.values[1].toDouble()
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

    fun rest() {
        x = 0.0
        y = 0.0
    }
}

@Composable
private fun rememberTurnRate(): TurnRate {
    val context = LocalContext.current
    val view = LocalView.current
    val rate = remember(view) { TurnRate { view.display?.rotation ?: Surface.ROTATION_0 } }
    LifecycleResumeEffect(rate) {
        val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let {
            sensors.registerListener(rate, it, SensorManager.SENSOR_DELAY_GAME)
        }
        onPauseOrDispose {
            sensors.unregisterListener(rate)
            rate.rest()
        }
    }
    return rate
}
