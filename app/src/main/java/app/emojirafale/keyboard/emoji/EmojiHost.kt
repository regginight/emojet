package app.emojirafale.keyboard.emoji

import app.emojirafale.keyboard.core.RepeatConfig
import app.emojirafale.keyboard.keyboard.KeyboardTheme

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
}
