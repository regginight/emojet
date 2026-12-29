package app.emojet.keyboard.secret

import app.emojet.keyboard.secret.SecretCodec.Result
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class SecretCodecTest {
    private val key = listOf("🐱", "🍕", "🚀", "🌸")
    private val texts = listOf("a", "mdr", "On se retrouve à 20 h, derrière le cinéma ! 😂👨‍👩‍👧", "ligne 1\nligne 2", "日本語 ñ ß", "très ".repeat(100))

    @Test fun `aller-retour avec et sans cle`() {
        for (text in texts) {
            val open = SecretCodec.encode(text)
            assertEquals(Result.Message(text), SecretCodec.decode(open))
            assertEquals("une clé déjà composée ne gêne pas", Result.Message(text), SecretCodec.decode(open, key))
            assertEquals(Result.Message(text), SecretCodec.decode(SecretCodec.encode(text, key), key))
        }
    }

    @Test fun `mauvaise cle ou cle absente`() {
        val coded = SecretCodec.encode("rendez-vous", key)
        assertEquals(Result.NeedsKey, SecretCodec.decode(coded))
        assertEquals(Result.WrongKey, SecretCodec.decode(coded, key.reversed()))
        assertEquals(Result.WrongKey, SecretCodec.decode(coded, key.dropLast(1)))
    }

    @Test fun `deux envois du meme texte different`() =
        assertNotEquals(SecretCodec.encode("oui", key), SecretCodec.encode("oui", key))

    @Test fun `entoure de texte ou coupe en lignes par la messagerie`() {
        val coded = SecretCodec.encode("rendez-vous à midi", key)
        val points = coded.codePoints().toArray().map { String(Character.toChars(it)) }
        val wrapped = points.chunked(9).joinToString("\n") { it.joinToString("") }
        assertEquals(Result.Message("rendez-vous à midi"), SecretCodec.decode("Paul : $wrapped\nÀ lire avec Emojet 😉", key))
    }

    @Test fun `message abime ou ordinaire`() {
        for (k in listOf(emptyList(), key)) {
            val coded = SecretCodec.encode("rendez-vous", k)
            val cut = coded.substring(0, coded.length - 2)
            assertFalse(SecretCodec.decode(cut, k) is Result.Message)
        }
        for (text in listOf("", "bonjour", "🔐", "🔐😂", "🔐 mon code", "😂😂😂", "🔐🍕🍕🍕🍕🍕🍕🍕")) {
            assertFalse(text, SecretCodec.isSecret(text))
            assertEquals(Result.Unreadable, SecretCodec.decode(text))
        }
        assertTrue(SecretCodec.isSecret(SecretCodec.encode("a")))
    }

    /** Un message envoyé par une ancienne version doit rester lisible : ne jamais modifier ces attentes. */
    @Test fun `format stable`() {
        val fixed = object : java.security.SecureRandom() { override fun nextBytes(bytes: ByteArray) = bytes.fill(7) }

        assertEquals(FORMAT_OPEN, SecretCodec.encode("Coucou", emptyList(), fixed))
        assertEquals(FORMAT_KEY, SecretCodec.encode("Coucou", key, fixed))
    }

    @Test fun `derivation conforme a PBKDF2 de la plateforme`() {
        val salt = ByteArray(12) { it.toByte() }
        val expected = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec("emojet".toCharArray(), salt, 1000, 256)).encoded
        assertArrayEquals(expected, SecretCodec.derive("emojet".toByteArray(), salt, 1000))
    }

    @Test fun `pave sans doublon`() = assertEquals(24, SecretPanelView.PAD.toSet().size)

    private companion object {
        const val FORMAT_OPEN = "🔐😀😇🐳🌷🐔🐧🚎😺🌼😏"
        const val FORMAT_KEY = "🔐😂😇😇😇😇😇😇😇😇😇😇😇😇😉😆🐬😆🍣🙆🐮🐔🚞🍈🐕🐡😄😿🚐🐩🍉🐝"
    }
}
