package app.emojet.keyboard.emoji

import java.text.Normalizer
import java.util.Locale

/**
 * Index de recherche d'emojis par mot-clé (français + anglais), construit à partir de
 * `assets/emoji_keywords.tsv` (généré depuis Unicode CLDR par scripts/generate_emoji_keywords.py).
 *
 * Règles de recherche :
 * - insensible à la casse et aux accents (« coeur » = « cœur » = « CŒUR ») ;
 * - chaque mot de la requête doit être le DÉBUT d'un mot du nom ou des mots-clés
 *   (« ri lar » trouve 😂 « visage riant aux larmes ») ;
 * - les résultats sont classés : correspondance exacte > nom > mot-clé ; à égalité,
 *   d'abord les emojis « préférés » (récents de l'utilisateur puis favoris populaires :
 *   « mdr » propose 😂 avant 😹), puis l'emoji au nom le plus court (le plus « central » :
 *   🐈 « chat » avant 😺 « chat qui sourit »), puis l'ordre du panneau emoji.
 *
 * Logique pure, sans dépendance Android : testée en JVM.
 */
class EmojiSearchIndex private constructor(private val entries: List<Entry>) {

    private class Entry(
        val emoji: String,
        val order: Int,
        /** Noms complets normalisés (« visage riant aux larmes », « face with tears of joy »). */
        val names: List<String>,
        /** Mots-clés complets normalisés (« pleurer de rire », « mdr »…). */
        val keywords: List<String>,
        val nameWords: Set<String>,
        val keywordWords: Set<String>,
    ) {
        /** Longueur du nom le plus court : plus il est court, plus l'emoji est générique. */
        val shortestName: Int = names.minOfOrNull { it.length } ?: Int.MAX_VALUE
    }

    val size: Int get() = entries.size

    fun contains(emoji: String): Boolean = entries.any { it.emoji == emoji }

    /**
     * Emojis correspondant à [query], du plus pertinent au moins pertinent.
     * Renvoie une liste vide pour une requête vide ou sans lettre/chiffre.
     *
     * @param preferred emojis à placer en tête à pertinence égale, du plus au moins préféré
     *   (typiquement : récents de l'utilisateur + favoris par défaut).
     */
    fun search(query: String, limit: Int = DEFAULT_LIMIT, preferred: List<String> = emptyList()): List<String> {
        val normalized = normalize(query)
        val tokens = normalized.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()

        val scored = ArrayList<Pair<Entry, Int>>()
        for (entry in entries) {
            var score = 0
            var allTokensMatch = true
            for (token in tokens) {
                val s = tokenScore(entry, token)
                if (s == 0) { allTokensMatch = false; break }
                score += s
            }
            if (!allTokensMatch) continue
            if (entry.names.any { it == normalized }) score += 150
            // « pouce » : 👍 « pouce vers le haut » vaut 👎 dont « pouce » est un mot-clé exact
            else if (entry.keywords.any { it == normalized } ||
                entry.names.any { it.startsWith("$normalized ") }) score += 100
            else if (entry.names.any { it.startsWith(normalized) }) score += 40
            else if (entry.keywords.any { it.startsWith(normalized) }) score += 20
            scored += entry to score
        }
        val rank = HashMap<String, Int>(preferred.size * 2)
        preferred.forEachIndexed { i, e -> rank.putIfAbsent(e, i) }
        return scored
            .sortedWith(
                compareByDescending<Pair<Entry, Int>> { it.second }
                    .thenBy { rank[it.first.emoji] ?: Int.MAX_VALUE }
                    .thenBy { it.first.shortestName }
                    .thenBy { it.first.order },
            )
            .take(limit)
            .map { it.first.emoji }
    }

    private fun tokenScore(e: Entry, token: String): Int = when {
        token in e.nameWords -> 10
        token in e.keywordWords -> 8
        e.nameWords.any { it.startsWith(token) } -> 4
        e.keywordWords.any { it.startsWith(token) } -> 2
        else -> 0
    }

    companion object {
        const val DEFAULT_LIMIT = 60
        /** Préfixe des commentaires (« # » + espace : « #️⃣ » reste une ligne de données). */
        private const val COMMENT = "# "
        private val MARKS = Regex("\\p{Mn}+")
        private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")

        /** Minuscules, sans accents, ligatures dépliées, ponctuation remplacée par des espaces. */
        fun normalize(text: String): String {
            val lower = text.lowercase(Locale.ROOT)
                .replace("œ", "oe").replace("æ", "ae").replace("ß", "ss")
            val noAccents = MARKS.replace(Normalizer.normalize(lower, Normalizer.Form.NFD), "")
            return NON_WORD.replace(noAccents, " ").trim()
        }

        /**
         * Construit l'index depuis les lignes du fichier TSV
         * (`emoji \t nom_fr \t mots_fr \t nom_en \t mots_en`, lignes « # … » de commentaire ignorées).
         * Seuls les emojis listés dans [allowed] sont indexés, dans cet ordre (s'il est fourni).
         */
        fun parse(lines: Sequence<String>, allowed: List<String>? = null): EmojiSearchIndex {
            val byEmoji = HashMap<String, List<String>>()
            lines.filter { it.isNotBlank() && it != "#" && !it.startsWith(COMMENT) }.forEach { line ->
                val cols = line.split('\t')
                if (cols.isNotEmpty() && cols[0].isNotEmpty()) byEmoji[cols[0]] = cols
            }
            val order = allowed ?: byEmoji.keys.toList()
            val entries = order.mapIndexedNotNull { i, emoji ->
                val cols = byEmoji[emoji] ?: return@mapIndexedNotNull null
                val names = listOf(1, 3).mapNotNull { cols.getOrNull(it) }.map(::normalize).filter { it.isNotEmpty() }
                val keywords = listOf(2, 4).mapNotNull { cols.getOrNull(it) }
                    .flatMap { it.split('|') }.map(::normalize).filter { it.isNotEmpty() }.distinct()
                Entry(
                    emoji = emoji,
                    order = i,
                    names = names,
                    keywords = keywords,
                    nameWords = names.flatMap { it.split(' ') }.filter { it.isNotEmpty() }.toSet(),
                    keywordWords = keywords.flatMap { it.split(' ') }.filter { it.isNotEmpty() }.toSet(),
                )
            }
            return EmojiSearchIndex(entries)
        }
    }
}
