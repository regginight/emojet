package app.emojet.keyboard.suggest

import java.io.BufferedReader
import java.text.Normalizer

/**
 * Dictionnaire d'une langue, chargé depuis `assets/words_xx.tsv` et `assets/next_xx.tsv`
 * (générés par scripts/generate_word_suggestions.py).
 *
 * Les mots sont triés par « clé » ([fold]) : minuscules, sans accent, apostrophe ni trait d'union.
 * Tous les mots commençant par un préfixe sont donc voisins : une recherche dichotomique suffit.
 */
class WordDictionary private constructor(
    internal val words: Array<String>,
    internal val keys: Array<String>,
    private val frequencies: ByteArray,
    private val sensitive: BooleanArray,
    /** Lettres présentes dans chaque clé (un bit par lettre) : écarte vite les mots trop différents. */
    internal val letterMasks: IntArray,
    private val next: Map<String, String>,
) {
    val size: Int get() = words.size

    /** Fréquence d'usage, de 1 (rare) à 255 (très courant). */
    internal fun frequency(index: Int): Int = frequencies[index].toInt() and 0xFF

    /** Mot potentiellement choquant : proposé seulement quand il est presque entièrement tapé. */
    internal fun isSensitive(index: Int): Boolean = sensitive[index]

    /** Position du premier mot dont la clé est ≥ [key]. */
    internal fun lowerBound(key: String): Int {
        var low = 0
        var high = keys.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (keys[mid] < key) low = mid + 1 else high = mid
        }
        return low
    }

    /** Vrai si [word] s'écrit ainsi (sans tenir compte des majuscules). */
    fun contains(word: String): Boolean {
        val key = fold(word)
        var i = lowerBound(key)
        while (i < keys.size && keys[i] == key) {
            if (words[i].equals(word, ignoreCase = true)) return true
            i++
        }
        return false
    }

    /** Mots qui suivent le plus souvent [word] ([SENTENCE_START] pour un début de phrase). */
    fun wordsAfter(word: String): List<String> = next[word.lowercase()]?.split(' ').orEmpty()

    companion object {
        const val SENTENCE_START = "^"

        fun read(words: BufferedReader, next: BufferedReader): WordDictionary {
            val list = ArrayList<String>(CAPACITY)
            val keys = ArrayList<String>(CAPACITY)
            val frequencies = ArrayList<Byte>(CAPACITY)
            val sensitive = ArrayList<Boolean>(CAPACITY)
            words.forEachLine { line ->
                val tab = line.indexOf('\t')
                if (tab <= 0) return@forEachLine
                val end = line.indexOf('\t', tab + 1)
                val word = line.substring(0, tab)
                val key = fold(word)
                list += word
                keys += if (key == word) word else key   // même objet : moitié moins de mémoire
                frequencies += line.substring(tab + 1, if (end < 0) line.length else end).toInt().toByte()
                sensitive += end >= 0
            }
            val following = HashMap<String, String>(NEXT_CAPACITY)
            next.forEachLine { line ->
                val tab = line.indexOf('\t')
                if (tab > 0) following[line.substring(0, tab)] = line.substring(tab + 1)
            }
            return WordDictionary(
                list.toTypedArray(), keys.toTypedArray(), frequencies.toByteArray(), sensitive.toBooleanArray(),
                IntArray(keys.size) { letterMask(keys[it]) }, following,
            )
        }

        /** Clé de recherche de [word] : « Aujourd'hui » → « aujourdhui », « Cœur » → « coeur ». */
        fun fold(word: String): String {
            if (word.all { it in 'a'..'z' }) return word
            val out = StringBuilder(word.length + 1)
            for (c in word.lowercase()) when {
                c in 'a'..'z' -> out.append(c)
                c == '\'' || c == '’' || c == '-' -> Unit
                c == 'œ' -> out.append("oe")
                c == 'æ' -> out.append("ae")
                c == 'ß' -> out.append("ss")
                c.code < 0x80 -> out.append(c)
                else -> Normalizer.normalize(c.toString(), Normalizer.Form.NFD).forEach {
                    if (Character.getType(it) != Character.NON_SPACING_MARK.toInt()) out.append(it)
                }
            }
            return out.toString()
        }

        internal fun letterMask(key: String): Int {
            var mask = 0
            for (c in key) mask = mask or (1 shl if (c in 'a'..'z') c - 'a' else 26)
            return mask
        }

        private const val CAPACITY = 80_000
        private const val NEXT_CAPACITY = 24_000
    }
}
