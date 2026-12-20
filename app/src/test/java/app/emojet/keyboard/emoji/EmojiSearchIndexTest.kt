package app.emojet.keyboard.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

/** Teste la recherche sur le VRAI fichier de mots-clés livré dans l'application. */
class EmojiSearchIndexTest {

    companion object {
        private lateinit var index: EmojiSearchIndex

        @JvmStatic
        @BeforeClass
        fun load() {
            val file = File("src/main/assets/emoji_keywords.tsv")
            index = file.bufferedReader().useLines { EmojiSearchIndex.parse(it, EmojiData.ALL) }
        }
    }

    private fun top(query: String, n: Int = 5) =
        index.search(query, preferred = EmojiData.DEFAULT_FAVORITES).take(n)

    private fun assertInTop(emoji: String, query: String, n: Int = 5) =
        assertTrue("$emoji absent du top $n pour « $query » : ${top(query, n)}", emoji in top(query, n))

    @Test
    fun `chaque emoji du panneau a des mots-cles`() {
        EmojiData.ALL.forEach { assertTrue("$it sans mots-clés", index.contains(it)) }
        assertEquals(EmojiData.ALL.size, index.size)
    }

    @Test fun `chat trouve le chat`() = assertEquals(listOf("🐈", "🐱"), top("chat", 2))
    @Test fun `mdr propose d'abord le rire aux larmes`() = assertEquals("😂", top("mdr", 1).single())
    @Test fun `plusieurs mots`() = assertInTop("😂", "rire larmes", 3)
    @Test fun `debut de mot suffit`() = assertInTop("😂", "ri lar", 3)
    @Test fun `pouce propose d'abord le pouce leve`() = assertEquals("👍", top("pouce", 1).single())
    @Test fun `pizza`() = assertInTop("🍕", "pizza", 1)
    @Test fun `drapeau par nom de pays`() = assertInTop("🇫🇷", "france", 1)
    @Test fun `recherche en anglais`() = assertInTop("🐱", "cat")
    @Test fun `anglais lol`() = assertInTop("😂", "lol", 3)

    @Test
    fun `insensible aux accents ligatures et majuscules`() {
        val reference = top("cœur", 10)
        assertTrue("❤️" in reference)
        assertEquals(reference, top("coeur", 10))
        assertEquals(reference, top("CŒUR", 10))
        assertEquals(top("étoile", 10), top("etoile", 10))
    }

    @Test
    fun `les emojis preferes passent devant a pertinence egale`() {
        val sansPreference = index.search("chat").take(3)
        assertEquals("🐈", sansPreference.first())
        // 🐈 (nom exact « chat ») reste devant ; 😾 passe devant les autres chats
        assertEquals(listOf("🐈", "😾"), index.search("chat", preferred = listOf("😾")).take(2))
        // …mais jamais devant un résultat plus pertinent : « pizza » reste 🍕
        assertEquals("🍕", index.search("pizza", preferred = listOf("😂")).first())
    }

    @Test
    fun `requetes vides ou sans resultat`() {
        assertTrue(index.search("").isEmpty())
        assertTrue(index.search("   ").isEmpty())
        assertTrue(index.search("!!!").isEmpty())
        assertTrue(index.search("zzqxwv").isEmpty())
    }

    @Test
    fun `limite respectee et pas de doublon`() {
        val r = index.search("a", limit = 20)
        assertEquals(20, r.size)
        assertEquals(r.size, r.toSet().size)
    }

    @Test
    fun `normalisation`() {
        assertEquals("coeur rouge", EmojiSearchIndex.normalize("  Cœur-ROUGE ! "))
        assertEquals("drapeau france", EmojiSearchIndex.normalize("drapeau\u202f: France"))
    }
}
