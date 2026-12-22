package app.emojet.keyboard.emoji

import android.view.View
import android.widget.TextView
import androidx.core.view.ViewCompat
import app.emojet.keyboard.R
import app.emojet.keyboard.custom.CustomEmojiStore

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
                emojiOf(view)?.let { host.commitEmoji(it, count) }
            }

            override fun onRepeatStart(view: View) {
                emojiOf(view)?.let { host.onEmojiRepeatStart(it) }
            }

            override fun onLimitReached(view: View, count: Int) {
                emojiOf(view)?.let { host.onEmojiLimitReached(it, count) }
            }

            override fun onGestureEnd(view: View, total: Int, wasRepeating: Boolean) {
                emojiOf(view)?.let { host.onEmojiGestureEnd(it, total) }
                if (total > 0 && view.tag == CustomEmojiStore.CREATE_TOKEN) host.openEmojiCreator()
            }

            /** Emoji à écrire (la case « ＋ » n'en est pas un). */
            private fun emojiOf(view: View) = (view.tag as? String)?.takeIf { it != CustomEmojiStore.CREATE_TOKEN }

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
        val context = cell.context
        val customId = CustomEmojiStore.idOf(emoji)
        cell.tag = emoji
        when {
            emoji == CustomEmojiStore.CREATE_TOKEN -> {
                cell.text = "＋"
                cell.setTextColor(host.theme.accent)
                cell.contentDescription = context.getString(R.string.create_emoji)
            }
            customId != null -> {
                cell.text = host.repository.customEmojis.asText(customId, (cell.textSize * CUSTOM_RATIO).toInt())
                cell.contentDescription = context.getString(R.string.custom_emoji_description)
            }
            else -> {
                cell.text = emoji
                cell.contentDescription = emoji
            }
        }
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
        val emoji = v.tag as? String ?: return@OnClickListener
        if (emoji == CustomEmojiStore.CREATE_TOKEN) {
            host.openEmojiCreator()
        } else {
            host.commitEmoji(emoji, 1)
            host.onEmojiGestureEnd(emoji, 1)
        }
    }

    /** Un glyphe d'emoji est un peu plus large que la taille de texte : même rendu pour nos images. */
    private const val CUSTOM_RATIO = 1.15f
}
