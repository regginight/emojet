package app.emojirafale.keyboard.keyboard

import java.util.Locale

/** Rôle d'une touche du clavier. */
enum class KeyType {
    CHARACTER,     // écrit [Key.output]
    SHIFT,         // majuscule (appui = une lettre, double appui = verrouillage)
    DELETE,        // effacer (répétition automatique)
    SPACE,         // espace (appui long = choisir un autre clavier)
    ENTER,         // entrée / action de l'application (Envoyer, Rechercher…)
    TO_SYMBOLS,    // page de symboles n°1
    TO_SYMBOLS_2,  // page de symboles n°2
    TO_LETTERS,    // retour aux lettres
    EMOJI,         // ouvre le panneau d'emojis
}

/**
 * Description d'une touche.
 *
 * @property label texte affiché (vide pour les touches à icône).
 * @property output texte inséré pour une touche [KeyType.CHARACTER].
 * @property weight largeur relative : une rangée complète fait [KeyboardLayout.ROW_WEIGHT].
 * @property alternates variantes proposées par appui long (accents, symboles…).
 */
data class Key(
    val type: KeyType,
    val label: String = "",
    val output: String = label,
    val weight: Float = 1f,
    val alternates: List<String> = emptyList(),
) {
    val isModifier: Boolean get() = type != KeyType.CHARACTER && type != KeyType.SPACE

    /** Texte effectivement affiché / inséré selon l'état majuscule. */
    fun labelFor(shifted: Boolean, locale: Locale): String =
        if (shifted && type == KeyType.CHARACTER) label.uppercase(locale) else label

    fun outputFor(shifted: Boolean, locale: Locale): String =
        if (shifted && type == KeyType.CHARACTER) output.uppercase(locale) else output

    fun alternatesFor(shifted: Boolean, locale: Locale): List<String> =
        if (shifted) alternates.map { it.uppercase(locale) }.distinct() else alternates

    companion object {
        fun char(c: String, vararg alts: String, weight: Float = 1f) =
            Key(KeyType.CHARACTER, c, c, weight, alts.toList())
    }
}
