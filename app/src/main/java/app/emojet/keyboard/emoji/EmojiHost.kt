package app.emojet.keyboard.emoji

import app.emojet.keyboard.core.RepeatConfig
import app.emojet.keyboard.keyboard.KeyboardTheme

/** Ce que le panneau emoji et la barre rapide attendent du service de saisie. */
interface EmojiHost {
    val repository: EmojiRepository
    val theme: KeyboardTheme

    /** Agrandissement des emojis (réglage « Taille des emojis »), 1 = normal. */
    val emojiScale: Float get() = 1f

    /** Configuration de rafale courante (relue à chaque geste). */
    fun emojiRepeatConfig(): RepeatConfig

    /**
     * Écrire [emoji] dans le champ de texte. [count] = rang dans la rafale (1 = premier).
     * Un emoji créé (jeton `custom:…`) est seulement compté ici : son image part à la fin du geste.
     */
    fun commitEmoji(emoji: String, count: Int)

    fun onEmojiRepeatStart(emoji: String)
    fun onEmojiLimitReached(emoji: String, count: Int)
    fun onEmojiGestureEnd(emoji: String, total: Int)

    fun deleteBackward()
    fun keyFeedback()
    fun backToLetters()
    fun openSettings()

    /** Panneau « Outils » : presse-papiers, sélection, mode une main. */
    fun openTools() {}

    /** Panneau « Fresque » : dessin et mots géants en emojis. */
    fun openFresco() {}

    /** Vrai si un service de dictée est installé et activé sur le téléphone. */
    val voiceInputAvailable: Boolean get() = false
    fun startVoiceInput() {}

    /** Ouvre l'atelier de création d'emoji. */
    fun openEmojiCreator()

    /** Ouvre le choix du style d'écriture (𝗴𝗿𝗮𝘀, 𝓼𝓬𝓻𝓲𝓹𝓽…). */
    fun openTextStyles()

    /** Ouvre la recherche d'emoji : les lettres tapées alimentent la requête, pas l'application. */
    fun openSearch()

    /** Ferme la recherche et revient au panneau emoji. */
    fun closeSearch()

    /** La teinte de peau vient de changer : rafraîchir le panneau, la barre rapide et la recherche. */
    fun onSkinToneChanged()

    /** Glissement vers le haut sur [emoji] (teintable) : proposer ses teintes au-dessus de [anchor]. */
    fun showEmojiTones(anchor: android.view.View, emoji: String)
}
