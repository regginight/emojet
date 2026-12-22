package app.emojet.keyboard.emoji

import app.emojet.keyboard.suggest.WordSuggesterTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class EmojiForWordTest {
    private val index = File("src/main/assets/emoji_keywords.tsv").useLines { EmojiSearchIndex.parse(it, EmojiData.ALL) }

    @Test fun `emoji assorti au mot`() {
        val expected = mapOf("pizza" to "🍕", "Chat" to "🐈", "mdr" to "😂", "cœur" to "❤️", "anniversaire" to "🎂", "love" to "❤️", "merci" to "🙏")
        for ((word, emoji) in expected) assertEquals(word, emoji, index.illustrating(word, EmojiData.DEFAULT_FAVORITES))
        for (word in listOf("le", "tout", "avec", "the", "xyzabc", "")) assertNull(word, index.illustrating(word))
        for ((name, d) in listOf("fr" to WordSuggesterTest.fr, "en" to WordSuggesterTest.en)) {
            println("emojis $name : " + d.words.indices.sortedByDescending { d.frequency(it) }.take(700)
                .mapNotNull { i -> index.illustrating(d.words[i], EmojiData.DEFAULT_FAVORITES)?.let { "${d.words[i]}$it" } })
        }
    }
}
