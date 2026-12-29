package app.emojet.keyboard.fresco

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import app.emojet.keyboard.R
import app.emojet.keyboard.emoji.EmojiViews
import app.emojet.keyboard.style.KeyboardStyle

/**
 * Panneau « Fresque », par-dessus le clavier : dessiner avec des emojis, partir d'un modèle, ou écrire
 * en géant le mot que l'on vient de taper.
 */
@SuppressLint("ViewConstructor") // créé uniquement par le code
class FrescoPanelView(context: Context, private val style: KeyboardStyle, private val actions: Actions) : FrameLayout(context) {

    interface Actions {
        /** Emojis proposés comme pinceaux, les plus utilisés d'abord. */
        fun brushes(): List<String>
        fun isSupported(emoji: String): Boolean

        /** Texte juste avant le curseur à écrire en géant, ou null. */
        fun wordBeforeCursor(): String?

        /** Écrit l'image. [replaced] = mot tapé que l'image remplace. Faux si le champ n'a qu'une ligne. */
        fun insertFresco(text: String, replaced: String?): Boolean
        fun onFrescoFeedback()
        fun onCloseFresco()
    }

    val canvas = FrescoCanvasView(context)
    private val palette = style.palette
    private val brushGrid = GridLayout(context).apply { columnCount = BRUSH_COLUMNS }
    private val fillerButton = label("", 18f)
    private val message = label("", 13f, palette.keyText)
    private val undo = ArrayDeque<Triple<Fresco, ((String) -> Fresco)?, String?>>()

    /** Modèle ou mot affiché, repeint quand on change de pinceau tant qu'il n'a pas été retouché. */
    private var source: ((String) -> Fresco)? = null
    private var word: String? = null
    private val hideMessage = Runnable { message.isVisible = false }

