package app.emojet.keyboard.suggest

import app.emojet.keyboard.core.TextStyle
import java.text.Normalizer

/**
 * Ce qui entoure le curseur : mot en cours et mot précédent.
 * Les lettres stylées (𝗯𝗼𝗻) sont lues comme des lettres ordinaires.
 */
data class WordContext(
    /** Mot en cours de frappe, vide s'il n'y en a pas. */
    val word: String,
    /** Place occupée par ce mot dans le champ (unités UTF-16), pour le remplacer. */
    val length: Int,
    /** Mot précédent, [WordDictionary.SENTENCE_START], ou null si l'on ne peut rien en déduire. */
    val previous: String?,
) {
    companion object {
        /**
         * Analyse le texte placé avant le curseur. Renvoie null s'il n'y a rien à proposer :
         * adresse, identifiant, nombre (« @ma », « v2 », « exemple.c »).
         *
         * @param complete faux si [before] a pu être coupé avant le début du champ.
         */
        fun parse(before: CharSequence, complete: Boolean): WordContext? {
            val text = before.toString()
            val (word, start) = readWord(text, text.length)
            if (start == 0) return WordContext(word, text.length, if (complete) WordDictionary.SENTENCE_START else null)
            val glued = text.codePointBefore(start)
            if (Character.isLetterOrDigit(glued) || glued.toChar() in "@#_/\\&=" ||
                word.isNotEmpty() && glued == '.'.code
            ) return null

            var i = start
            var newLine = false
            while (i > 0 && text[i - 1].isWhitespace()) { i--; if (text[i] == '\n') newLine = true }
            val previous = when {
                newLine || i == 0 && complete -> WordDictionary.SENTENCE_START
                i == 0 -> null
                text[i - 1] in ".!?…" -> WordDictionary.SENTENCE_START
                i == start -> null                                   // « (mot » : ponctuation collée
                else -> readWord(text, i).first.ifEmpty { null }
            }
            return WordContext(word, text.length - start, previous)
        }

        /** Mot se terminant à [end], et position de son début. */
        private fun readWord(text: String, end: Int): Pair<String, Int> {
            val letters = ArrayList<String>()
            var marks = ""
            var i = end
            var start = end
            while (i > 0) {
                val code = text.codePointBefore(i)
                i -= Character.charCount(code)
                if (Character.getType(code) == Character.NON_SPACING_MARK.toInt()) {
                    if (code != UNDERLINE && code != STRIKE) marks = String(Character.toChars(code)) + marks
                    continue
                }
                val plain = TextStyle.plainLetter(code)?.toString()
                    ?: if (Character.isLetter(code)) String(Character.toChars(code)) else if (code < 0x3000 && code.toChar() in "'’-") code.toChar().toString() else break
                letters += if (marks.isEmpty()) plain else Normalizer.normalize(plain + marks, Normalizer.Form.NFC)
                marks = ""
                start = i
            }
            letters.reverse()
            // « 'bonjour » ou « -bonjour » : le guillemet ou le tiret ne fait pas partie du mot.
            var skipped = 0
            while (skipped < letters.size && letters[skipped] in SEPARATORS) {
                start++
                while (start < end && text[start].code.let { it == UNDERLINE || it == STRIKE }) start++
                skipped++
            }
            return letters.drop(skipped).joinToString("") to start
        }

        private const val UNDERLINE = 0x332
        private const val STRIKE = 0x336
        private val SEPARATORS = setOf("'", "’", "-")
    }
}
