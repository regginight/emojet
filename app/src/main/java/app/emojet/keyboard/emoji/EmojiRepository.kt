package app.emojet.keyboard.emoji

import android.content.Context
import android.graphics.Paint
import androidx.core.content.edit
import androidx.core.graphics.PaintCompat
import androidx.preference.PreferenceManager
import app.emojet.keyboard.core.RecentEmojiList

/**
 * Accès aux emojis :
 * - filtre ceux que la police de l'appareil ne peut pas afficher (évite les carrés « tofu » ☐) ;
 * - mémorise les emojis récents (stockés UNIQUEMENT sur l'appareil, jamais envoyés) ;
 * - applique la teinte de peau choisie ([skinTone]) ;
 * - recherche par mot-clé (français + anglais), hors ligne.
 */
class EmojiRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
    private val paint = Paint()
    private val supportCache = HashMap<String, Boolean>()
    private val categoryCache = HashMap<Pair<EmojiCategory, SkinTone>, List<String>>()

    private val recents: RecentEmojiList =
        RecentEmojiList.deserialize(prefs.getString(KEY_RECENTS, null))

    /** Vrai si l'appareil sait afficher [emoji] en un seul glyphe. */
    fun isSupported(emoji: String): Boolean =
        supportCache.getOrPut(emoji) { runCatching { PaintCompat.hasGlyph(paint, emoji) }.getOrDefault(true) }

    /**
     * Teinte de peau choisie (bouton ✋ du panneau emoji ou Paramètres). Relue à chaque accès :
     * un changement fait dans les Paramètres s'applique sans redémarrer le clavier.
     */
    var skinTone: SkinTone
        get() = SkinTone.fromName(prefs.getString(KEY_SKIN_TONE, null))
        set(value) = prefs.edit { putString(KEY_SKIN_TONE, value.name) }

    /**
     * [emoji] avec la teinte choisie. Si la police de l'appareil sait afficher l'emoji
     * de base mais pas sa variante teintée (vieux Android), on garde la base.
     */
    fun toned(emoji: String, tone: SkinTone = skinTone): String {
        val t = tone.apply(emoji)
        return if (t == emoji || isSupported(t) || !isSupported(emoji)) t else emoji
    }

    fun emojis(category: EmojiCategory): List<String> {
        if (category == EmojiCategory.RECENT) return recentEmojis()
        val tone = skinTone
        return categoryCache.getOrPut(category to tone) {
            supportedOrAll(EmojiData.emojis(category)).map { toned(it, tone) }
        }
    }

    fun recentEmojis(): List<String> = recents.asList()

    /** Emojis de la barre rapide : les récents, complétés par des favoris par défaut. */
    fun quickBarEmojis(max: Int = 24): List<String> =
        (recents.asList() + supportedOrAll(EmojiData.DEFAULT_FAVORITES).map { toned(it) }).distinct().take(max)

    /**
     * Filtre les emojis non affichables. Garde-fou : si la détection rejette TOUT
     * (police exotique, détection défaillante), on affiche la liste complète plutôt que rien.
     */
    private fun supportedOrAll(list: List<String>): List<String> =
        list.filter(::isSupported).ifEmpty { list }

    /** Index de recherche, chargé à la première recherche seulement (≈ 180 Ko de mots-clés). */
    private val searchIndex: EmojiSearchIndex by lazy {
        runCatching {
            appContext.assets.open(KEYWORDS_ASSET).bufferedReader(Charsets.UTF_8).useLines { lines ->
                EmojiSearchIndex.parse(lines, EmojiData.ALL)
            }
        }.getOrElse { EmojiSearchIndex.parse(emptySequence()) }
    }

    /** Emojis correspondant au mot-clé [query] (vide si la requête est vide). */
    fun search(query: String, limit: Int = EmojiSearchIndex.DEFAULT_LIMIT): List<String> {
        // L'index connaît les formes de base : les récents teintés y sont ramenés.
        val preferred = recents.asList().map(SkinTone::baseOf) + EmojiData.DEFAULT_FAVORITES
        val results = searchIndex.search(query, limit * 2, preferred)
        val tone = skinTone
        return supportedOrAll(results).take(limit).map { toned(it, tone) }
    }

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
        /** Doit correspondre à KeyboardSettings.KEY_SKIN_TONE et à preferences.xml. */
        const val KEY_SKIN_TONE = "skin_tone"
        const val KEYWORDS_ASSET = "emoji_keywords.tsv"

        /** Efface l'historique sans instancier tout le dépôt (écran Paramètres). */
        fun clearRecents(context: Context) {
            PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
                .edit { remove(KEY_RECENTS) }
        }
    }
}
