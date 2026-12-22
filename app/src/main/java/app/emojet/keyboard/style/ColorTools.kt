package app.emojet.keyboard.style

import android.graphics.Color
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils

/** Petits calculs de couleur partagés par les thèmes, l'éditeur d'emoji et les réglages. */
internal object ColorTools {

    fun isLight(@ColorInt color: Int): Boolean = ColorUtils.calculateLuminance(color) > 0.36

    /** Texte noir ou blanc, selon ce qui se lit le mieux sur [background]. */
    fun readableOn(@ColorInt background: Int): Int =
        if (ColorUtils.calculateContrast(INK, opaque(background)) >= ColorUtils.calculateContrast(Color.WHITE, opaque(background))) INK
        else Color.WHITE

    private const val INK = 0xFF1F1F1F.toInt()
    private fun opaque(@ColorInt color: Int) = ColorUtils.setAlphaComponent(color, 255)

    fun blend(@ColorInt a: Int, @ColorInt b: Int, ratio: Float): Int = ColorUtils.blendARGB(a, b, ratio)

    fun lighten(@ColorInt color: Int, ratio: Float): Int = blend(color, Color.WHITE, ratio)
    fun darken(@ColorInt color: Int, ratio: Float): Int = blend(color, Color.BLACK, ratio)

    /** Même couleur, opacité [alpha] entre 0 et 1. */
    fun withAlpha(@ColorInt color: Int, alpha: Float): Int =
        ColorUtils.setAlphaComponent(color, (alpha.coerceIn(0f, 1f) * 255).toInt())
}
