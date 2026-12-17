package com.anmol.voyage.ui.daily

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import com.anmol.voyage.daily.DailyPostcard
import com.anmol.voyage.ui.theme.VoyagePalette
import kotlin.math.max

internal fun drawPostcard(assets: AssetManager, card: DailyPostcard, art: Bitmap, square: Boolean): Bitmap {
    val width = 1080f
    val height = if (square) 1080f else 1350f
    val horizon = height - 580
    val image = createBitmap(width.toInt(), height.toInt())
    val canvas = Canvas(image)
    val ink = VoyagePalette.textPrimaryLight
    val muted = VoyagePalette.textSecondaryLight
    val accent = VoyagePalette.postcardAccent
    val display = Typeface.createFromAsset(assets, "fonts/Newsreader-Medium.ttf")
    val regular = Typeface.createFromAsset(assets, "fonts/SchibstedGrotesk-Regular.ttf")
    val bold = Typeface.createFromAsset(assets, "fonts/SchibstedGrotesk-SemiBold.ttf")
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    fun text(value: String, y: Float, limit: Float, size: Float, color: Color, right: Boolean = false, font: Typeface = bold) {
        paint.color = color.toArgb()
        paint.typeface = font
        paint.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
        paint.textSize = size
        val measured = paint.measureText(value)
        if (measured > limit) paint.textSize = size * limit / measured
        canvas.drawText(value, if (right) width - 58 else 58f, y, paint)
    }

    canvas.drawColor(VoyagePalette.backgroundLightTop.toArgb())
    val scale = max(width / art.width, horizon / art.height)
    val left = (width - art.width * scale) / 2
    val top = (horizon - art.height * scale) / 2
    canvas.withClip(0f, 0f, width, horizon) {
        canvas.drawBitmap(art, null, RectF(left, top, width - left, horizon - top), paint)
        val shade = VoyagePalette.postcardShade
        paint.shader = LinearGradient(0f, horizon - 330, 0f, horizon, shade.copy(alpha = 0f).toArgb(),
            shade.copy(alpha = 0.88f).toArgb(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, horizon - 330, width, horizon, paint)
        paint.shader = null
    }
    text(card.country, horizon - 102, 964f, 98f, Color.White, font = display)
    text(card.place, horizon - 46, 964f, 36f, Color.White)
    text("DAILY  /  3 OF 3", horizon + 68, 410f, 31f, accent)
    text(card.date, horizon + 68, 520f, 32f, muted, right = true)
    card.rows.forEachIndexed { index, row ->
        val y = horizon + 104 + index * 119
        paint.color = VoyagePalette.trackLight.toArgb()
        canvas.drawRect(58f, y, width - 58, y + 2, paint)
        text(row.name, y + 51, 635f, 38f, ink)
        text(row.score, y + 94, 635f, 33f, muted, font = regular)
        text(row.streak, y + 72, 300f, 30f, if (row.streak == "No streak") muted else accent, right = true)
    }
    paint.color = VoyagePalette.backgroundLightBottom.toArgb()
    canvas.drawRect(0f, height - 112, width, height, paint)
    val mark = assets.open("voyage-wordmark.png").use { BitmapFactory.decodeStream(it) }
    paint.colorFilter = PorterDuffColorFilter(ink.toArgb(), PorterDuff.Mode.SRC_IN)
    canvas.drawBitmap(mark, null, RectF(58f, height - 89, 262f, height - 23), paint)
    paint.colorFilter = null
    text("myvoyage.app/daily", height - 44, 600f, 32f, muted, right = true)
    return image
}
