package app.emojet.keyboard.style

import android.graphics.Color
import app.emojet.keyboard.keyboard.KeyboardTheme

/** Aspect des touches. */
enum class KeyLook { FILLED, OUTLINED, FLAT;
    companion object { fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: FILLED }
}

/**
 * Toute l'apparence du clavier, réunie en une seule valeur immuable construite par
 * [app.emojet.keyboard.settings.KeyboardSettings.style]. Deux styles égaux donnent le même
 * clavier : c'est ce qui permet au service de ne se reconstruire que si nécessaire.
 */
data class KeyboardStyle(
    /** Palette complète, couleurs opaques. */
    val palette: KeyboardTheme = KeyboardTheme.LIGHT,
    val font: KeyboardFont = KeyboardFont.SYSTEM,
    val bold: Boolean = false,
    val textScale: Float = 1f,
    val cornerDp: Int = DEFAULT_CORNER_DP,
    val gapDp: Int = DEFAULT_GAP_DP,
    val look: KeyLook = KeyLook.FILLED,
    val keyOpacity: Float = 1f,
    val shadow: Boolean = true,
    val showHints: Boolean = true,
    val emojiScale: Float = 1f,
    val wallpaper: Wallpaper = Wallpaper.None,
    val wallpaperDim: Float = 0f,
    val photoStamp: Long = 0L,
    /** Couleur moyenne du fond d'écran (sans le voile) : décide du texte clair ou foncé. */
    val wallpaperColor: Int = palette.background,
    /** Vrai si l'utilisateur a imposé la couleur des lettres. */
    val customText: Boolean = false,
) {
    /**
     * Couleurs à utiliser par les vues : touches plus ou moins transparentes et, quand un fond
     * d'écran est affiché derrière elles, vues sans fond propre.
     */
    val theme: KeyboardTheme = resolveTheme()

    private fun resolveTheme(): KeyboardTheme {
        val hasWallpaper = wallpaper != Wallpaper.None
        // Sans fond de touche, les lettres sont lues directement sur le fond d'écran.
        val opacity = if (look == KeyLook.FILLED) keyOpacity else minOf(keyOpacity, 0.25f)
        val behind = if (hasWallpaper) ColorTools.blend(wallpaperColor, palette.background, wallpaperDim) else palette.background
        val onBackground = when {
            customText -> palette.keyText
            hasWallpaper -> ColorTools.readableOn(behind)
            else -> palette.onBackground
        }
        val seenThroughKey = ColorTools.blend(behind, palette.key, opacity)
        val keyText = if (customText || opacity >= 1f) palette.keyText else ColorTools.readableOn(seenThroughKey)
        return palette.copy(
            background = if (hasWallpaper) Color.TRANSPARENT else palette.background,
            key = ColorTools.withAlpha(palette.key, opacity),
            modifierKey = ColorTools.withAlpha(palette.modifierKey, opacity),
            keyText = keyText,
            keyHint = if (opacity >= 1f) palette.keyHint else ColorTools.withAlpha(keyText, 0.75f),
            shadow = if (shadow && opacity >= 1f) palette.shadow else Color.TRANSPARENT,
            onBackground = onBackground,
        )
    }

    companion object {
        const val DEFAULT_CORNER_DP = 7
        const val DEFAULT_GAP_DP = 6
    }
}
