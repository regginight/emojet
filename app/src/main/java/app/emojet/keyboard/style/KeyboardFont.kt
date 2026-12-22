package app.emojet.keyboard.style

import android.content.Context
import android.graphics.Typeface
import androidx.annotation.FontRes
import androidx.core.content.res.ResourcesCompat
import app.emojet.keyboard.R

/**
 * Polices proposées pour les lettres des touches : celles du système, et neuf polices libres
 * embarquées (licences : assets/licenses/fonts.txt). Elles changent l'aspect DU CLAVIER ;
 * pour le texte envoyé aux applications, voir [app.emojet.keyboard.core.TextStyle].
 */
enum class KeyboardFont(
    val label: String,
    @param:FontRes private val resource: Int = 0,
    private val family: String = "sans-serif",
) {
    SYSTEM("Roboto"),
    CONDENSED("Condensed", family = "sans-serif-condensed"),
    SERIF("Serif", family = "serif"),
    MONO("Monospace", family = "monospace"),
    FREDOKA("Fredoka", R.font.font_fredoka),
    BALOO("Baloo 2", R.font.font_baloo_2),
    COMIC("Comic Neue", R.font.font_comic_neue),
    BANGERS("Bangers", R.font.font_bangers),
    CAVEAT("Caveat", R.font.font_caveat),
    PACIFICO("Pacifico", R.font.font_pacifico),
    MARKER("Permanent Marker", R.font.font_permanent_marker),
    ORBITRON("Orbitron", R.font.font_orbitron),
    PIXEL("Pixelify Sans", R.font.font_pixelify_sans);

    /** Police prête à dessiner ; en cas d'échec de chargement, celle du système. */
    fun typeface(context: Context, bold: Boolean = false): Typeface {
        val base = when {
            this == SYSTEM -> Typeface.DEFAULT
            resource != 0 -> runCatching { ResourcesCompat.getFont(context, resource) }.getOrNull() ?: Typeface.DEFAULT
            else -> Typeface.create(family, Typeface.NORMAL)
        }
        return if (bold) Typeface.create(base, Typeface.BOLD) else base
    }

    companion object {
        fun fromName(name: String?): KeyboardFont = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}
