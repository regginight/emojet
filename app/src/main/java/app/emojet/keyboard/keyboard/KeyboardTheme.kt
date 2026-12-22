package app.emojet.keyboard.keyboard

import android.graphics.Color
import androidx.core.graphics.toColorInt
import app.emojet.keyboard.style.ColorTools

/**
 * Palette de couleurs du clavier. Thèmes de base ([LIGHT], [DARK]) réglés à la main ; les
 * autres sont dérivés de trois couleurs par [build].
 * Contrastes vérifiés par les tests : texte/touche ≥ 4,5:1 (WCAG AA) dans tous les thèmes.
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
    /** Texte et icônes posés directement sur le fond (titres, ⚙…), sans touche derrière. */
    val onBackground: Int = keyHint,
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

        /** Palette complète à partir du fond, des touches et de l'accent ; le reste est calculé. */
        fun build(background: Int, key: Int, accent: Int, text: Int = ColorTools.readableOn(key)): KeyboardTheme {
            val dark = !ColorTools.isLight(key)
            val opposite = if (dark) Color.WHITE else Color.BLACK
            return KeyboardTheme(
                background = background,
                key = key,
                keyPressed = ColorTools.blend(key, opposite, 0.22f),
                modifierKey = ColorTools.blend(key, if (dark) Color.BLACK else opposite, if (dark) 0.28f else 0.14f),
                modifierKeyPressed = ColorTools.blend(key, opposite, 0.32f),
                keyText = text,
                keyHint = ColorTools.blend(text, key, 0.30f),
                accent = accent,
                onAccent = ColorTools.readableOn(accent),
                popupBackground = ColorTools.blend(key, Color.WHITE, if (dark) 0.10f else 0.5f),
                popupSelected = ColorTools.blend(accent, Color.WHITE, 0.25f),
                shadow = if (dark) "#66000000".toColorInt() else "#33000000".toColorInt(),
                isDark = dark,
                onBackground = ColorTools.withAlpha(ColorTools.readableOn(background), 0.85f),
            )
        }

        private fun build(background: String, key: String, accent: String) =
            build(background.toColorInt(), key.toColorInt(), accent.toColorInt())

        val AMOLED = build("#000000", "#1A1A1A", "#FFB300")
        val OCEAN = build("#0B2A3F", "#15476A", "#4DD0E1")
        val FOREST = build("#16291D", "#264A33", "#9CCC65")
        val LAVENDER = build("#E6DDF5", "#FBF8FF", "#7E57C2")
        val CANDY = build("#FFDCE8", "#FFF7FA", "#F06292")
        val SUNSET = build("#5B2333", "#8C3B45", "#FFB74D")
        val MINT = build("#CDEFE2", "#F5FFFB", "#26A69A")
        val LEMON = build("#FFF0B3", "#FFFDF2", "#F9A825")
        val COFFEE = build("#2E211C", "#4E3A32", "#D7A86E")
        val NEON = build("#0D0221", "#241043", "#FF2BD6")
    }
}
