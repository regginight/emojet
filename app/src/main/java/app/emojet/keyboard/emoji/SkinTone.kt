package app.emojet.keyboard.emoji

/**
 * Teinte de peau appliquée aux emojis qui l'acceptent (👋, 👍, 🧑‍💻, 🧑‍🤝‍🧑…).
 *
 * L'appui long étant réservé à la rafale, la teinte est un choix GLOBAL (comme sur
 * de nombreux claviers) : on la choisit une fois via le bouton ✋ du panneau emoji
 * ou dans les Paramètres, et tous les emojis concernés l'utilisent — rafale comprise.
 *
 * Logique pure, sans dépendance Android : testée en JVM.
 *
 * @property modifier modificateur Unicode (U+1F3FB…U+1F3FF), vide pour le jaune par défaut.
 */
enum class SkinTone(val modifier: String) {
    DEFAULT(""),
    LIGHT("\uD83C\uDFFB"),        // 🏻
    MEDIUM_LIGHT("\uD83C\uDFFC"), // 🏼
    MEDIUM("\uD83C\uDFFD"),       // 🏽
    MEDIUM_DARK("\uD83C\uDFFE"),  // 🏾
    DARK("\uD83C\uDFFF");         // 🏿

    /** [emoji] avec cette teinte ; inchangé s'il n'accepte pas de teinte ou pour [DEFAULT]. */
    fun apply(emoji: String): String {
        if (this == DEFAULT) return emoji
        val medium = SkinToneData.MEDIUM_FORMS[baseOf(emoji)] ?: return emoji
        return if (this == MEDIUM) medium else medium.replace(MEDIUM.modifier, modifier)
    }

    /** Aperçu affiché sur le bouton et dans le sélecteur. */
    val sample: String get() = apply(SAMPLE)

    companion object {
        const val SAMPLE = "✋"

        /** Vrai si [emoji] (avec ou sans teinte) accepte une teinte de peau. */
        fun supports(emoji: String): Boolean = baseOf(emoji) in SkinToneData.MEDIUM_FORMS

        /** Forme sans teinte : « 👍🏾 » → « 👍 », « ☝🏻 » → « ☝️ ». Inchangé sinon. */
        fun baseOf(emoji: String): String = BASES[emoji] ?: emoji

        fun fromName(name: String?): SkinTone =
            entries.firstOrNull { it.name == name } ?: DEFAULT

        /** Toutes les formes teintées → forme de base. */
        private val BASES: Map<String, String> by lazy {
            val map = HashMap<String, String>()
            SkinToneData.MEDIUM_FORMS.forEach { (base, medium) ->
                entries.filter { it != DEFAULT }.forEach { tone ->
                    map[medium.replace(MEDIUM.modifier, tone.modifier)] = base
                }
            }
            map
        }
    }
}
