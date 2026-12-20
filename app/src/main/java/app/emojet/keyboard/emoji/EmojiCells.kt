package app.emojet.keyboard.emoji

import android.view.View
import android.widget.TextView
import androidx.core.view.ViewCompat
import app.emojet.keyboard.R

/**
 * Comportement commun à toutes les cases d'emoji (grille, barre rapide, résultats de
 * recherche) : rafale par appui long, choix de teinte par glissement vers le haut,
 * accessibilité.
 */
internal object EmojiCells {

    /** Écouteur partagé : chaque case porte son emoji dans `tag`. */
    fun touchListener(host: EmojiHost): RepeatTouchListener = RepeatTouchListener(
        configProvider = { host.emojiRepeatConfig() },
        fireOnPress = false,
        callbacks = object : RepeatTouchListener.Callbacks {
            override fun onFire(view: View, count: Int) {
                (view.tag as? String)?.let { host.commitEmoji(it, count) }
            }

            override fun onRepeatStart(view: View) {
                (view.tag as? String)?.let { host.onEmojiRepeatStart(it) }
            }

            override fun onLimitReached(view: View, count: Int) {
                (view.tag as? String)?.let { host.onEmojiLimitReached(it, count) }
            }

            override fun onGestureEnd(view: View, total: Int, wasRepeating: Boolean) {
                (view.tag as? String)?.let { host.onEmojiGestureEnd(it, total) }
            }

            override fun onSwipeUp(view: View): Boolean {
                val emoji = (view.tag as? String)?.takeIf(SkinTone::supports) ?: return false
                host.showEmojiTones(view, emoji)
                return true
            }
        },
    )

    /**
     * Affiche [emoji] dans [cell]. Pour un emoji teintable, TalkBack propose l'action
     * « Choisir la teinte de peau » (le glissement n'étant pas accessible).
     */
    fun bind(cell: TextView, emoji: String, host: EmojiHost) {
        cell.text = emoji
        cell.tag = emoji
        cell.contentDescription = emoji
        (cell.getTag(R.id.tone_action_id) as? Int)?.let { ViewCompat.removeAccessibilityAction(cell, it) }
        cell.setTag(R.id.tone_action_id, null)
        if (SkinTone.supports(emoji)) {
            val id = ViewCompat.addAccessibilityAction(cell, cell.context.getString(R.string.skin_tone_choose)) { v, _ ->
                host.showEmojiTones(v, emoji)
                true
            }
            cell.setTag(R.id.tone_action_id, id)
        }
    }

    /** Clic (TalkBack, double tape) : une seule frappe. */
    fun clickOnce(host: EmojiHost): View.OnClickListener = View.OnClickListener { v ->
        (v.tag as? String)?.let { host.commitEmoji(it, 1); host.onEmojiGestureEnd(it, 1) }
    }
}
