package app.emojirafale.keyboard.emoji

import android.content.Context
import android.graphics.Paint
import androidx.core.content.edit
import androidx.core.graphics.PaintCompat
import androidx.preference.PreferenceManager
import app.emojirafale.keyboard.core.RecentEmojiList

/**
 * Accès aux emojis :
 * - filtre ceux que la police de l'appareil ne peut pas afficher (évite les carrés « tofu » ☐) ;
 * - mémorise les emojis récents (stockés UNIQUEMENT sur l'appareil, jamais envoyés).
 */
class EmojiRepository(context: Context) {

    private val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
    private val paint = Paint()
    private val supportCache = HashMap<String, Boolean>()
    private val categoryCache = HashMap<EmojiCategory, List<String>>()

    private val recents: RecentEmojiList =
        RecentEmojiList.deserialize(prefs.getString(KEY_RECENTS, null))

    /** Vrai si l'appareil sait afficher [emoji] en un seul glyphe. */
    fun isSupported(emoji: String): Boolean =
        supportCache.getOrPut(emoji) { runCatching { PaintCompat.hasGlyph(paint, emoji) }.getOrDefault(true) }

    fun emojis(category: EmojiCategory): List<String> =
        if (category == EmojiCategory.RECENT) recentEmojis()
        else categoryCache.getOrPut(category) { supportedOrAll(EmojiData.emojis(category)) }

    fun recentEmojis(): List<String> = recents.asList()

    /** Emojis de la barre rapide : les récents, complétés par des favoris par défaut. */
    fun quickBarEmojis(max: Int = 24): List<String> =
        (recents.asList() + supportedOrAll(EmojiData.DEFAULT_FAVORITES)).distinct().take(max)

    /**
     * Filtre les emojis non affichables. Garde-fou : si la détection rejette TOUT
     * (police exotique, détection défaillante), on affiche la liste complète plutôt que rien.
     */
    private fun supportedOrAll(list: List<String>): List<String> =
        list.filter(::isSupported).ifEmpty { list }

    /** Enregistre l'utilisation d'un emoji. Renvoie vrai si la liste a changé. */
    fun recordUse(emoji: String): Boolean {
        val changed = recents.use(emoji)
        if (changed) prefs.edit { putString(KEY_RECENTS, recents.serialize()) }
        return changed
    }

    fun clearRecents() {
        recents.clear()
        prefs.edit { remove(KEY_RECENTS) }
    }

    companion object {
        const val KEY_RECENTS = "recent_emojis"

        /** Efface l'historique sans instancier tout le dépôt (écran Paramètres). */
        fun clearRecents(context: Context) {
            PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
                .edit { remove(KEY_RECENTS) }
        }
    }
}
