package app.emojet.keyboard.fresco

import java.text.Normalizer

/** Écrit un mot en lettres géantes de cinq cases de haut. */
object FrescoLetters {

    /** Au-delà, l'image serait trop haute pour se lire d'un coup d'œil. */
    const val MAX_LETTERS = 14
    private const val HEIGHT = 5

    private val GLYPHS: Map<Char, List<String>> = """
        A .#. #.# ### #.# #.#
        B ##. #.# ##. #.# ##.
        C ### #.. #.. #.. ###
        D ##. #.# #.# #.# ##.
        E ### #.. ##. #.. ###
        F ### #.. ##. #.. #..
        G ### #.. #.# #.# ###
        H #.# #.# ### #.# #.#
        I # # # # #
        J ..# ..# ..# #.# ###
        K #.# #.# ##. #.# #.#
        L #.. #.. #.. #.. ###
        M #.# ### ### #.# #.#
        N ##. #.# #.# #.# #.#
        O ### #.# #.# #.# ###
        P ### #.# ### #.. #..
        Q ### #.# #.# ### ..#
        R ##. #.# ##. #.# #.#
        S ### #.. ### ..# ###
        T ### .#. .#. .#. .#.
        U #.# #.# #.# #.# ###
        V #.# #.# #.# #.# .#.
        W #.# #.# ### ### #.#
        X #.# #.# .#. #.# #.#
        Y #.# #.# .#. .#. .#.
        Z ### ..# .#. #.. ###
        0 ### #.# #.# #.# ###
        1 .# ## .# .# .#
        2 ### ..# ### #.. ###
        3 ### ..# ### ..# ###
        4 #.# #.# ### ..# ..#
        5 ### #.. ### ..# ###
        6 ### #.. ### #.# ###
        7 ### ..# ..# ..# ..#
        8 ### #.# ### #.# ###
        9 ### #.# ### ..# ###
        ! # # # . #
        ? ### ..# .## ... .#.
        ' # # . . .
        - .. .. ## .. ..
        + ... .#. ### .#. ...
    """.toGlyphs()

    /** Formes larges, plus lisibles, employées quand le mot tient quand même sur une ligne. */
    private val WIDE: Map<Char, List<String>> = """
        M #...# ##.## #.#.# #...# #...#
        N #..# ##.# #.## #..# #..#
        W #...# #...# #.#.# ##.## #...#
    """.toGlyphs()

    private fun String.toGlyphs() = trim().lines().associate { line ->
        line.trim().split(' ').let { it[0][0] to it.drop(1) }
    }

    /** Majuscules sans accents ; ce qui n'a pas de lettre géante (emoji, ponctuation) est ignoré. */
    fun normalize(text: String): String =
        Normalizer.normalize(text.replace("œ", "oe").replace("Œ", "OE").replace("ß", "ss").replace('’', '\''), Normalizer.Form.NFD)
            .uppercase().map { if (it.isWhitespace()) ' ' else it }.filter { it == ' ' || it in GLYPHS }.joinToString("")
            .trim().replace(Regex(" +"), " ")

    /** Vrai si [text] peut s'écrire en géant : au moins une lettre, et pas trop. */
    fun fits(text: String): Boolean = normalize(text).count { it != ' ' } in 1..MAX_LETTERS

    fun write(text: String, brush: String): Fresco? {
        if (!fits(text)) return null
        val lines = normalize(text).split(' ').fold(ArrayList<List<List<String>>>()) { lines, word ->
            val pieces = breakWord(word)
            val last = lines.lastOrNull()
            // Deux mots courts partagent une ligne, séparés par une espace de trois cases.
            if (last != null && pieces.size == 1 && width(last) + 3 + width(pieces[0]) <= Fresco.COLUMNS) {
                lines[lines.lastIndex] = last + listOf(List(HEIGHT) { "." }) + pieces[0]
            } else lines += pieces
            lines
        }
        val fresco = Fresco(Fresco.COLUMNS, 1 + lines.size * (HEIGHT + 1))
        lines.forEachIndexed { index, glyphs ->
            var x = (Fresco.COLUMNS - width(glyphs)) / 2
            for (glyph in glyphs) {
                glyph.forEachIndexed { y, row -> row.forEachIndexed { dx, c -> if (c == '#') fresco[x + dx, 1 + index * (HEIGHT + 1) + y] = brush } }
                x += glyph[0].length + 1
            }
        }
        return fresco
    }

    /** Un mot en une ligne si possible, sinon coupé en morceaux qui tiennent dans la largeur. */
    private fun breakWord(word: String): List<List<List<String>>> {
        val wide = word.map { WIDE[it] ?: GLYPHS.getValue(it) }
        if (width(wide) <= Fresco.COLUMNS) return listOf(wide)
        val pieces = ArrayList<List<List<String>>>()
        for (glyph in word.map(GLYPHS::getValue)) {
            val last = pieces.lastOrNull()
            if (last != null && width(last) + 1 + glyph[0].length <= Fresco.COLUMNS) pieces[pieces.lastIndex] = last + listOf(glyph)
            else pieces += listOf(glyph)
        }
        return pieces
    }

    private fun width(glyphs: List<List<String>>) = glyphs.sumOf { it[0].length } + glyphs.size - 1
}
