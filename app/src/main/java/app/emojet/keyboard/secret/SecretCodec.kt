package app.emojet.keyboard.secret

import java.io.ByteArrayOutputStream
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Message secret : un texte ↔ une suite d'emojis, un emoji par octet, précédée de 🔐.
 *
 * - Avec une clé : AES-256-GCM, clé dérivée par PBKDF2-HMAC-SHA256 avec un sel aléatoire par message.
 *   La solidité dépend de la clé : quatre emojis arrêtent un curieux, pas quelqu'un d'équipé et déterminé.
 * - Sans clé : simple brouillage, lisible par tout utilisateur d'Emojet. Ce n'est PAS un chiffrement.
 *
 * Format (ne pas changer : les anciens messages deviendraient illisibles) :
 * `[drapeaux]` puis, sans clé, `[graine][brouillé(contenu + 2 octets de contrôle)]`,
 * ou, avec clé, `[sel : 12][AES-GCM(contenu), étiquette de 12 octets]`.
 */
object SecretCodec {

    const val MARKER = "🔐"
    const val MAX_LENGTH = 500

    sealed interface Result {
        data class Message(val text: String) : Result
        data object NeedsKey : Result
        data object WrongKey : Result
        /** Pas un message secret, ou message coupé ou modifié en route. */
        data object Unreadable : Result
    }

    /** 256 emojis d'un seul caractère Unicode, sans variante ni teinte : ils traversent les messageries intacts. */
    internal val ALPHABET: IntArray =
        ((0x1F600..0x1F64F) + (0x1F400..0x1F43E) + (0x1F330..0x1F335) + (0x1F337..0x1F37C) + (0x1F680..0x1F6A4)).toIntArray()
            .also { check(it.size == 256) }
    private val VALUES: Map<Int, Int> = ALPHABET.withIndex().associate { (value, code) -> code to value }

    private const val FLAG_DEFLATED = 1
    private const val FLAG_KEY = 2
    private const val SALT = 12
    private const val TAG = 12
    private const val CHECK = 2
    private const val ITERATIONS = 60_000
    private const val MAX_BYTES = 8_000

    /** Peut durer une fraction de seconde avec une clé : à appeler hors du fil principal. */
    fun encode(text: String, key: List<String> = emptyList(), random: SecureRandom = SecureRandom()): String {
        val plain = text.toByteArray(Charsets.UTF_8)
        val deflated = deflate(plain)
        val body = if (deflated.size < plain.size) deflated else plain
        val flags = (if (body === deflated) FLAG_DEFLATED else 0) or (if (key.isNotEmpty()) FLAG_KEY else 0)
        val header = byteArrayOf(flags.toByte())
        val bytes = if (key.isEmpty()) {
            val seed = ByteArray(1).also(random::nextBytes)
            header + seed + scramble(body + checksum(header, body), seed)
        } else {
            val salt = ByteArray(SALT).also(random::nextBytes)
            header + salt + cipher(Cipher.ENCRYPT_MODE, key, salt, header).doFinal(body)
        }
        return buildString { append(MARKER); bytes.forEach { appendCodePoint(ALPHABET[it.toInt() and 0xFF]) } }
    }

    /** Vrai si [text] contient un message secret, même entouré d'autre texte. */
    fun isSecret(text: CharSequence?): Boolean = text != null && bytesOf(text.toString()) != null

