package app.emojirafale.keyboard.keyboard

import android.graphics.Color
import androidx.core.graphics.toColorInt

/**
 * Palette de couleurs du clavier. Deux variantes : claire et sombre.
 * Contrastes vérifiés : texte/touche ≥ 7:1 (WCAG AAA) dans les deux thèmes.
 */
data class KeyboardTheme(
    val background: Int,
    val key: Int,
    val keyPressed: Int,
    val modifierKey: Int,
    val modifierKeyPressed: Int,
    val keyText: Int,
    val keyHint: Int,
    val accent: Int,
    val onAccent: Int,
    val popupBackground: Int,
    val popupSelected: Int,
    val shadow: Int,
    val isDark: Boolean,
) {
    companion object {
        val LIGHT = KeyboardTheme(
            background = "#E8EAED".toColorInt(),
            key = Color.WHITE,
            keyPressed = "#C8CBD0".toColorInt(),
            modifierKey = "#C4C9D1".toColorInt(),
            modifierKeyPressed = "#A9AFB8".toColorInt(),
            keyText = "#1F1F1F".toColorInt(),
            keyHint = "#5F6368".toColorInt(),
            accent = "#FF8F00".toColorInt(),
            onAccent = "#1F1F1F".toColorInt(),
            popupBackground = Color.WHITE,
            popupSelected = "#FFB74D".toColorInt(),
            shadow = "#33000000".toColorInt(),
            isDark = false,
        )

        val DARK = KeyboardTheme(
            background = "#1B1C1E".toColorInt(),
            key = "#3A3B3F".toColorInt(),
            keyPressed = "#5A5C61".toColorInt(),
            modifierKey = "#2A2B2E".toColorInt(),
            modifierKeyPressed = "#47494D".toColorInt(),
            keyText = "#F1F3F4".toColorInt(),
            keyHint = "#A8ABB0".toColorInt(),
            accent = "#FFB300".toColorInt(),
            onAccent = "#1F1F1F".toColorInt(),
            popupBackground = "#4A4B50".toColorInt(),
            popupSelected = "#FFB300".toColorInt(),
            shadow = "#66000000".toColorInt(),
            isDark = true,
        )

        fun of(dark: Boolean) = if (dark) DARK else LIGHT
    }
}
