package app.emojet.keyboard.suggest

import android.content.Context
import androidx.core.content.edit

/**
 * Mots que l'utilisateur a LUI-MÊME ajoutés en touchant « ＋ mot » dans la barre de suggestions.
 * Rien n'est appris automatiquement : le texte tapé n'est jamais enregistré.
 */
class PersonalWords(context: Context) {

    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var all: List<String>
        get() = prefs.getStringSet(KEY, null).orEmpty().sortedWith(String.CASE_INSENSITIVE_ORDER)
        set(value) = prefs.edit { putStringSet(KEY, value.toSet()) }

    fun add(word: String) {
        val words = all
        if (words.size < MAX && words.none { it.equals(word, ignoreCase = true) }) all = words + word
    }

    private companion object {
        const val FILE = "personal_words"
        const val KEY = "words"
        const val MAX = 2000
    }
}