    /** Peut durer une fraction de seconde avec une clé : à appeler hors du fil principal. */
    fun decode(text: String, key: List<String> = emptyList()): Result {
        val bytes = bytesOf(text) ?: return Result.Unreadable
        val flags = bytes[0].toInt()
        val header = bytes.copyOf(1)
        val body = if (flags and FLAG_KEY == 0) {
            val clear = scramble(bytes.copyOfRange(2, bytes.size), bytes.copyOfRange(1, 2))
            val content = clear.copyOf(clear.size - CHECK)
            if (!checksum(header, content).contentEquals(clear.copyOfRange(content.size, clear.size))) return Result.Unreadable
            content
        } else {
            if (bytes.size < 1 + SALT + TAG) return Result.Unreadable
            if (key.isEmpty()) return Result.NeedsKey
            try {
                cipher(Cipher.DECRYPT_MODE, key, bytes.copyOfRange(1, 1 + SALT), header).doFinal(bytes, 1 + SALT, bytes.size - 1 - SALT)
            } catch (_: GeneralSecurityException) {
                return Result.WrongKey   // ou message coupé : le chiffrement ne permet pas de distinguer les deux
            }
        }
        val plain = if (flags and FLAG_DEFLATED != 0) inflate(body) ?: return Result.Unreadable else body
        return Result.Message(plain.toString(Charsets.UTF_8))
    }

    /** Octets du premier message secret de [text] ; les retours à la ligne ajoutés en route sont ignorés. */
    private fun bytesOf(text: String): ByteArray? {
        val start = text.indexOf(MARKER)
        if (start < 0) return null
        val out = ByteArrayOutputStream()
        var i = start + MARKER.length
        while (i < text.length && out.size() < MAX_BYTES) {
            val code = text.codePointAt(i)
            i += Character.charCount(code)
            val value = VALUES[code]
            if (value != null) out.write(value) else if (!Character.isWhitespace(code) && code != 0xFE0F) break
        }
        val bytes = out.toByteArray()
        return bytes.takeIf { it.size > 2 + CHECK && it[0] in 0..(FLAG_DEFLATED or FLAG_KEY) }
    }

    private fun checksum(header: ByteArray, body: ByteArray) = sha256(header + body).copyOf(CHECK)

    private fun scramble(data: ByteArray, seed: ByteArray): ByteArray {
        val out = data.copyOf()
        for (i in out.indices step 32) {
            val mask = sha256("emojet".toByteArray() + seed + byteArrayOf((i / 32).toByte(), (i / 32 shr 8).toByte()))
            for (j in i until minOf(i + 32, out.size)) out[j] = (out[j].toInt() xor mask[j - i].toInt()).toByte()
        }
        return out
    }

    private fun sha256(data: ByteArray) = MessageDigest.getInstance("SHA-256").digest(data)

    private fun cipher(mode: Int, key: List<String>, salt: ByteArray, header: ByteArray) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        // Le sel, aléatoire, rend la clé AES unique à chaque message : le nonce peut être constant.
        init(mode, SecretKeySpec(derive(key.joinToString("\u0000").toByteArray(Charsets.UTF_8), salt), "AES"), GCMParameterSpec(TAG * 8, ByteArray(12)))
        updateAAD(header)
    }

    /** PBKDF2-HMAC-SHA256, premier bloc de 32 octets. Écrit ici car Android 7 ne le fournit pas. */
    internal fun derive(password: ByteArray, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(password, "HmacSHA256")) }
        var u = mac.doFinal(salt + byteArrayOf(0, 0, 0, 1))
        val out = u.copyOf()
        repeat(iterations - 1) {
            u = mac.doFinal(u)
            for (i in out.indices) out[i] = (out[i].toInt() xor u[i].toInt()).toByte()
        }
        return out
    }

    private fun deflate(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        try {
            deflater.setInput(data)
            deflater.finish()
            val buffer = ByteArray(data.size + 64)
            val size = deflater.deflate(buffer)
            return if (deflater.finished()) buffer.copyOf(size) else data
        } finally {
            deflater.end()
        }
    }

    private fun inflate(data: ByteArray): ByteArray? {
        val inflater = Inflater(true)
        try {
            inflater.setInput(data + 0)   // octet final exigé par zlib en mode brut
            val buffer = ByteArray(MAX_BYTES)
            val size = inflater.inflate(buffer)
            return if (inflater.finished()) buffer.copyOf(size) else null
        } catch (_: DataFormatException) {
            return null
        } finally {
            inflater.end()
        }
    }
}
