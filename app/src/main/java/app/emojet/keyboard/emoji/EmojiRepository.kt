package app.emojet.keyboard.emoji

import android.content.Context
import android.graphics.Paint
import androidx.core.content.edit
import androidx.core.graphics.PaintCompat
import androidx.preference.PreferenceManager
import app.emojet.keyboard.core.RecentEmojiList
import app.emojet.keyboard.custom.CustomEmojiStore

/**
 * Accès aux emojis :
 * - filtre ceux que la police de l'appareil ne peut pas afficher (évite les carrés « tofu » ☐) ;
 * - mémorise les emojis récents (stockés UNIQUEMENT sur l'appareil, jamais envoyés) ;
 * - applique la teinte de peau : celle choisie pour CET emoji (glisser vers le haut),
 *   sinon la teinte globale ([skinTone]) ;
 * - recherche par mot-clé, dans la langue du clavier et en anglais, hors ligne.
 */
class EmojiRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
    private val paint = Paint()
    private val supportCache = HashMap<String, Boolean>()
    private val categoryCache = HashMap<Triple<EmojiCategory, SkinTone, String>, List<String>>()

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

    /** Teintes choisies emoji par emoji (forme de base → teinte), relues si elles changent. */
    private var emojiTonesRaw: String? = null
    private var emojiTonesCache: Map<String, SkinTone> = emptyMap()

    fun emojiTones(): Map<String, SkinTone> {
        val raw = prefs.getString(KEY_EMOJI_TONES, null)
        if (raw != emojiTonesRaw) {
            emojiTonesRaw = raw
            emojiTonesCache = EmojiToneMemory.parse(raw)
        }
        return emojiTonesCache
    }

    /** Teinte effective de [emoji] : la sienne si elle a été choisie, sinon [global]. */
    fun toneFor(emoji: String, global: SkinTone = skinTone): SkinTone =
        emojiTones()[SkinTone.baseOf(emoji)] ?: global

    /** Mémorise la teinte de CET emoji (choisie en glissant vers le haut). */
    fun setEmojiTone(emoji: String, tone: SkinTone) {
        if (!SkinTone.supports(emoji)) return
        val updated = emojiTones() + (SkinTone.baseOf(emoji) to tone)
        prefs.edit { putString(KEY_EMOJI_TONES, EmojiToneMemory.serialize(updated)) }
    }

    /** Teinte globale pour TOUS les emojis : les choix faits emoji par emoji sont oubliés. */
    fun setGlobalSkinTone(tone: SkinTone) {
        prefs.edit {
            putString(KEY_SKIN_TONE, tone.name)
            remove(KEY_EMOJI_TONES)
        }
    }

    /**
     * [emoji] avec sa teinte (la sienne, sinon [global]). Si la police de l'appareil sait
     * afficher l'emoji de base mais pas sa variante teintée (vieux Android), on garde la base.
     */
    fun toned(emoji: String, global: SkinTone = skinTone): String {
        val t = toneFor(emoji, global).apply(emoji)
        return if (t == emoji || isSupported(t) || !isSupported(emoji)) t else emoji
    }

    fun emojis(category: EmojiCategory): List<String> {
        if (category == EmojiCategory.RECENT) return recentEmojis()
        if (category == EmojiCategory.CUSTOM) return listOf(CustomEmojiStore.CREATE_TOKEN) + customEmojis.tokens()
        val tone = skinTone
        emojiTones()
        return categoryCache.getOrPut(Triple(category, tone, emojiTonesRaw.orEmpty())) {
            if (categoryCache.size > 40) categoryCache.clear()
            supportedOrAll(EmojiData.emojis(category)).map { toned(it, tone) }
        }
    }

    /** Emojis créés par l'utilisateur. */
    val customEmojis = CustomEmojiStore(context)

    /** Les plus récents d'abord ; un emoji créé puis supprimé n'y figure plus. */
    fun recentEmojis(): List<String> =
        recents.asList().filter { e -> CustomEmojiStore.idOf(e)?.let(customEmojis::exists) ?: true }

    /** Emojis de la barre rapide : les récents, complétés par des favoris par défaut. */
    fun quickBarEmojis(max: Int = 24): List<String> =
        (recentEmojis() + supportedOrAll(EmojiData.DEFAULT_FAVORITES).map { toned(it) }).distinct().take(max)

    /**
     * Filtre les emojis non affichables. Garde-fou : si la détection rejette TOUT
     * (police exotique, détection défaillante), on affiche la liste complète plutôt que rien.
     */
    private fun supportedOrAll(list: List<String>): List<String> =
        list.filter(::isSupported).ifEmpty { list }

    /** Index de recherche, chargé à la première recherche seulement (≈ 180 Ko de mots-clés). */
    private val searchIndex: EmojiSearchIndex
        get() = loadedIndex ?: loadIndex().also { loadedIndex = it }
    private var loadedIndex: EmojiSearchIndex? = null

    /** Langue des mots-clés : une langue sans fichier propre utilise le français et l'anglais. */
    var language: String = "fr"
        set(value) {
            if (value in LOCAL_KEYWORDS || field in LOCAL_KEYWORDS) if (value != field) loadedIndex = null
            field = value
        }

    private fun loadIndex(): EmojiSearchIndex = runCatching {
        fun <T> read(asset: String, block: (Sequence<String>) -> T): T =
            appContext.assets.open(asset).bufferedReader(Charsets.UTF_8).useLines(block)
        read(KEYWORDS_ASSET) { lines ->
            if (language !in LOCAL_KEYWORDS) EmojiSearchIndex.parse(lines, EmojiData.ALL)
            else read("emoji_keywords_$language.tsv") { EmojiSearchIndex.parse(lines, EmojiData.ALL, it) }
        }
    }.getOrElse { EmojiSearchIndex.parse(emptySequence()) }

    /** Emojis correspondant au mot-clé [query] (vide si la requête est vide). */
    fun search(query: String, limit: Int = EmojiSearchIndex.DEFAULT_LIMIT): List<String> {
        // L'index connaît les formes de base : les récents teintés y sont ramenés.
        val preferred = recents.asList().map(SkinTone::baseOf) + EmojiData.DEFAULT_FAVORITES
        val results = searchIndex.search(query, limit * 2, preferred)
        val tone = skinTone
        return supportedOrAll(results).take(limit).map { toned(it, tone) }
    }

    /** Emoji à proposer pour le mot [word], avec sa teinte, ou null. */
    fun emojiFor(word: String): String? =
        searchIndex.illustrating(word, recents.asList().map(SkinTone::baseOf) + EmojiData.DEFAULT_FAVORITES)
            ?.takeIf(::isSupported)?.let { toned(it) }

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
        private val LOCAL_KEYWORDS = setOf("de", "es", "it", "pt", "nl")
        const val KEY_RECENTS = "recent_emojis"
        /** Doit correspondre à KeyboardSettings.KEY_SKIN_TONE et à preferences.xml. */
        const val KEY_SKIN_TONE = "skin_tone"
        const val KEY_EMOJI_TONES = "emoji_skin_tones"

        /** Oublie les teintes choisies emoji par emoji (écran Paramètres). */
        fun clearEmojiTones(context: Context) {
            PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
                .edit { remove(KEY_EMOJI_TONES) }
        }
        const val KEYWORDS_ASSET = "emoji_keywords.tsv"

        /** Efface l'historique sans instancier tout le dépôt (écran Paramètres). */
        fun clearRecents(context: Context) {
            PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
                .edit { remove(KEY_RECENTS) }
        }
    }
}
