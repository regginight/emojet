package app.emojet.keyboard.fresco

/**
 * Image faite d'emojis : une grille de cases, chacune vide (fond) ou portant un emoji.
 * Écrite comme du texte ordinaire, une ligne par rangée, elle passe dans toutes les messageries.
 */
class Fresco(val columns: Int, val rows: Int) {

    private val cells = arrayOfNulls<String>(columns * rows)

    operator fun get(column: Int, row: Int): String? = cells[row * columns + column]

    operator fun set(column: Int, row: Int, emoji: String?) {
        if (column in 0 until columns && row in 0 until rows) cells[row * columns + column] = emoji
    }

    val isEmpty: Boolean get() = cells.all { it == null }

    fun copy() = Fresco(columns, rows).also { cells.copyInto(it.cells) }

    /** Toutes les cases sont remplies : une espace n'a pas la largeur d'un emoji et décalerait l'image. */
    fun toText(background: String): String =
        (0 until rows).joinToString("\n") { r -> (0 until columns).joinToString("") { c -> this[c, r] ?: background } }

    companion object {
        /** Largeur qui tient sur une ligne dans une bulle de messagerie, à la taille de texte normale. */
        const val COLUMNS = 11
        const val ROWS = 9
    }
}
