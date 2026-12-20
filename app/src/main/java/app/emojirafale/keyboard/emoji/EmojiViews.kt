package app.emojirafale.keyboard.emoji

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import app.emojirafale.keyboard.keyboard.KeyboardTheme

/** Fabrique des petites vues partagées par la grille et la barre rapide. */
internal object EmojiViews {

    fun dp(context: Context, v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics).toInt()

    /** Fond d'une case : transparent, coloré quand elle est pressée. */
    fun pressableBackground(context: Context, theme: KeyboardTheme): StateListDrawable {
        val pressed = GradientDrawable().apply {
            cornerRadius = dp(context, 10f).toFloat()
            setColor(theme.keyPressed)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), android.graphics.Color.TRANSPARENT.toDrawable())
        }
    }

    /** Case contenant un emoji. */
    fun emojiCell(context: Context, theme: KeyboardTheme, sizeSp: Float): TextView =
        TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            includeFontPadding = false
            background = pressableBackground(context, theme)
            isSoundEffectsEnabled = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
}
