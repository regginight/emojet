package app.emojet.keyboard.keyboard

/** Une page du clavier : une liste de rangées de touches. */
data class KeyboardLayout(val id: String, val rows: List<List<Key>>) {

    fun rowWeight(row: Int): Float = rows[row].sumOf { it.weight.toDouble() }.toFloat()

    companion object {
        /** Somme des largeurs relatives d'une rangée pleine. Les rangées plus courtes sont centrées. */
        const val ROW_WEIGHT = 10f
    }
}

/** Définition de toutes les dispositions. */
object KeyboardLayouts {

    // Accents et variantes accessibles par appui long (ordre = fréquence d'usage en français).
    private val ALT = mapOf(
        "a" to arrayOf("à", "â", "æ", "ä", "á", "ã", "å", "ª"),
        "c" to arrayOf("ç", "ć", "č"),
        "e" to arrayOf("é", "è", "ê", "ë", "€", "ē", "ę"),
        "i" to arrayOf("î", "ï", "ì", "í", "ī"),
        "n" to arrayOf("ñ", "ń"),
        "o" to arrayOf("ô", "œ", "ö", "ò", "ó", "õ", "ø", "º"),
        "u" to arrayOf("ù", "û", "ü", "ú", "ū"),
        "y" to arrayOf("ÿ", "ý"),
        "'" to arrayOf("’", "\"", "«", "»", "`"),
        "," to arrayOf(";", ":", "…", "!", "?"),
        "." to arrayOf("…", "?", "!", ",", ";", ":", "@", "#", "&", "-", "/"),
        "1" to arrayOf("¹", "½", "⅓", "¼"), "2" to arrayOf("²", "⅔"), "3" to arrayOf("³", "¾"),
        "0" to arrayOf("°", "∅"), "-" to arrayOf("–", "—", "_"), "€" to arrayOf("$", "£", "¥", "¢"),
        "?" to arrayOf("¿"), "!" to arrayOf("¡"),
    )

    private fun k(c: String, weight: Float = 1f) = Key.char(c, *(ALT[c] ?: emptyArray()), weight = weight)
    private fun row(chars: String) = chars.map { k(it.toString()) }

    private val SHIFT = Key(KeyType.SHIFT, weight = 1.5f)
    private val DELETE = Key(KeyType.DELETE, weight = 1.5f)

    /** Rangée du bas, commune à toutes les pages ; [modeKey] = « ?123 » ou « ABC ». */
    private fun bottomRow(modeKey: Key) = listOf(
        modeKey,
        Key(KeyType.EMOJI, weight = 1f),
        k(","),
        Key(KeyType.SPACE, weight = 4f),
        k("."),
        Key(KeyType.ENTER, weight = 1.5f),
    )

    private val TO_SYM = Key(KeyType.TO_SYMBOLS, "?123", weight = 1.5f)
    private val TO_ABC = Key(KeyType.TO_LETTERS, "ABC", weight = 1.5f)

    val AZERTY = KeyboardLayout(
        "azerty",
        listOf(
            row("azertyuiop"),
            row("qsdfghjklm"),
            listOf(SHIFT) + row("wxcvbn") + k("'") + DELETE,
            bottomRow(TO_SYM),
        ),
    )

    val QWERTY = KeyboardLayout(
        "qwerty",
        listOf(
            row("qwertyuiop"),
            row("asdfghjkl"),
            listOf(SHIFT) + row("zxcvbnm") + DELETE,
            bottomRow(TO_SYM),
        ),
    )

    /** QWERTY espagnol : « ñ » a sa propre touche. */
    val QWERTY_ES = KeyboardLayout("qwerty-es", QWERTY.rows.mapIndexed { r, keys -> if (r == 1) keys + k("ñ") else keys })

    val QWERTZ = KeyboardLayout(
        "qwertz",
        listOf(
            row("qwertzuiop") + k("ü"),
            row("asdfghjkl") + k("ö") + k("ä"),
            listOf(SHIFT) + row("yxcvbnm") + DELETE,
            bottomRow(TO_SYM),
        ).map { r -> scaleToFit(r) },
    )

