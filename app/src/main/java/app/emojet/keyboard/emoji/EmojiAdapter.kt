package app.emojet.keyboard.emoji

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

/**
 * Adaptateur de la grille d'emojis (défilement HORIZONTAL : le glissement vers le haut reste
 * libre pour choisir la teinte). Chaque case reçoit le même [RepeatTouchListener] :
 * c'est lui qui transforme un appui long en rafale.
 */
class EmojiAdapter(
    private val host: EmojiHost,
    private val touchListener: RepeatTouchListener,
) : RecyclerView.Adapter<EmojiAdapter.Holder>() {

    private var items: List<String> = emptyList()

    /** Largeur d'une case, calculée par le panneau pour remplir exactement l'écran. */
    var cellWidthPx: Int = 0
        @SuppressLint("NotifyDataSetChanged")
        set(value) {
            if (field != value) { field = value; notifyDataSetChanged() }
        }

    class Holder(val text: TextView) : RecyclerView.ViewHolder(text)

    @SuppressLint("NotifyDataSetChanged") // changement complet de catégorie : tout est remplacé
    fun submit(newItems: List<String>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    // Le toucher est géré par RepeatTouchListener ; TalkBack active la case via setOnClickListener.
    @SuppressLint("ClickableViewAccessibility")
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val cell = EmojiViews.emojiCell(parent.context, host.theme, CELL_TEXT_SP * host.emojiScale).apply {
            layoutParams = RecyclerView.LayoutParams(cellWidth(parent), ViewGroup.LayoutParams.MATCH_PARENT)
            setOnTouchListener(touchListener)
            // Activation via TalkBack (double tape) : une seule frappe.
            setOnClickListener(EmojiCells.clickOnce(host))
        }
        return Holder(cell)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val width = cellWidth(holder.text)
        if (holder.text.layoutParams.width != width) holder.text.layoutParams.width = width
        holder.text.setTextColor(host.theme.keyText)
        EmojiCells.bind(holder.text, items[position], host)
    }

    private fun cellWidth(view: View): Int =
        if (cellWidthPx > 0) cellWidthPx else EmojiViews.dp(view.context, MIN_CELL_WIDTH_DP)

    override fun onViewRecycled(holder: Holder) {
        holder.text.isPressed = false
        super.onViewRecycled(holder)
    }

    companion object {
        const val CELL_TEXT_SP = 27f
        const val CELL_HEIGHT_DP = 50f
        const val MIN_CELL_WIDTH_DP = 46f

        fun View.emojiTag(): String? = tag as? String
    }
}
