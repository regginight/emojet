package app.emojet.keyboard.fresco

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrescoTest {
    private fun drawn(text: String) = FrescoLetters.write(text, "#")!!.toText(".")

    @Test fun `mot sur une ligne`() = assertEquals(
        """
        ...........
        #.#.##..##.
        ###.#.#.#.#
        ###.#.#.##.
        #.#.#.#.#.#
        #.#.##..#.#
        ...........
        """.trimIndent(), drawn("mdr"))

    @Test fun `toutes les lignes ont la meme largeur et rien ne deborde`() {
        for (text in listOf("a", "Félicitations", "je t'aime", "WWWMMMNNN", "OUI !", "cœur", "l'été 2026", "bonne nuit", "ABCDEFGHIJKLMN", "OPQRSTUVWXYZ", "0123456789?-+")) {
            val fresco = FrescoLetters.write(text, "#")!!
            assertEquals(text, 11, fresco.columns)
            drawn(text).lines().forEach { assertEquals(11, it.length) }
            println("== $text\n${drawn(text)}")
        }
    }

    @Test fun `textes refuses`() {
        for (text in listOf("", "   ", "😂😂", "un texte beaucoup trop long")) {
            assertFalse(text, FrescoLetters.fits(text))
            assertNull(FrescoLetters.write(text, "#"))
        }
    }

    @Test fun `modeles bien formes`() {
        for (shape in FrescoShape.entries) {
            assertEquals(shape.name, Fresco.ROWS, shape.lines.size)
            shape.lines.forEach { assertEquals("${shape.name} $it", Fresco.COLUMNS, it.length) }
            assertFalse(shape.paint("❤️").isEmpty)
            assertTrue("sans carrés de couleur : pinceau", "🟥" !in shape.paint("❤️") { false }.toText("⬜"))
        }
    }
}
