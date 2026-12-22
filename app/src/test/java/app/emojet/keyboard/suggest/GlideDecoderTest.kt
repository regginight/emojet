package app.emojet.keyboard.suggest

import app.emojet.keyboard.keyboard.KeyType
import app.emojet.keyboard.keyboard.KeyboardLayout
import app.emojet.keyboard.keyboard.KeyboardLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random
import kotlin.random.asJavaRandom

class GlideDecoderTest {

    private fun centers(layout: KeyboardLayout): Map<Char, GlideDecoder.Point> {
        val result = HashMap<Char, GlideDecoder.Point>()
        layout.rows.forEachIndexed { r, row ->
            var x = (KeyboardLayout.ROW_WEIGHT - layout.rowWeight(r)) / 2
            row.forEach { key ->
                if (key.type == KeyType.CHARACTER && key.output.length == 1 && key.output[0] in 'a'..'z') {
                    result[key.output[0]] = GlideDecoder.Point(x + key.weight / 2, (r + 0.5f) * 1.45f)
                }
                x += key.weight
            }
        }
        return result
    }

    /** Tracé d'un doigt : vise à côté des touches, tremble et arrondit les virages. */
    private fun draw(word: String, centers: Map<Char, GlideDecoder.Point>, random: Random, noise: Float): List<GlideDecoder.Point> {
        val r = random.asJavaRandom()
        fun jitter(s: Float) = (r.nextGaussian() * s).toFloat()
        val corners = WordDictionary.fold(word).map { centers.getValue(it).let { p -> GlideDecoder.Point(p.x + jitter(noise), p.y + jitter(noise)) } }
        val raw = corners.zipWithNext().flatMap { (a, b) -> (0 until 8).map { t -> GlideDecoder.Point(a.x + (b.x - a.x) * t / 8, a.y + (b.y - a.y) * t / 8) } } + corners.last()
        return raw.indices.map { i ->
            val w = raw.subList(maxOf(0, i - 2), minOf(raw.size, i + 3)).takeIf { i > 0 && i < raw.size - 1 } ?: listOf(raw[i])
            GlideDecoder.Point(w.map { it.x }.average().toFloat() + jitter(0.03f), w.map { it.y }.average().toFloat() + jitter(0.03f))
        }
    }

    private fun measure(dictionary: WordDictionary, layout: KeyboardLayout, name: String): Pair<Int, Int> {
        val centers = centers(layout)
        val decoder = GlideDecoder(dictionary, centers)
        val random = Random(3)
        val words = dictionary.words.indices.filter { !dictionary.isSensitive(it) && dictionary.keys[it].length in 3..11 }
            .sortedByDescending { dictionary.frequency(it) }.take(2000).shuffled(random).take(400).map { dictionary.words[it] }
        var first = 0; var shown = 0
        val start = System.nanoTime()
        for (w in words) {
            val found = decoder.decode(draw(w, centers, random, 0.22f), null)
            if (found.firstOrNull() == w) first++
            if (w in found) shown++
        }
        println("glissement $name : premier ${first * 100 / words.size} %, propose ${shown * 100 / words.size} %, ${(System.nanoTime() - start) / 1e6 / words.size} ms")
        return first * 100 / words.size to shown * 100 / words.size
    }

    @Test fun `mots courants retrouves`() {
        for ((first, shown) in listOf(measure(WordSuggesterTest.fr, KeyboardLayouts.AZERTY, "fr"), measure(WordSuggesterTest.en, KeyboardLayouts.QWERTY, "en"))) {
            assertTrue("$first", first >= 70)
            assertTrue("$shown", shown >= 90)
        }
    }

    @Test fun `accents, apostrophes et mots personnels`() {
        val centers = centers(KeyboardLayouts.AZERTY)
        val decoder = GlideDecoder(WordSuggesterTest.fr, centers)
        val random = Random(1)
        assertEquals("bonjour", decoder.decode(draw("bonjour", centers, random, 0.1f), null).first())
        assertEquals("était", decoder.decode(draw("était", centers, random, 0.1f), null).first())
        assertTrue("aujourd'hui" in decoder.decode(draw("aujourd'hui", centers, random, 0.1f), null))
        assertTrue("Zoéline" in decoder.decode(draw("Zoéline", centers, random, 0.1f), null, listOf("Zoéline")))
        assertTrue(decoder.decode(emptyList(), null).isEmpty())
    }
}
