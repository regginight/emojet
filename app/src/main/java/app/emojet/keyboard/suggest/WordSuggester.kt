package app.emojet.keyboard.suggest

import kotlin.math.abs
import kotlin.math.min

/**
 * Propose la fin du mot en cours, une orthographe corrigée, ou le mot suivant.
 *
 * - « bonj » → bonjour ; « etait » → était ; « jai » → j'ai ; « l'ord » → l'ordinateur ;
 * - « bonjuor » → bonjour (1 faute, 2 à partir de 6 lettres), si la suite tapée ne mène à rien de courant ;
 * - rien de tapé après « joyeux » → anniversaire, Noël…
 *
 * Tout est calculé sur l'appareil, sans rien enregistrer. Logique pure, testée en JVM.
 */
class WordSuggester(
    private val dictionary: WordDictionary,
    /** Mots ajoutés par l'utilisateur lui-même. */
    private val personal: Collection<String> = emptyList(),
) {
    class Result(
        /** De la meilleure à la moins bonne. */
        val words: List<String>,
        /** Le mot tapé est inconnu et rien de sûr ne le complète : on peut proposer de l'ajouter. */
        val unknown: Boolean,
    )

    fun suggest(typed: String, previous: String?, limit: Int = 3): Result {
        val plain = typed.replace('’', '\'')
        val expected = previous?.let(dictionary::wordsAfter).orEmpty()
        val scores = HashMap<String, Int>()

        addCompletions(plain, "", expected, scores)
        elision(plain)?.let { addCompletions(plain.substring(it.length), it.lowercase(), expected, scores) }

        val known = isKnown(plain)
        val completed = scores.size
        val sure = completed > 0 && scores.values.max() >= WEAK_COMPLETION
        if (!known && (completed < limit || !sure)) {
            val prefix = elision(plain).orEmpty()
            addCorrections(plain.substring(prefix.length), prefix.lowercase(), scores)
        }
        val words = scores.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.length }.thenBy { it.key })
            .map { matchCase(it.key, plain) }
            .filter { it != plain }
            .distinct()
            .take(limit)
        return Result(words, unknown = !known && !sure && plain.length >= 2)
    }

    /**
     * Correction assez sûre pour être appliquée d'office quand [typed] est terminé, ou null.
     *
     * Volontairement prudent : une correction à tort agace plus qu'une faute laissée. Ne sont touchés ni les
     * mots connus, ni les sigles, ni les mots à majuscule en milieu de phrase (des noms, sauf accent oublié),
     * ni ceux qui ont plusieurs corrections plausibles.
     */
    fun correction(typed: String, previous: String?): String? {
        val plain = typed.replace('’', '\'')
        if (plain.trimEnd('\'', '-') != plain) return null
        // « i », « i'm » → « I », « I'm »
        val key = WordDictionary.fold(plain)
        if (plain.startsWith('i')) sameLetters(key).firstOrNull { it.first == "I" || it.first.startsWith("I'") }
            ?.let { if (it.first.equals(plain, ignoreCase = true)) return it.first }
        if (plain.length < 2 || isKnown(plain)) return null
        val capitals = plain.count(Char::isUpperCase)
        if (capitals > 1 || capitals == 1 && !plain[0].isUpperCase()) return null

        val prefix = elision(plain).orEmpty()
        val tail = WordDictionary.fold(plain.substring(prefix.length))
        // Seuls manquent un accent, une apostrophe ou un trait d'union : « etait », « jai ».
        val accents = sameLetters(key) + if (prefix.isEmpty()) emptyList() else sameLetters(tail).map { prefix.lowercase() + it.first to it.second }
        accents.maxByOrNull { it.second }?.takeIf { it.second >= MIN_ACCENT_FREQUENCY }?.let { return matchCase(it.first, plain) }

        if (tail.length < 5 || capitals == 1 && previous != WordDictionary.SENTENCE_START) return null
        if (startsCommonWord(tail)) return null   // « anniv » : mot abrégé plutôt que faute
        val typedAccents = plain.lowercase().filter { it.code > 0x7F }
        val allowed = if (tail.length >= 8) 2 else 1
        val expected = previous?.let(dictionary::wordsAfter).orEmpty()
        val mask = WordDictionary.letterMask(tail)
        val distance = EditDistance(tail)
        var best = -1
        var bestScore = Int.MIN_VALUE
        var second = Int.MIN_VALUE
        for (i in 0 until dictionary.size) {
            val wordKey = dictionary.keys[i]
            if (abs(wordKey.length - tail.length) > allowed || dictionary.isSensitive(i)) continue
            if (Integer.bitCount(mask xor dictionary.letterMasks[i]) > 2 * allowed) continue
            if (prefix.isNotEmpty() && !startsWithVowel(wordKey)) continue
            // Première lettre différente : seulement si elle est inversée (« jsuis » ne devient pas « suis »).
            if (wordKey[0] != tail[0] && (wordKey[0] != tail[1] || wordKey.getOrNull(1) != tail[0])) continue
            distance.compute(wordKey, allowed)
            if (distance.whole > allowed) continue
            var score = dictionary.frequency(i) - TYPO_PENALTY * distance.whole
            if (prefix + dictionary.words[i] in expected) score += EXPECTED_BONUS / 2
            // « demadé » : « demandé », pas « demande ».
            if (typedAccents.any { it !in dictionary.words[i].lowercase() }) score -= 60
            if (score > bestScore) {
                if (best >= 0 && !sameWord(best, i)) second = bestScore
                bestScore = score
                best = i
            } else if (score > second && !sameWord(best, i)) {
                second = score
            }
        }
        if (best < 0 || bestScore < MIN_CORRECTION_SCORE || second != Int.MIN_VALUE && bestScore - second < MIN_CORRECTION_LEAD) return null
        return matchCase(prefix.lowercase() + dictionary.words[best], plain)
    }

    /** « Paris » / « paris » ou « cœur » / « coeur » : pas de vrais concurrents, contrairement à « oublie » / « oublié ». */
    private fun sameWord(a: Int, b: Int): Boolean {
        fun plain(i: Int) = dictionary.words[i].lowercase().replace("œ", "oe").replace("æ", "ae")
        return dictionary.keys[a] == dictionary.keys[b] && plain(a) == plain(b)
    }

    private fun startsCommonWord(key: String): Boolean {
        var i = dictionary.lowerBound(key)
        while (i < dictionary.size && dictionary.keys[i].startsWith(key)) {
            if (dictionary.frequency(i) >= WEAK_COMPLETION) return true
            i++
        }
        return false
    }

    /** Mots de même clé que [key], avec leur fréquence. */
    private fun sameLetters(key: String): List<Pair<String, Int>> {
        val found = ArrayList<Pair<String, Int>>()
        var i = dictionary.lowerBound(key)
        while (i < dictionary.size && dictionary.keys[i] == key) {
            if (!dictionary.isSensitive(i)) found += dictionary.words[i] to dictionary.frequency(i)
            i++
        }
        return found
    }

    /** Mots probables après [previous], quand rien n'est encore tapé. */
    fun predict(previous: String, limit: Int = 3): List<String> = dictionary.wordsAfter(previous).take(limit)

    fun isKnown(word: String): Boolean {
        val plain = word.replace('’', '\'')
        if (dictionary.contains(plain) || personal.any { it.equals(plain, ignoreCase = true) }) return true
        val prefix = elision(plain) ?: return false
        return prefix.length < plain.length && dictionary.contains(plain.substring(prefix.length))
    }

    private fun addCompletions(typed: String, prefix: String, expected: List<String>, scores: HashMap<String, Int>) {
        val key = WordDictionary.fold(typed)
        if (key.isEmpty()) return
        val lower = typed.lowercase()
        val accented = lower.any { it.code > 0x7F }
        val apostrophe = lower.indexOf('\'')

        fun score(word: String, wordKey: String, frequency: Int): Int? {
            if (apostrophe >= 0 && word.getOrNull(apostrophe) != '\'') return null   // « j' » ne propose pas « je »
            if (prefix.isNotEmpty() && !startsWithVowel(wordKey)) return null       // « l'table » n'existe pas
            var score = frequency - min(MAX_LENGTH_PENALTY, 2 * (wordKey.length - key.length))
            if (wordKey == key) score += SAME_LETTERS_BONUS                          // « etait » → « était »
            if (accented) score += if (word.lowercase().startsWith(lower)) 30 else -60
            val rank = expected.indexOf(prefix + word)
            if (rank >= 0) score += EXPECTED_BONUS - 5 * rank
            return score
        }

        var i = dictionary.lowerBound(key)
        while (i < dictionary.size && dictionary.keys[i].startsWith(key)) {
            val wordKey = dictionary.keys[i]
            if (!dictionary.isSensitive(i) || wordKey.length - key.length <= 2) {
                score(dictionary.words[i], wordKey, dictionary.frequency(i))?.let { put(scores, prefix + dictionary.words[i], it) }
            }
            i++
        }
        for (word in personal) {
            val wordKey = WordDictionary.fold(word)
            if (wordKey.startsWith(key)) score(word, wordKey, PERSONAL_FREQUENCY)?.let { put(scores, prefix + word, it) }
        }
    }

    private fun addCorrections(typed: String, prefix: String, scores: HashMap<String, Int>) {
        val key = WordDictionary.fold(typed)
        if (key.length < 3) return
        val allowed = if (key.length >= 6) 2 else 1
        val mask = WordDictionary.letterMask(key)
        val distance = EditDistance(key)
        for (i in 0 until dictionary.size) {
            val wordKey = dictionary.keys[i]
            val length = wordKey.length
            if (length < key.length - allowed || dictionary.isSensitive(i)) continue
            val wordMask = dictionary.letterMasks[i]
            // Mot entier (« vonjour ») ou début de mot (« ordinatzu… »), dont on exige alors la bonne initiale.
            val whole = abs(length - key.length) <= allowed && Integer.bitCount(mask xor wordMask) <= 2 * allowed
            val beginning = wordKey[0] == key[0] && Integer.bitCount(mask and wordMask.inv()) <= allowed
            if (!whole && !beginning) continue
            if (prefix.isNotEmpty() && !startsWithVowel(wordKey)) continue
            distance.compute(wordKey, allowed)
            var score = Int.MIN_VALUE
            if (whole && distance.whole <= allowed) score = dictionary.frequency(i) - TYPO_PENALTY * distance.whole
            if (beginning && distance.beginning <= allowed) {
                score = maxOf(score, dictionary.frequency(i) - TYPO_PENALTY * distance.beginning - UNFINISHED_TYPO_PENALTY)
            }
            if (score == Int.MIN_VALUE) continue
            if (wordKey[0] != key[0]) score -= 25   // on se trompe rarement sur la première lettre
            put(scores, prefix + dictionary.words[i], score)
        }
    }

    private fun put(scores: HashMap<String, Int>, word: String, score: Int) {
        if (score > (scores[word] ?: Int.MIN_VALUE)) scores[word] = score
    }

    /** Distance d'édition (ajout, oubli, remplacement, inversion de deux lettres voisines). */
    private class EditDistance(private val typed: String) {
        var whole = 0          // entre ce qui est tapé et le mot entier
            private set
        var beginning = 0      // entre ce qui est tapé et le meilleur début du mot
            private set
        private var rows = Array(typed.length + 1) { IntArray(MAX_WORD) }

        fun compute(word: String, allowed: Int) {
            // Au-delà, le mot n'est plus comparé que par son début.
            val n = min(word.length, typed.length + allowed)
            if (n >= MAX_WORD) { whole = Int.MAX_VALUE; beginning = Int.MAX_VALUE; return }
            for (j in 0..n) rows[0][j] = j
            for (i in 1..typed.length) {
                val row = rows[i]
                row[0] = i
                var best = i
                for (j in 1..n) {
                    val same = typed[i - 1] == word[j - 1]
                    var d = min(rows[i - 1][j - 1] + if (same) 0 else 1, min(rows[i - 1][j], row[j - 1]) + 1)
                    if (i > 1 && j > 1 && typed[i - 1] == word[j - 2] && typed[i - 2] == word[j - 1]) {
                        d = min(d, rows[i - 2][j - 2] + 1)
                    }
                    row[j] = d
                    if (d < best) best = d
                }
                // Une inversion peut encore repartir de la ligne précédente : marge d'une unité.
                if (best > allowed + 1) { whole = Int.MAX_VALUE; beginning = Int.MAX_VALUE; return }
            }
            val last = rows[typed.length]
            whole = if (n == word.length) last[n] else Int.MAX_VALUE
            beginning = (0..n).minOf { last[it] }
        }
    }

    companion object {
        private const val SAME_LETTERS_BONUS = 60
        private const val EXPECTED_BONUS = 80
        private const val MAX_LENGTH_PENALTY = 20
        private const val PERSONAL_FREQUENCY = 190
        private const val WEAK_COMPLETION = 100
        private const val TYPO_PENALTY = 55
        private const val UNFINISHED_TYPO_PENALTY = 25
        private const val MIN_ACCENT_FREQUENCY = 90
        private const val MIN_CORRECTION_SCORE = 60
        private const val MIN_CORRECTION_LEAD = 30
        private const val MAX_WORD = 64

        private val ELISION = Regex("^(?:[ldjmtsnc]|qu|jusqu|lorsqu|puisqu|quoiqu)'", RegexOption.IGNORE_CASE)

        /** « l' » dans « l'ordi », ou null. */
        internal fun elision(word: String): String? = ELISION.find(word)?.value

        private fun startsWithVowel(key: String) = key.isNotEmpty() && key[0] in "aeiouyh"

        /** Reprend les majuscules de ce qui est tapé : « Bonj » → « Bonjour », « BONJ » → « BONJOUR ». */
        internal fun matchCase(word: String, typed: String): String {
            val letters = typed.filter(Char::isLetter)
            return when {
                letters.length >= 2 && letters.all(Char::isUpperCase) -> word.uppercase()
                letters.firstOrNull()?.isUpperCase() == true -> capitalize(word)
                else -> word
            }
        }

        fun capitalize(word: String): String = word.replaceFirstChar { it.uppercase() }
    }
}
