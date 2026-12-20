package app.emojirafale.keyboard.core

/**
 * Liste des emojis récemment utilisés (le plus récent en premier, sans doublon).
 * Logique pure, persistée par `RecentEmojiStore`.
 */
class RecentEmojiList(initial: List<String> = emptyList(), val capacity: Int = DEFAULT_CAPACITY) {

    private val items = ArrayList<String>(capacity)

    init {
        require(capacity > 0)
        initial.asSequence().filter { it.isNotBlank() }.distinct().take(capacity).forEach { items += it }
    }

    val size: Int get() = items.size

    fun asList(): List<String> = items.toList()

    /** Place [emoji] en tête de liste. Renvoie vrai si l'ordre a changé. */
    fun use(emoji: String): Boolean {
        if (emoji.isBlank()) return false
        if (items.firstOrNull() == emoji) return false
        items.remove(emoji)
        items.add(0, emoji)
        while (items.size > capacity) items.removeAt(items.lastIndex)
        return true
    }

    fun clear() = items.clear()

    /** Sérialisation compacte pour SharedPreferences. */
    fun serialize(): String = items.joinToString(SEPARATOR)

    companion object {
        const val DEFAULT_CAPACITY = 40
        /** Séparateur ASCII « Unit Separator » : ne peut pas apparaître dans un emoji. */
        const val SEPARATOR = "\u001F"

        fun deserialize(raw: String?, capacity: Int = DEFAULT_CAPACITY): RecentEmojiList =
            RecentEmojiList(raw?.split(SEPARATOR).orEmpty(), capacity)
    }
}
