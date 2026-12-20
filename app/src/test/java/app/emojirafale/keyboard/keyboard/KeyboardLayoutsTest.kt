package app.emojirafale.keyboard.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class KeyboardLayoutsTest {

    @Test
    fun `aucune rangee ne depasse la largeur du clavier`() {
        KeyboardLayouts.ALL.forEach { layout ->
            layout.rows.indices.forEach { r ->
                assertTrue("${layout.id} rangee $r trop large", layout.rowWeight(r) <= KeyboardLayout.ROW_WEIGHT + 0.001f)
            }
        }
    }

    @Test
    fun `chaque page possede les touches essentielles`() {
        KeyboardLayouts.ALL.forEach { layout ->
            val types = layout.rows.flatten().map { it.type }.toSet()
            listOf(KeyType.DELETE, KeyType.SPACE, KeyType.ENTER, KeyType.EMOJI).forEach {
                assertTrue("${layout.id} sans $it", it in types)
            }
        }
    }

    @Test
    fun `azerty commence par a z e r t y`() {
        val first = KeyboardLayouts.AZERTY.rows[0].take(6).joinToString("") { it.label }
        assertEquals("azerty", first)
    }

    @Test
    fun `les 26 lettres sont presentes en azerty et qwerty`() {
        listOf(KeyboardLayouts.AZERTY, KeyboardLayouts.QWERTY, KeyboardLayouts.QWERTZ).forEach { layout ->
            val letters = layout.rows.flatten().filter { it.type == KeyType.CHARACTER }.map { it.output }.toSet()
            ('a'..'z').forEach { c -> assertTrue("${layout.id} sans $c", c.toString() in letters) }
        }
    }

    @Test
    fun `majuscule appliquee aux lettres et accents`() {
        val e = KeyboardLayouts.AZERTY.rows[0].first { it.output == "e" }
        assertEquals("E", e.outputFor(true, Locale.FRENCH))
        assertEquals("É", e.alternatesFor(true, Locale.FRENCH).first())
        assertEquals("é", e.alternatesFor(false, Locale.FRENCH).first())
    }

    @Test
    fun `pas de touche caractere vide`() {
        KeyboardLayouts.ALL.flatMap { it.rows.flatten() }
            .filter { it.type == KeyType.CHARACTER }
            .forEach { assertTrue(it.output.isNotEmpty()) }
    }
}
