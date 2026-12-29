package app.emojet.keyboard.ime

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import org.json.JSONArray

/**
 * Textes copiés récemment, gardés EN MÉMOIRE SEULEMENT pendant une heure au plus, et textes épinglés par
 * l'utilisateur, seuls conservés sur l'appareil. Les contenus marqués sensibles par l'application
 * d'origine (gestionnaire de mots de passe…) sont ignorés.
 */
class ClipHistory(private val context: Context, private val enabled: () -> Boolean) {

    private val prefs = context.getSharedPreferences("pinned_clips", Context.MODE_PRIVATE)
    private val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val entries = ArrayList<Pair<String, Long>>()
    private val listener = ClipboardManager.OnPrimaryClipChangedListener { capture() }

    fun start() = clipboard.addPrimaryClipChangedListener(listener)

    fun stop() {
        clipboard.removePrimaryClipChangedListener(listener)
        entries.clear()
    }

    val recent: List<String>
        get() {
            val now = SystemClock.elapsedRealtime()
            entries.removeAll { now - it.second > KEEP_MS || !enabled() }
            return entries.map { it.first }
        }

    val pinned: List<String>
        get() = runCatching { JSONArray(prefs.getString(KEY, "[]")).let { a -> List(a.length()) { a.getString(it) } } }.getOrDefault(emptyList())

    fun setPinned(text: String, pin: Boolean) {
        val updated = pinned.filter { it != text }.let { if (pin) (listOf(text) + it).take(MAX_PINNED) else it }
        prefs.edit { putString(KEY, JSONArray(updated).toString()) }
    }

    /** Texte du presse-papiers, lu à la demande expresse de l'utilisateur ; il n'est pas ajouté à l'historique. */
    fun current(): String? = runCatching { clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString() }.getOrNull()

    fun capture() {
        if (!enabled()) return
        // Certains téléphones refusent la lecture quand le clavier n'est pas affiché.
        val clip = runCatching { clipboard.primaryClip }.getOrNull() ?: return
        val description = clip.description
        if (description.extras?.getBoolean(EXTRA_IS_SENSITIVE) == true) return
        if (!description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) && !description.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)) return
        val text = clip.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.takeIf { it.isNotBlank() && it.length <= MAX_LENGTH } ?: return
        entries.removeAll { it.first == text }
        entries.add(0, text to SystemClock.elapsedRealtime())
        while (entries.size > MAX_RECENT) entries.removeAt(entries.lastIndex)
    }

    private companion object {
        const val KEY = "clips"
        const val EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"   // constante publique depuis l'API 33
        const val KEEP_MS = 60 * 60 * 1000L
        const val MAX_RECENT = 20
        const val MAX_PINNED = 50
        const val MAX_LENGTH = 5_000
    }
}
