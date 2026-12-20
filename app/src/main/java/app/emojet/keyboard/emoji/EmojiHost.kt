package app.emojet.keyboard.emoji

import app.emojet.keyboard.core.RepeatConfig
import app.emojet.keyboard.keyboard.KeyboardTheme

/** Ce que le panneau emoji et la barre rapide attendent du service de saisie. */
interface EmojiHost {
    val repository: EmojiRepository
    val theme: KeyboardTheme

    /** Configuration de rafale courante (relue à chaque geste). */
    fun emojiRepeatConfig(): RepeatConfig

    /** Écrire [emoji] dans le champ de texte. [count] = rang dans la rafale (1 = premier). */
    fun commitEmoji(emoji: String, count: Int)

    fun onEmojiRepeatStart(emoji: String)
    fun onEmojiLimitReached(emoji: String, count: Int)
    fun onEmojiGestureEnd(emoji: String, total: Int)

    fun deleteBackward()
    fun keyFeedback()
    fun backToLetters()
    fun openSettings()

    /** Ouvre la recherche d'emoji : les lettres tapées alimentent la requête, pas l'application. */
    fun openSearch()

    /** Ferme la recherche et revient au panneau emoji. */
    fun closeSearch()

    /** La teinte de peau vient de changer : rafraîchir le panneau, la barre rapide et la recherche. */
    fun onSkinToneChanged()

    /** Glissement vers le haut sur [emoji] (teintable) : proposer ses teintes au-dessus de [anchor]. */
    fun showEmojiTones(anchor: android.view.View, emoji: String)
}
