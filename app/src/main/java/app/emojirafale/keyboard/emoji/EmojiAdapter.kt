package app.emojirafale.keyboard.emoji

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

/**
 * Adaptateur de la grille d'emojis. Chaque case reçoit le même [RepeatTouchListener] :
 * c'est lui qui transforme un appui long en rafale.
 */
class EmojiAdapter(
    private val host: EmojiHost,
    private val touchListener: RepeatTouchListener,
) : RecyclerView.Adapter<EmojiAdapter.Holder>() {

    private var items: List<String> = emptyList()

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
        val cell = EmojiViews.emojiCell(parent.context, host.theme, CELL_TEXT_SP).apply {
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                EmojiViews.dp(parent.context, CELL_HEIGHT_DP),
            )
            setOnTouchListener(touchListener)
            // Activation via TalkBack (double tape) : une seule frappe.
            setOnClickListener { v -> (v.tag as? String)?.let { host.commitEmoji(it, 1); host.onEmojiGestureEnd(it, 1) } }
        }
        return Holder(cell)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val emoji = items[position]
        holder.text.text = emoji
        holder.text.tag = emoji
        holder.text.contentDescription = emoji
    }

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
