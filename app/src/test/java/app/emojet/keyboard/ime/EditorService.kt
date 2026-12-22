package app.emojet.keyboard.ime

import android.text.InputType
import android.text.Selection
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import androidx.test.core.app.ApplicationProvider

/** Le vrai service, relié à un champ de texte en mémoire. */
class EditorService : EmojetInputMethodService() {
    val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
    private val editor : BaseInputConnection by lazy {
        object : BaseInputConnection(View(ApplicationProvider.getApplicationContext<android.content.Context>()), true) {
            override fun getExtractedText(request: ExtractedTextRequest?, flags: Int) = ExtractedText().apply {
                text = editable
                selectionStart = Selection.getSelectionStart(editable)
                selectionEnd = Selection.getSelectionEnd(editable)
            }
        }
    }
    val text: String get() = editor.editable!!.toString()
    override fun getCurrentInputConnection(): InputConnection = editor
    override fun getCurrentInputEditorInfo() = info
}

fun <T : View> View.find(type: Class<T>): T? {
    if (type.isInstance(this)) return type.cast(this)
    if (this is ViewGroup) for (i in 0 until childCount) getChildAt(i).find(type)?.let { return it }
    return null
}
