package app.emojet.keyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.PaintCompat
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import app.emojet.keyboard.R
import app.emojet.keyboard.core.TextStyle
import app.emojet.keyboard.emoji.EmojiViews
import app.emojet.keyboard.style.KeyboardStyle

/**
 * Choix du style d'écriture, affiché par-dessus le clavier (bouton « Aa »). Chaque style est
 * présenté tel qu'il apparaîtra chez le destinataire. [onChoice] reçoit null si on referme.
 */
@SuppressLint("ViewConstructor") // créé uniquement par le code
class TextStylePickerView(
    context: Context,
    private val style: KeyboardStyle,
    private val onChoice: (TextStyle?) -> Unit,
) : FrameLayout(context) {

    private val options = LinkedHashMap<TextStyle, TextView>()

    init {
        visibility = GONE
        isClickable = true   // rien ne traverse vers les touches cachées dessous
        val palette = style.palette
        setBackgroundColor(palette.background)

        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(context).apply {
            setText(R.string.text_style_title)
            setTextColor(palette.onBackground)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(14), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(context).apply {
            text = "✕"
            setTextColor(palette.onBackground)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
            background = EmojiViews.pressableBackground(context, palette)
            contentDescription = context.getString(R.string.action_close)
            setOnClickListener { dismiss(); onChoice(null) }
        }, LinearLayout.LayoutParams(dp(48), dp(40)))
        column.addView(header)

        val grid = GridLayout(context).apply { columnCount = 2; setPadding(dp(8), 0, dp(8), dp(8)) }
        val paint = Paint()
        TextStyle.entries.filter { isDisplayable(paint, it) }.forEach { option ->
            val view = TextView(context).apply {
                text = option.apply(context.getString(R.string.text_style_sample))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                gravity = Gravity.CENTER
                maxLines = 1
                contentDescription = context.getString(labelOf(option))
                setOnClickListener { dismiss(); onChoice(option) }
            }
            options[option] = view
            grid.addView(view, GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply {
                width = 0
                height = dp(44)
                setMargins(dp(3), dp(3), dp(3), dp(3))
            })
        }
        column.addView(ScrollView(context).apply { addView(grid) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        ViewCompat.setAccessibilityPaneTitle(this, context.getString(R.string.text_style_title))
    }

    /**
     * Ne participe pas au calcul de la hauteur du clavier : la liste, plus haute que lui, le ferait
     * grandir à l'ouverture. La racine nous redonne ensuite exactement sa propre hauteur.
     */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        else setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), 0)
    }

    fun show(current: TextStyle) {
        val palette = style.palette
        options.forEach { (option, view) ->
            val selected = option == current
            view.isSelected = selected
            view.setTextColor(if (selected) palette.onAccent else palette.keyText)
            view.background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(if (selected) palette.accent else palette.key)
            }
        }
        isVisible = true
    }

    fun dismiss() { isVisible = false }

    /** Styles proposés (exposé pour les tests). */
    val available: Set<TextStyle> get() = options.keys

    private fun dp(v: Int) = EmojiViews.dp(context, v.toFloat())

    companion object {
        /** Un vieux téléphone peut ne pas avoir les glyphes d'un style : on ne le propose pas. */
        private fun isDisplayable(paint: Paint, style: TextStyle): Boolean =
            style == TextStyle.NORMAL || style == TextStyle.UNDERLINE || style == TextStyle.STRIKE ||
                runCatching { PaintCompat.hasGlyph(paint, style.apply("a")) }.getOrDefault(true)

        fun labelOf(style: TextStyle): Int = when (style) {
            TextStyle.NORMAL -> R.string.text_style_normal
            TextStyle.BOLD -> R.string.text_style_bold
            TextStyle.ITALIC -> R.string.text_style_italic
            TextStyle.BOLD_ITALIC -> R.string.text_style_bold_italic
            TextStyle.SERIF_BOLD -> R.string.text_style_serif_bold
            TextStyle.SCRIPT -> R.string.text_style_script
            TextStyle.GOTHIC -> R.string.text_style_gothic
            TextStyle.OUTLINE -> R.string.text_style_outline
            TextStyle.TYPEWRITER -> R.string.text_style_typewriter
            TextStyle.WIDE -> R.string.text_style_wide
            TextStyle.BUBBLE -> R.string.text_style_bubble
            TextStyle.SQUARE -> R.string.text_style_square
            TextStyle.SMALL_CAPS -> R.string.text_style_small_caps
            TextStyle.UNDERLINE -> R.string.text_style_underline
            TextStyle.STRIKE -> R.string.text_style_strike
        }
    }
}
