package app.emojet.keyboard.style

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.graphics.get
import androidx.core.graphics.scale
import java.io.File

/**
 * Photo de fond du clavier : une copie réduite, gardée dans l'espace privé de l'application.
 * L'original n'est ni modifié ni relu ensuite ; aucune permission n'est nécessaire (Photo Picker).
 */
object WallpaperPhoto {

    private const val MAX_SIDE = 1440
    private var cached: Pair<Long, Bitmap>? = null

    private fun file(context: Context) = File(context.applicationContext.filesDir, "wallpaper/photo.jpg")

    /** Change à chaque nouvelle photo (0 = aucune) : sert à savoir s'il faut redessiner. */
    fun stamp(context: Context): Long = file(context).lastModified()

    /** Copie la photo choisie. Renvoie faux si elle est illisible. À appeler hors du thread principal. */
    fun import(context: Context, uri: Uri): Boolean {
        val bitmap = ImageImport.decode(context, uri, MAX_SIDE) ?: return false
        val target = file(context).apply { parentFile?.mkdirs() }
        val previous = target.lastModified()
        val temp = File(target.path + ".tmp")
        val written = runCatching {
            temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) } && temp.renameTo(target)
        }.getOrDefault(false)
        // Deux imports dans la même seconde : l'empreinte doit quand même changer.
        if (written && target.lastModified() == previous) target.setLastModified(previous + 1000)
        return written
    }

    @Synchronized
    fun load(context: Context): Bitmap? {
        val stamp = stamp(context)
        if (stamp == 0L) return null
        cached?.takeIf { it.first == stamp }?.let { return it.second }
        return BitmapFactory.decodeFile(file(context).path)?.also { cached = stamp to it }
    }

    /** Couleur moyenne de la photo (texte clair ou foncé par-dessus ?). */
    fun averageColor(context: Context): Int? = load(context)?.scale(1, 1)?.get(0, 0)

    @Synchronized
    fun delete(context: Context) {
        cached = null
        file(context).delete()
    }
}
