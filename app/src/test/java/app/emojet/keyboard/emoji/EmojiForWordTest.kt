package app.emojet.keyboard.emoji

import app.emojet.keyboard.suggest.WordSuggesterTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class EmojiForWordTest {
    private val index = File("src/main/assets/emoji_keywords.tsv").useLines { EmojiSearchIndex.parse(it, EmojiData.ALL) }

    @Test fun `autres langues`() {
        val expected = mapOf(
            "de" to mapOf("Geburtstag" to "🎂", "Hund" to "🐕", "Danke" to "🙏", "Morgen" to null, "Gift" to null, "Krebs" to null, "japanisch" to null, "Käse" to "🧀"),
            "es" to mapOf("cumpleaños" to "🎂", "perro" to "🐕", "tiempo" to null, "queso" to "🧀"),
            "it" to mapOf("compleanno" to "🎂", "gatto" to "🐈", "bene" to null, "formaggio" to "🧀"),
            "pt" to mapOf("aniversário" to "🎂", "coração" to "❤️", "não" to null, "queijo" to "🧀"),
            "nl" to mapOf("verjaardag" to "🎂", "fiets" to "🚲", "niet" to null, "kaas" to "🧀"),
        )
        for ((language, words) in expected) {
            val local = File("src/main/assets/emoji_keywords.tsv").useLines { base ->
                File("src/main/assets/emoji_keywords_$language.tsv").useLines { EmojiSearchIndex.parse(base, EmojiData.ALL, it) }
            }
            for ((word, emoji) in words) assertEquals("$language $word", emoji, local.illustrating(word, EmojiData.DEFAULT_FAVORITES))
            assertEquals("🍕", local.search("pizza", preferred = EmojiData.DEFAULT_FAVORITES).first())
            assertEquals(language, "🐈", local.search(mapOf("de" to "katze", "es" to "gato", "it" to "gatto", "pt" to "gato", "nl" to "kat").getValue(language)).first())
        }
    }

    @Test fun `emoji assorti au mot`() {
        val expected = mapOf("pizza" to "🍕", "Chat" to "🐈", "mdr" to "😂", "cœur" to "❤️", "anniversaire" to "🎂", "love" to "❤️", "merci" to "🙏")
        for ((word, emoji) in expected) assertEquals(word, emoji, index.illustrating(word, EmojiData.DEFAULT_FAVORITES))
        for (word in listOf("le", "tout", "avec", "the", "xyzabc", "", "japonais", "chinese")) assertNull(word, index.illustrating(word))
        for ((name, d) in listOf("fr" to WordSuggesterTest.fr, "en" to WordSuggesterTest.en)) {
            println("emojis $name : " + d.words.indices.sortedByDescending { d.frequency(it) }.take(700)
                .mapNotNull { i -> index.illustrating(d.words[i], EmojiData.DEFAULT_FAVORITES)?.let { "${d.words[i]}$it" } })
        }
    }
}