    init {
        visibility = GONE
        isClickable = true   // rien ne traverse vers les touches cachées dessous
        setBackgroundColor(palette.background)
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        // Modèles
        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        val models = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), 0, 0, 0) }
        models.addView(label(context.getString(R.string.fresco_word), 14f, palette.keyText).apply {
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(12), 0, dp(12), 0)
            background = card(palette.key)
            setOnClickListener { actions.onFrescoFeedback(); showWord() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34)).apply { marginEnd = dp(4) })
        FrescoShape.entries.filter { actions.isSupported(it.icon) }.forEach { shape ->
            models.addView(button(shape.icon, context.getString(R.string.fresco_model, shape.icon), 21f) {
                load(null) { brush -> shape.paint(brush, actions::isSupported) }
            }, LinearLayout.LayoutParams(dp(42), dp(40)))
        }
        header.addView(HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(models) },
            LinearLayout.LayoutParams(0, dp(42), 1f))
        header.addView(button("✕", context.getString(R.string.action_close), 18f) { actions.onCloseFresco() }, LinearLayout.LayoutParams(dp(48), dp(42)))
        column.addView(header)

        // Dessin à gauche, pinceaux et actions à droite
        val body = LinearLayout(context).apply { setPadding(dp(6), 0, dp(6), dp(6)) }
        val board = FrameLayout(context).apply { background = card(palette.key); setPadding(dp(3), dp(3), dp(3), dp(3)) }
        board.addView(canvas, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        message.apply {
            isVisible = false
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = card(palette.popupBackground)
        }
        ViewCompat.setAccessibilityLiveRegion(message, ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE)
        board.addView(message, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        body.addView(board, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 62f))

        val side = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), 0, 0, 0) }
        side.addView(ScrollView(context).apply { addView(brushGrid) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val tools = LinearLayout(context)
        fun tool(view: View) = tools.addView(view, LinearLayout.LayoutParams(0, dp(40), 1f))
        tool(button("↶", context.getString(R.string.fresco_undo), 20f) { undo() })
        tool(button("🗑", context.getString(R.string.fresco_clear), 17f) { load(null, null) })
        fillerButton.apply {
            gravity = Gravity.CENTER
            background = EmojiViews.pressableBackground(context, palette)
            setOnClickListener { actions.onFrescoFeedback(); nextFiller() }
        }
        tool(fillerButton)
        side.addView(tools)
        side.addView(label(context.getString(R.string.fresco_insert), 15f, palette.onAccent).apply {
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            background = card(palette.accent)
            setOnClickListener { actions.onFrescoFeedback(); insert() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42)))
        body.addView(side, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 38f))
        column.addView(body, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        ViewCompat.setAccessibilityPaneTitle(this, context.getString(R.string.fresco_title))
        setFiller(FILLERS.first())
        canvas.onStrokeStart = {
            remember()
            message.isVisible = false
            source = null   // retouché à la main : on ne repeint plus tout
        }
    }

    /** Ouvre le panneau. S'il y a un mot court avant le curseur, il s'affiche aussitôt en géant. */
    fun show() {
        val brushes = (actions.brushes() + BRUSHES).distinct().filter(actions::isSupported)
        brushGrid.removeAllViews()
        brushes.forEach { emoji ->
            brushGrid.addView(button(emoji, emoji, 22f) { pick(emoji) }.apply { tag = emoji }, GridLayout.LayoutParams().apply {
                width = 0
                height = dp(40)
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            })
        }
        undo.clear()
        source = null
        word = null
        canvas.fresco = Fresco(Fresco.COLUMNS, Fresco.ROWS)
        pick(brushes.first())
        isVisible = true
        if (actions.wordBeforeCursor() != null) showWord() else say(R.string.fresco_hint)
    }

    fun dismiss() {
        isVisible = false
        removeCallbacks(hideMessage)
    }

    private fun showWord() {
        val typed = actions.wordBeforeCursor() ?: return say(R.string.fresco_no_word)
        load(typed) { brush -> FrescoLetters.write(typed, brush)!! }
    }

    private fun load(newWord: String?, newSource: ((String) -> Fresco)?) {
        remember()
        source = newSource
        word = newWord
        canvas.fresco = newSource?.invoke(canvas.brush) ?: Fresco(Fresco.COLUMNS, Fresco.ROWS)
        message.isVisible = false
    }

    private fun pick(emoji: String) {
        canvas.brush = emoji
        source?.let { canvas.fresco = it(emoji) }
        brushGrid.children.forEach { it.background = if (it.tag == emoji) card(palette.accent) else EmojiViews.pressableBackground(context, palette) }
    }

    private fun nextFiller() {
        val usable = FILLERS.filter(actions::isSupported)
        setFiller(usable[(usable.indexOf(canvas.filler) + 1) % usable.size])
    }

    private fun setFiller(emoji: String) {
        canvas.filler = emoji
        fillerButton.text = emoji
        fillerButton.contentDescription = context.getString(R.string.fresco_background, emoji)
    }

    private fun remember() {
        undo.addLast(Triple(canvas.fresco.copy(), source, word))
        if (undo.size > MAX_UNDO) undo.removeFirst()
    }

    private fun undo() {
        val (fresco, previousSource, previousWord) = undo.removeLastOrNull() ?: return
        canvas.fresco = fresco
        source = previousSource
        word = previousWord
    }

    private fun insert() {
        if (canvas.fresco.isEmpty) return say(R.string.fresco_hint)
        if (actions.insertFresco(canvas.fresco.toText(canvas.filler), word)) actions.onCloseFresco() else say(R.string.fresco_single_line)
    }

    private fun say(text: Int) {
        message.setText(text)
        message.isVisible = true
        removeCallbacks(hideMessage)
        postDelayed(hideMessage, 3500)
    }

    private fun button(symbol: String, description: String, size: Float, action: () -> Unit) = label(symbol, size).apply {
        gravity = Gravity.CENTER
        background = EmojiViews.pressableBackground(context, palette)
        contentDescription = description
        setOnClickListener { actions.onFrescoFeedback(); action() }
    }

    private fun card(color: Int) = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(color) }

    private fun label(value: String, sizeSp: Float, color: Int = palette.onBackground) = TextView(context).apply {
        text = value
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        includeFontPadding = false
    }

    /** Le panneau prend la place du clavier, il ne doit pas le faire grandir. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        else setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), 0)
    }

    private fun dp(v: Int) = EmojiViews.dp(context, v.toFloat())

    private companion object {
        const val BRUSH_COLUMNS = 3
        const val MAX_UNDO = 30
        val FILLERS = listOf("⬜", "⬛", "🤍", "🖤", "🟦", "🟪", "🌸", "✨")
        val BRUSHES = listOf("❤️", "😂", "🔥", "🌸", "🎉", "💛", "💙", "💚", "🟥", "🟧", "🟨", "🟩", "🟦", "🟪", "🟫", "⬛", "⬜", "⭐", "🍕", "👑")
    }
}
