package app.emojet.keyboard.style

import app.emojet.keyboard.R

/**
 * Fond d'écran du clavier. Enregistré sous forme de texte (réglage `wallpaper`) :
 * `none`, `photo`, `color:#RRGGBB`, `gradient:SUNSET`, `emoji:HEARTS`.
 */
sealed interface Wallpaper {
    val key: String

    data object None : Wallpaper { override val key = "none" }

    /** Photo de la galerie, copiée dans l'espace privé de l'application ([WallpaperPhoto]). */
    data object Photo : Wallpaper { override val key = "photo" }

    data class Solid(val color: Int) : Wallpaper {
        override val key get() = "color:%08X".format(color)
    }

    data class Gradient(val preset: GradientPreset) : Wallpaper {
        override val key get() = "gradient:${preset.name}"
    }

    data class EmojiPattern(val preset: PatternPreset) : Wallpaper {
        override val key get() = "emoji:${preset.name}"
    }

    companion object {
        fun parse(raw: String?): Wallpaper {
            val value = raw?.substringAfter(':', "").orEmpty()
            return when (raw?.substringBefore(':')) {
                "photo" -> Photo
                "color" -> value.toLongOrNull(16)?.let { Solid(it.toInt()) } ?: None
                "gradient" -> GradientPreset.entries.firstOrNull { it.name == value }?.let(::Gradient) ?: None
                "emoji" -> PatternPreset.entries.firstOrNull { it.name == value }?.let(::EmojiPattern) ?: None
                else -> None
            }
        }
    }
}

enum class GradientPreset(val labelRes: Int, vararg val colors: Int) {
    SUNSET(R.string.wall_sunset, 0xFFFF7E5F.toInt(), 0xFFFEB47B.toInt(), 0xFFFFD194.toInt()),
    CANDY(R.string.wall_candy, 0xFFFF9A9E.toInt(), 0xFFFAD0C4.toInt(), 0xFFFBC2EB.toInt()),
    LAGOON(R.string.wall_lagoon, 0xFF43CEA2.toInt(), 0xFF185A9D.toInt()),
    SKY(R.string.wall_sky, 0xFF89F7FE.toInt(), 0xFF66A6FF.toInt()),
    AURORA(R.string.wall_aurora, 0xFF0F2027.toInt(), 0xFF2C7744.toInt(), 0xFF5AFF9C.toInt()),
    GALAXY(R.string.wall_galaxy, 0xFF0B0B2B.toInt(), 0xFF4B1D77.toInt(), 0xFFB5179E.toInt()),
    FIRE(R.string.wall_fire, 0xFF8E0E00.toInt(), 0xFFF12711.toInt(), 0xFFF5AF19.toInt()),
    MEADOW(R.string.wall_meadow, 0xFFD4FC79.toInt(), 0xFF96E6A1.toInt()),
    PEACH(R.string.wall_peach, 0xFFFFECD2.toInt(), 0xFFFCB69F.toInt()),
    RAINBOW(
        R.string.wall_rainbow, 0xFFFF5F6D.toInt(), 0xFFFFC371.toInt(), 0xFFFFF275.toInt(),
        0xFF7BED9F.toInt(), 0xFF70A1FF.toInt(), 0xFFB185DB.toInt(),
    ),
    NIGHT(R.string.wall_night, 0xFF0F2027.toInt(), 0xFF203A43.toInt(), 0xFF2C5364.toInt()),
    CHOCOLATE(R.string.wall_chocolate, 0xFF3E2723.toInt(), 0xFF795548.toInt()),
}

enum class PatternPreset(val labelRes: Int, val background: Int, vararg val emojis: String) {
    LAUGH(R.string.wall_pattern_laugh, 0xFFFFF3CD.toInt(), "😂", "🤣", "😆"),
    HEARTS(R.string.wall_pattern_hearts, 0xFFFFE3EC.toInt(), "❤️", "💕", "💖"),
    FLOWERS(R.string.wall_pattern_flowers, 0xFFE6F7E9.toInt(), "🌸", "🌼", "🌷"),
    SPACE(R.string.wall_pattern_space, 0xFF14163A.toInt(), "⭐", "🚀", "🌙"),
    PARTY(R.string.wall_pattern_party, 0xFFEDE4FF.toInt(), "🎉", "🎈", "🍕"),
}
