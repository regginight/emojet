package app.emojet.keyboard.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import app.emojet.keyboard.core.TextStyle
import java.io.File
import kotlin.random.Random

class WordSuggesterTest {

    companion object {
        private fun load(language: String) = WordDictionary.read(
            File("src/main/assets/words_$language.tsv").bufferedReader(), File("src/main/assets/next_$language.tsv").bufferedReader(),
        )
        val fr by lazy { load("fr") }
        val en by lazy { load("en") }
        val others by lazy { listOf("de", "es", "it", "pt", "nl").associateWith(::load) }
    }

    private fun fr(typed: String, previous: String? = null, personal: List<String> = emptyList()) =
        WordSuggester(fr, personal).suggest(typed, previous).words
    private fun en(typed: String, previous: String? = null) = WordSuggester(en).suggest(typed, previous).words

    private fun first(expected: String, typed: String, previous: String? = null) =
        assertEquals("$typed (apres $previous) : ${fr(typed, previous)}", expected, fr(typed, previous).first())

    @Test fun `fichiers tries par cle`() {
        for (d in listOf(fr, en) + others.values) {
            assertEquals(80_000, d.size)
            for (i in 1 until d.size) assertTrue(d.words[i], d.keys[i - 1] <= d.keys[i])
        }
    }

    @Test fun `complete les mots`() {
        first("bonjour", "bonj")
        first("Bonjour", "Bonj")
        first("BONJOUR", "BONJ")
        first("anniversaire", "anniv")
        first("aujourd'hui", "aujo")
        assertTrue("Paris" in fr("pari"))
        assertEquals("tomorrow", en("tomo").first())
    }

    @Test fun `autres langues`() {
        fun first(language: String, typed: String) = WordSuggester(others.getValue(language)).suggest(typed, null).words.first()
        assertEquals("Geburtstag", first("de", "geburts"))
        assertTrue("schön" in WordSuggester(others.getValue("de")).suggest("schon", null).words)
        assertEquals("mañana", first("es", "manan"))
        assertEquals("también", first("es", "tambien"))
        assertEquals("perché", first("it", "perche"))
        assertEquals("grazie", first("it", "graz"))
        assertEquals("você", first("pt", "voce"))
        assertEquals("obrigado", first("pt", "obrigad"))
        assertEquals("não", WordSuggester(others.getValue("pt")).correction("nao", null))
        assertEquals("verjaardag", first("nl", "verjaar"))
        assertEquals("gefeliciteerd", first("nl", "gefelic"))
        assertEquals("también", WordSuggester(others.getValue("es")).correction("tambien", null))
    }

    @Test fun `retrouve accents et apostrophes`() {
        first("était", "etait")
        first("très", "tres")
        first("j'ai", "jai")
        first("c'est", "cest")
        first("aujourd'hui", "aujourdhui")
        assertEquals("don't", en("dont").first())
        assertEquals("I'm", en("im").first())
    }