    val SYMBOLS = KeyboardLayout(
        "symbols",
        listOf(
            row("1234567890"),
            listOf("@", "#", "€", "_", "&", "-", "+", "(", ")", "/").map { k(it) },
            listOf(Key(KeyType.TO_SYMBOLS_2, "=\\<", weight = 1.5f)) +
                listOf("*", "\"", "'", ":", ";", "!", "?").map { k(it) } + DELETE,
            bottomRow(TO_ABC),
        ),
    )

    val SYMBOLS_2 = KeyboardLayout(
        "symbols2",
        listOf(
            listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "∆").map { k(it) },
            listOf("£", "$", "¥", "¢", "^", "°", "=", "{", "}", "\\").map { k(it) },
            listOf(Key(KeyType.TO_SYMBOLS, "?123", weight = 1.5f)) +
                listOf("%", "©", "®", "™", "✓", "[", "]").map { k(it) } + DELETE,
            bottomRow(TO_ABC),
        ),
    )

    /** Pavé numérique des champs « nombre », « téléphone » et « date ». */
    val NUMBERS = numberPad("numbers", "-", ",", ".")
    val PHONE = numberPad("phone", "+", "*", "#")

    private fun numberPad(id: String, first: String, second: String, last: String): KeyboardLayout {
        fun wide(c: String) = Key.char(c, weight = 2.5f)
        return KeyboardLayout(
            id,
            listOf(
                listOf(wide("1"), wide("2"), wide("3"), Key(KeyType.DELETE, weight = 2.5f)),
                listOf(wide("4"), wide("5"), wide("6"), wide(first)),
                listOf(wide("7"), wide("8"), wide("9"), wide(second)),
                listOf(Key(KeyType.TO_SYMBOLS, "?123", weight = 2.5f), wide("0"), wide(last), Key(KeyType.ENTER, weight = 2.5f)),
            ),
        )
    }

    /** Adapte la rangée du bas : « @ » pour une adresse e-mail, « / » et « .com » pour une adresse web. */
    fun forAddress(layout: KeyboardLayout, email: Boolean): KeyboardLayout {
        val endings = arrayOf(".com", ".fr", ".org", ".net", "-", "_", ",")
        return KeyboardLayout("${layout.id}+${if (email) "@" else "/"}", layout.rows.map { row ->
            row.map { key ->
                when (key.output) {
                    "," -> if (email) Key.char("@", "_", "-", "+", weight = key.weight) else Key.char("/", ":", "?", "=", "&", "-", "_", weight = key.weight)
                    "." -> Key.char(".", *endings, weight = key.weight)
                    else -> key
                }
            }
        })
    }

    /** Accents les plus utiles de chaque langue, à mettre en premier (l'ordre de [ALT] est celui du français). */
    private val FIRST_ACCENTS = mapOf(
        "de" to "äöüß", "es" to "áéíóúñ", "it" to "àèéìòù", "pt" to "ãáâàçéêíõóôú", "nl" to "ëéèïöóüá",
    )

    /** [layout] dont les accents de [language] viennent en premier à l'appui long (« ã » avant « à » en portugais). */
    fun withAccentsOf(language: String, layout: KeyboardLayout): KeyboardLayout {
        val first = FIRST_ACCENTS[language] ?: return layout
        fun rank(alternate: String) = first.indexOf(alternate).let { if (it < 0) first.length else it }
        return KeyboardLayout(layout.id, layout.rows.map { row ->
            row.map { key ->
                val alternates = if (language == "de" && key.output == "s") listOf("ß") else key.alternates
                if (key.output.singleOrNull()?.isLetter() == true) key.copy(alternates = alternates.sortedBy(::rank)) else key
            }
        })
    }

    /** [layout] précédée d'une rangée de chiffres (réglage « Rangée de chiffres »). */
    fun withNumberRow(layout: KeyboardLayout): KeyboardLayout =
        KeyboardLayout("${layout.id}+123", listOf(row("1234567890")) + layout.rows)

    /** Réduit proportionnellement une rangée trop large (ex. 11 touches en QWERTZ). */
    private fun scaleToFit(row: List<Key>): List<Key> {
        val total = row.sumOf { it.weight.toDouble() }.toFloat()
        if (total <= KeyboardLayout.ROW_WEIGHT) return row
        val f = KeyboardLayout.ROW_WEIGHT / total
        return row.map { it.copy(weight = it.weight * f) }
    }

    val ALL = listOf(AZERTY, QWERTY, QWERTY_ES, QWERTZ, SYMBOLS, SYMBOLS_2)
}
