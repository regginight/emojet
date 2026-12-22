package app.emojet.keyboard.core

import java.text.BreakIterator

/**
 * Outils de manipulation de texte indépendants d'Android.
 */
object TextEditing {

    /**
     * Longueur (en unités UTF-16, comme attendu par `InputConnection.deleteSurroundingText`)
     * du dernier « caractère visible » (graphème) de [text].
     *
     * Indispensable pour un clavier emoji : un seul emoji peut occuper de 1 à plus de
     * 10 unités UTF-16. Exemples :
     * - `"a"` → 1
     * - `"😀"` → 2 (paire de substitution)
     * - `"👍🏽"` → 4 (emoji + modificateur de teinte)
     * - `"🇫🇷"` → 4 (deux indicateurs régionaux)
     * - `"👨‍👩‍👧"` → 8 (séquence ZWJ)
     *
     * Sans cela, la touche « effacer » laisserait des moitiés d'emoji illisibles (�).
     */
    fun lastGraphemeLength(text: CharSequence): Int {
        if (text.isEmpty()) return 0
        val s = text.toString()
        val it = BreakIterator.getCharacterInstance()
        it.setText(s)
        val end = it.last()
        val start = it.previous()
        val len = if (start == BreakIterator.DONE) end else end - start
        // Garde-fou : ne jamais renvoyer 0 pour un texte non vide, ni couper une paire de substitution.
        return when {
            len > 0 -> len
            s.length >= 2 && Character.isLowSurrogate(s[s.length - 1]) &&
                Character.isHighSurrogate(s[s.length - 2]) -> 2
            else -> 1
        }
    }

    /** Longueur du premier « caractère visible » de [text] (déplacement du curseur vers la droite). */
    fun firstGraphemeLength(text: CharSequence): Int {
        if (text.isEmpty()) return 0
        val it = BreakIterator.getCharacterInstance()
        it.setText(text.toString())
        return it.next().takeIf { end -> end > 0 } ?: 1
    }

    /**
     * Longueur à effacer pour retirer le dernier « mot » de [text], espaces qui le suivent comprises.
     * Une rafale d'emojis compte pour un seul mot : elle part d'un coup.
     */
    fun lastWordLength(text: CharSequence): Int {
        var i = text.length
        while (i > 0 && text[i - 1].isWhitespace()) i--
        if (i == 0) return text.length
        val word = isWordCode(Character.codePointBefore(text, i))
        while (i > 0) {
            val code = Character.codePointBefore(text, i)
            if (Character.isWhitespace(code) || isWordCode(code) != word) break
            i -= Character.charCount(code)
        }
        return text.length - i
    }

    private fun isWordCode(code: Int) = Character.isLetterOrDigit(code) || code == '\''.code || code == '’'.code ||
        code == '-'.code || code in 0x300..0x36F

    /** Vrai si [text] se termine par une espace précédée d'une lettre ou d'un chiffre (pour « double espace = point »). */
    fun endsWithWordAndSpace(text: CharSequence?): Boolean {
        if (text == null || text.length < 2) return false
        if (text[text.length - 1] != ' ') return false
        val previous = Character.codePointBefore(text, text.length - 1)
        return Character.isLetterOrDigit(previous)
    }
}
