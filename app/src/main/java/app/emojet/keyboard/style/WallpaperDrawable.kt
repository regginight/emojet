package app.emojet.keyboard.style

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.core.graphics.withClip
import kotlin.math.max

/**
 * Dessine le fond d'écran derrière tout le clavier, puis un voile de la couleur du thème
 * ([dim] de 0 à 1) qui garde les titres et les touches lisibles.
 */
class WallpaperDrawable(
    context: Context,
    private val wallpaper: Wallpaper,
    private val baseColor: Int,
    dim: Float,
) : Drawable() {

    private val density = context.resources.displayMetrics.density
    private val photo: Bitmap? = if (wallpaper == Wallpaper.Photo) WallpaperPhoto.load(context) else null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 26 * density
        alpha = 110
    }
    private val veil = ColorTools.withAlpha(baseColor, dim)
    private val source = Rect()
    private val target = RectF()

    override fun onBoundsChange(bounds: Rect) {
        if (wallpaper is Wallpaper.Gradient && !bounds.isEmpty) {
            paint.shader = LinearGradient(
                bounds.left.toFloat(), bounds.top.toFloat(), bounds.right.toFloat(), bounds.bottom.toFloat(),
                wallpaper.preset.colors, null, Shader.TileMode.CLAMP,
            )
        }
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        canvas.withClip(b) {
            when (wallpaper) {
                Wallpaper.None -> drawColor(baseColor)
                is Wallpaper.Solid -> drawColor(wallpaper.color)
                is Wallpaper.Gradient -> drawRect(b, paint)
                Wallpaper.Photo -> drawPhoto(this, b)
                is Wallpaper.EmojiPattern -> drawPattern(this, b, wallpaper.preset)
            }
            if (wallpaper != Wallpaper.None) drawColor(veil)
        }
    }

    /** Photo recadrée au centre pour remplir le clavier sans déformation. */
    private fun drawPhoto(canvas: Canvas, b: Rect) {
        val bitmap = photo ?: return canvas.drawColor(baseColor)
        val scale = max(b.width().toFloat() / bitmap.width, b.height().toFloat() / bitmap.height)
        val w = (b.width() / scale).toInt().coerceIn(1, bitmap.width)
        val h = (b.height() / scale).toInt().coerceIn(1, bitmap.height)
        val x = (bitmap.width - w) / 2
        val y = (bitmap.height - h) / 2
        source.set(x, y, x + w, y + h)
        target.set(b)
        canvas.drawBitmap(bitmap, source, target, paint)
    }

    private fun drawPattern(canvas: Canvas, b: Rect, preset: PatternPreset) {
        canvas.drawColor(preset.background)
        val step = 52 * density
        var row = 0
        var y = b.top + step * 0.6f
        while (y < b.bottom + step) {
            var x = b.left + if (row % 2 == 0) step * 0.5f else step
            var column = row
            while (x < b.right + step) {
                canvas.drawText(preset.emojis[column % preset.emojis.size], x, y, emojiPaint)
                column++
                x += step
            }
            y += step * 0.8f
            row++
        }
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Exigé par Drawable", ReplaceWith("PixelFormat.OPAQUE"))
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
