package app.emojirafale.keyboard.keyboard

import android.view.inputmethod.EditorInfo

/**
 * Action de la touche Entrée, déduite du champ de texte ciblé
 * (ex. « Envoyer » dans une messagerie, « Rechercher » dans une barre de recherche).
 */
enum class EnterAction(val imeAction: Int) {
    NEW_LINE(EditorInfo.IME_ACTION_NONE),
    GO(EditorInfo.IME_ACTION_GO),
    SEARCH(EditorInfo.IME_ACTION_SEARCH),
    SEND(EditorInfo.IME_ACTION_SEND),
    NEXT(EditorInfo.IME_ACTION_NEXT),
    DONE(EditorInfo.IME_ACTION_DONE),
    PREVIOUS(EditorInfo.IME_ACTION_PREVIOUS);

    companion object {
        /** Règles officielles d'Android : IME_FLAG_NO_ENTER_ACTION ou champ multiligne → retour à la ligne. */
        fun from(info: EditorInfo?): EnterAction {
            if (info == null) return NEW_LINE
            if (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return NEW_LINE
            return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
                EditorInfo.IME_ACTION_GO -> GO
                EditorInfo.IME_ACTION_SEARCH -> SEARCH
                EditorInfo.IME_ACTION_SEND -> SEND
                EditorInfo.IME_ACTION_NEXT -> NEXT
                EditorInfo.IME_ACTION_DONE -> DONE
                EditorInfo.IME_ACTION_PREVIOUS -> PREVIOUS
                else -> NEW_LINE
            }
        }
    }
}

/** État de la touche majuscule. */
enum class ShiftState { OFF, ON, LOCKED;

    val isShifted: Boolean get() = this != OFF
}
