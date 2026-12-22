package app.emojet.keyboard.core

import java.text.Normalizer

/**
 * Style d'écriture du texte envoyé aux applications.
 *
 * Un clavier ne peut pas changer la police d'une autre application : il n'envoie que des
 * caractères. Unicode contient en revanche des alphabets complets « déjà stylés »
 * (𝗴𝗿𝗮𝘀, 𝘪𝘵𝘢𝘭𝘪𝘲𝘶𝘦, 𝓼𝓬𝓻𝓲𝓹𝓽…). Chaque lettre tapée est remplacée par son équivalent ;
 * ce que l'alphabet ne contient pas (ponctuation, œ, emojis…) est laissé tel quel.
 *
 * Accents : « é » devient la lettre stylée « e » suivie de l'accent combinant.
 *
 * Logique pure, testée en JVM.
 */
enum class TextStyle(
    private val upper: Int = 0,
    private val lower: Int = 0,
    private val digit: Int = 0,
    private val exceptions: Map<Char, Int> = emptyMap(),
    private val combining: String = "",
) {
    NORMAL,
    BOLD(0x1D5D4, 0x1D5EE, 0x1D7EC),
    ITALIC(0x1D608, 0x1D622),
    BOLD_ITALIC(0x1D63C, 0x1D656),
    SERIF_BOLD(0x1D400, 0x1D41A, 0x1D7CE),
    SCRIPT(0x1D4D0, 0x1D4EA),
    GOTHIC(0x1D56C, 0x1D586),
    OUTLINE(
        0x1D538, 0x1D552, 0x1D7D8,
        mapOf('C' to 0x2102, 'H' to 0x210D, 'N' to 0x2115, 'P' to 0x2119, 'Q' to 0x211A, 'R' to 0x211D, 'Z' to 0x2124),
    ),
    TYPEWRITER(0x1D670, 0x1D68A, 0x1D7F6),
    WIDE(0xFF21, 0xFF41, 0xFF10),
    BUBBLE(0x24B6, 0x24D0, 0x2460 - 1, mapOf('0' to 0x24EA)),
    SQUARE(0x1F130, 0x1F130),
    SMALL_CAPS(exceptions = SMALL_CAPS_MAP),
    UNDERLINE(combining = "\u0332"),
    STRIKE(combining = "\u0336");

    /** Transforme [text]. Sans effet pour [NORMAL]. */
    fun apply(text: String): String {
        if (this == NORMAL || text.isEmpty()) return text
        val out = StringBuilder(text.length * 2)
        text.forEach { c -> appendStyled(out, c) }
        return out.toString()
    }

    private fun appendStyled(out: StringBuilder, c: Char) {
        if (combining.isNotEmpty()) {
            out.append(c)
            // Ni espace, ni demi-caractère (emoji) : le trait s'accrocherait mal.
            if (!c.isWhitespace() && !c.isSurrogate()) out.append(combining)
            return
        }
        map(c)?.let { out.appendCodePoint(it); return }
        if (c.code < 0xC0 || !c.isLetter()) { out.append(c); return }
        val parts = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
        val base = if (parts.length > 1) map(parts[0]) else null
        if (base == null) out.append(c) else out.appendCodePoint(base).append(parts, 1, parts.length)
    }

    /** Point de code stylé de [c], ou null si cet alphabet ne le contient pas. */
    private fun map(c: Char): Int? = exceptions[c] ?: when (c) {
        in 'A'..'Z' -> if (upper != 0) upper + (c - 'A') else null
        in 'a'..'z' -> if (lower != 0) lower + (c - 'a') else null
        in '0'..'9' -> if (digit != 0) digit + (c - '0') else null
        else -> null
    }

    companion object {
        fun fromName(name: String?): TextStyle = entries.firstOrNull { it.name == name } ?: NORMAL

        /** Lettre ordinaire correspondant à un point de code stylé (𝗮 → a), ou null. */
        fun plainLetter(code: Int): Char? = if (code < 0x100) null else PLAIN_LETTERS[code]

        private val PLAIN_LETTERS: Map<Int, Char> by lazy {
            val letters = HashMap<Int, Char>()
            // Minuscules en premier : le style SQUARE n'a qu'une seule forme par lettre.
            for (style in entries) for (c in ('a'..'z') + ('A'..'Z')) style.map(c)?.let { if (it !in letters) letters[it] = c }
            letters
        }
    }
}

/** Petites capitales (alphabet phonétique) ; « x » n'en a pas. Hors de l'enum : utilisé par ses constantes. */
private val SMALL_CAPS_MAP: Map<Char, Int> =
    "abcdefghijklmnopqrstuvwyz".zip("ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡʏᴢ") { a, b -> a to b.code }.toMap()
