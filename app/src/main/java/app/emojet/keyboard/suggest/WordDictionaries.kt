package app.emojet.keyboard.suggest

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.IOException
import java.util.concurrent.Executors

/** Charge les dictionnaires en arrière-plan et garde en mémoire celui de la langue en cours. */
object WordDictionaries {

    val LANGUAGES = listOf("fr", "en", "de", "es", "it", "pt", "nl")

    @Volatile private var current: Pair<String, WordDictionary>? = null
    private val executor by lazy {
        Executors.newSingleThreadExecutor { task -> Thread(task, "dictionnaire").apply { isDaemon = true } }
    }

    /** Dictionnaire déjà chargé, ou null. */
    fun get(language: String): WordDictionary? = current?.takeIf { it.first == language }?.second

    /** Prépare [language] ; [onReady] est appelé sur le fil principal (jamais si le chargement échoue). */
    fun prepare(context: Context, language: String, onReady: () -> Unit) {
        val app = context.applicationContext
        executor.execute {
            try {
                load(app, language)
                Handler(Looper.getMainLooper()).post(onReady)
            } catch (_: IOException) {
                // Sans dictionnaire, le clavier fonctionne normalement, sans suggestions.
            }
        }
    }

    /** Chargement immédiat, à ne pas appeler sur le fil principal. */
    @Synchronized
    fun load(context: Context, language: String): WordDictionary {
        get(language)?.let { return it }
        val dictionary = context.assets.open("words_$language.tsv").bufferedReader().use { words ->
            context.assets.open("next_$language.tsv").bufferedReader().use { next -> WordDictionary.read(words, next) }
        }
        current = language to dictionary
        return dictionary
    }
}
