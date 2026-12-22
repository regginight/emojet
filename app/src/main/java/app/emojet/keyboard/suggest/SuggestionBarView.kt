package app.emojet.keyboard.suggest

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.emojet.keyboard.R
import app.emojet.keyboard.emoji.EmojiViews
import app.emojet.keyboard.keyboard.KeyboardTheme

/** Barre de trois mots au-dessus des lettres ; le plus probable est au centre, en gras. */
@SuppressLint("ViewConstructor") // créé uniquement par le code
class SuggestionBarView(
    context: Context,
    private val theme: KeyboardTheme,
    private val onPick: (String) -> Unit,
    private val onAdd: (String) -> Unit,
    /** Rend une case d'emoji (rafale comprise) capable d'afficher l'emoji reçu. */
    private val emojiCell: TextView,
    private val bindEmoji: (TextView, String) -> Unit,
) : LinearLayout(context) {

    private val cells: List<TextView>
    private val dividers = ArrayList<View>()

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(theme.background)
        cells = List(SLOTS) { slot ->
            if (slot > 0) {
                val divider = View(context).apply { setBackgroundColor(theme.onBackground); alpha = 0.2f }
                dividers += divider
                addView(divider, LayoutParams(dp(1f), dp(20f)))
            }
            TextView(context).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.MIDDLE
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setTextColor(theme.onBackground)
                if (slot == CENTER) typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(6f), 0, dp(6f), 0)
                background = EmojiViews.pressableBackground(context, theme)
                isSoundEffectsEnabled = false
                this@SuggestionBarView.addView(this, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            }
        }
        addView(emojiCell, LayoutParams(dp(50f), LayoutParams.MATCH_PARENT))
        show(emptyList(), null)
    }

    /**
     * @param words de la meilleure à la moins bonne suggestion
     * @param emoji emoji illustrant le mot
     * @param addable mot inconnu que l'on propose d'ajouter aux mots personnels, ou null
     */
    fun show(words: List<String>, addable: String?, emoji: String? = null) {
        // Pendant une rafale, la case ne doit pas changer sous le doigt.
        if (!emojiCell.isPressed) {
            emojiCell.visibility = if (emoji != null) VISIBLE else GONE
            if (emoji != null && emojiCell.tag != emoji) bindEmoji(emojiCell, emoji)
        }
        val slots = arrayOfNulls<String>(SLOTS)
        var addSlot = -1
        if (addable != null) {
            addSlot = if (words.isEmpty()) CENTER else LEFT
            slots[addSlot] = addable
        }
        val free = intArrayOf(CENTER, LEFT, RIGHT).filter { it != addSlot }
        words.take(free.size).forEachIndexed { i, word -> slots[free[i]] = word }

        cells.forEachIndexed { i, cell ->
            val word = slots[i]
            val adding = i == addSlot
            val label = if (adding && word != null) context.getString(R.string.suggestion_add, word) else word.orEmpty()
            if (cell.text.toString() != label) cell.text = label
            cell.contentDescription = if (adding && word != null) context.getString(R.string.suggestion_add_description, word) else null
            cell.isEnabled = word != null
            cell.importantForAccessibility = if (word != null) IMPORTANT_FOR_ACCESSIBILITY_YES else IMPORTANT_FOR_ACCESSIBILITY_NO
            cell.setOnClickListener(if (word == null) null else OnClickListener { if (adding) onAdd(word) else onPick(word) })
            cell.isClickable = word != null
        }
        dividers.forEach { it.visibility = if (slots.any { word -> word != null }) VISIBLE else INVISIBLE }
    }

    private fun dp(v: Float) = EmojiViews.dp(context, v)

    companion object {
        const val HEIGHT_DP = 40
        private const val SLOTS = 3
        private const val LEFT = 0
        private const val CENTER = 1
        private const val RIGHT = 2
    }
}