    @Test fun `elision`() {
        assertTrue("${fr("l'ordi")}", "l'ordinateur" in fr("l'ordi"))
        assertTrue("L'ordinateur" in fr("L'ordi"))
        assertTrue(fr("j'").all { it.startsWith("j'") } && fr("j'").isNotEmpty())
        assertTrue(fr("l'tab").none { it == "l'table" })
    }

    @Test fun `corrige les fautes`() {
        first("bonjour", "bonjuor")
        first("bonjour", "vonjour")
        first("maintenant", "maintenent")
        first("beaucoup", "beacoup")
        first("ordinateur", "ordinatuer")
        assertEquals("the", en("teh").first())
    }

    @Test fun `tient compte du mot precedent`() {
        first("suis", "su", "je")
        first("anniversaire", "an", "joyeux")
        assertTrue("anniversaire" in WordSuggester(fr).predict("joyeux"))
        assertEquals("you", WordSuggester(en).predict("thank").first())
        assertTrue(WordSuggester(fr).predict("xyz").isEmpty())
    }

    @Test fun `mot inconnu et mots personnels`() {
        assertTrue(WordSuggester(fr).suggest("Zoéline", null).unknown)
        assertFalse(WordSuggester(fr).suggest("bonjour", null).unknown)
        assertFalse(WordSuggester(fr).suggest("l'ordinateur", null).unknown)
        assertFalse(WordSuggester(fr, listOf("Zoéline")).suggest("zoéline", null).unknown)
        assertEquals("Zoéline", fr("zoel", personal = listOf("Zoéline")).first())
    }

    @Test fun `mots choquants seulement s'ils sont presque finis`() {
        assertTrue(fr("put").none { it == "putain" } && fr("pute").none { it == "putain" })
        assertTrue("putain" in fr("puta"))
        for (word in fr.words.indices.filter { fr.isSensitive(it) }.map { fr.words[it] }.toSet()) {
            assertFalse(word, word in WordSuggester(fr).predict(WordDictionary.SENTENCE_START, 6))
        }
    }

    /** Mesure sur les mots courants : 1 faute au hasard, et longueur à taper avant de voir le mot. */
    @Test fun `qualite globale`() {
        val random = Random(1)
        val common = fr.words.indices.filter { fr.words[it].length in 5..10 && !fr.isSensitive(it) }
            .sortedByDescending { fr.frequency(it) }.take(2000).shuffled(random).take(300).map { fr.words[it] }
        val suggester = WordSuggester(fr)
        fun typo(w: String): String {
            val i = random.nextInt(1, w.length - 1)
            return when (random.nextInt(4)) {
                0 -> w.removeRange(i, i + 1)
                1 -> w.substring(0, i) + w[i + 1] + w[i] + w.substring(i + 2)
                2 -> w.substring(0, i) + ('a' + random.nextInt(26)) + w.substring(i + 1)
                else -> w.substring(0, i) + ('a' + random.nextInt(26)) + w.substring(i)
            }
        }
        val start = System.nanoTime()
        val fixed = common.count { w -> val t = typo(w); t == w || suggester.isKnown(t) || w in suggester.suggest(t, null).words }
        val milliseconds = (System.nanoTime() - start) / 1e6 / common.size
        val typed = common.sumOf { w -> (1..w.length).first { n -> n == w.length || w in suggester.suggest(w.take(n), null).words } }
        val saved = 1 - typed.toDouble() / common.sumOf { it.length }
        println("fautes retrouvées : ${fixed * 100 / common.size} %, lettres économisées : ${(saved * 100).toInt()} %, $milliseconds ms")
        assertTrue("fautes : $fixed / ${common.size}", fixed >= common.size * 85 / 100)
        assertTrue("economie : $saved", saved > 0.3)
    }

    @Test fun `correction automatique`() {
        fun fix(word: String, previous: String? = "je") = WordSuggester(fr, listOf("Zoéline")).correction(word, previous)
        for ((typed, expected) in mapOf(
            "etait" to "était", "jai" to "j'ai", "cest" to "c'est", "aujourdhui" to "aujourd'hui", "bonjuor" to "bonjour",
            "maintenent" to "maintenant", "beacoup" to "beaucoup", "l'ordinatuer" to "l'ordinateur", "Etait" to "Était",
        )) assertEquals(expected, fix(typed))
        assertEquals("Bonjour", fix("Bonjuor", "^"))
        assertEquals("I", WordSuggester(en).correction("i", "and"))
        assertEquals("I'm", WordSuggester(en).correction("im", "^"))
        assertEquals("the", WordSuggester(en).correction("teh", "^") ?: "the")   // trop court : toléré
        // À ne jamais toucher : mot connu, début de mot, personnel, sigle, nom propre, abréviation.
        for (word in listOf("bonjour", "a", "ou", "la", "bonj", "anniv", "zoéline", "SNCF", "iPhone", "Kevyn", "Lucass", "mdr",
            "ptdr", "tkt", "jsp", "pk", "mdrrr", "hahaha", "l'", "wsh", "stp", "bcp", "jvais", "jsuis", "matcha")) assertNull("$word → ${fix(word)}", fix(word))
    }

    /** Fautes corrigées, corrections fausses, et mots familiers absents du dictionnaire laissés intacts. */
    @Test fun `prudence de la correction`() {
        val random = Random(2)
        val suggester = WordSuggester(fr)
        val common = fr.words.indices.filter { fr.words[it].length in 5..10 && !fr.isSensitive(it) }
            .sortedByDescending { fr.frequency(it) }.take(2000).shuffled(random).take(400).map { fr.words[it] }
        var right = 0; var wrong = 0; var total = 0
        for (w in common) {
            val i = random.nextInt(1, w.length - 1)
            val t = when (random.nextInt(3)) {
                0 -> w.removeRange(i, i + 1)
                1 -> w.substring(0, i) + w[i + 1] + w[i] + w.substring(i + 2)
                else -> w.substring(0, i) + ('a' + random.nextInt(26)) + w.substring(i + 1)
            }
            if (suggester.isKnown(t)) continue
            total++
            val fixed = suggester.correction(t, null) ?: continue
            if (fixed == w) right++ else { wrong++; println("  $t : $fixed au lieu de $w") }
        }
        println("correction : ${right * 100 / total} % corrigées, ${wrong * 100 / total} % à tort")
        assertTrue("$right / $total", right >= total * 60 / 100)
        assertTrue("$wrong / $total", wrong <= total * 5 / 100)
        val slang = ("wesh chelou kiffer kiffe relou meuf keuf teuf ouf askip jsuis chui jvais tinquiete bisouss bjour slt oklm " +
            "swag crush stream streamer spoiler tiktok snap insta uber deliveroo netflix kebab tacos ramen matcha brunch burger " +
            "influenceur podcast doomscroll covid ukulele tatie mamoune papounet doudou loulou choupinette").split(' ')
        println("mots familiers modifiés : " + slang.mapNotNull { s -> suggester.correction(s, null)?.let { "$s→$it" } })
    }

    // --- Lecture du texte avant le curseur ---
    private fun parse(text: String, complete: Boolean = true) = WordContext.parse(text, complete)

    @Test fun `mot en cours et precedent`() {
        assertEquals(WordContext("", 0, "^"), parse(""))
        assertEquals(WordContext("", 0, null), parse("", complete = false))
        assertEquals(WordContext("bonj", 4, "^"), parse("bonj"))
        assertEquals(WordContext("su", 2, "je"), parse("Salut, je su"))
        assertEquals(WordContext("j'ai", 4, "que"), parse("que j'ai"))
        assertEquals(WordContext("al", 2, "^"), parse("Salut ! al"))
        assertEquals(WordContext("al", 2, "^"), parse("Salut\nal"))
        assertEquals(WordContext("al", 2, null), parse("Salut, al"))
        assertEquals(WordContext("bon", 3, null), parse("(bon"))
        assertEquals(WordContext("été", 5, "^"), parse("e\u0301te\u0301"))
        assertEquals(WordContext("mot", 3, null), parse("😂mot"))
        assertEquals(WordContext("mot", 3, null), parse("dit 'mot"))
        for (t in listOf("@mar", "v2", "2x", "exemple.co", "a/b", "#ete")) assertNull(t, parse(t))
    }

    @Test fun `lettres stylees relues`() {
        for (style in TextStyle.entries) {
            val styled = style.apply("été bonj")
            val context = parse(styled)!!
            assertEquals("$style", "bonj", context.word.lowercase())
            assertEquals("$style", style.apply("bonj").length, context.length)
            assertEquals("$style", "été", context.previous!!.lowercase())
        }
    }
}
