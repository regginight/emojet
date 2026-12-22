package app.emojet.keyboard.custom

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ImageSpan
import android.util.LruCache
import androidx.core.graphics.drawable.toDrawable
import java.io.File

/**
 * Emojis créés par l'utilisateur, gardés dans l'espace privé de l'application :
 * `<id>.png` (image 512 px), `<id>.json` (recette modifiable), `<id>.photo` (photo éventuelle).
 *
 * Dans le clavier (grille, récents…), un emoji créé circule sous forme de jeton `custom:<id>`,
 * là où les autres emojis sont leur propre texte.
 */
class CustomEmojiStore(context: Context) {

    private val context = context.applicationContext
    private val dir = File(this.context.filesDir, "my_emojis")

    /** Identifiants, du plus récent au plus ancien. */
    fun ids(): List<String> =
        dir.listFiles { f -> f.name.endsWith(".png") }.orEmpty()
            .map { it.name.removeSuffix(".png") }
            .sortedWith(compareByDescending<String> { it.length }.thenByDescending { it })

    fun tokens(): List<String> = ids().map { PREFIX + it }

    fun exists(id: String) = png(id).exists()

    fun recipe(id: String): EmojiRecipe? =
        runCatching { EmojiRecipe.fromJson(File(dir, "$id.json").readText()) }.getOrNull()

    fun photo(id: String): Bitmap? = File(dir, "$id.photo").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    /** Enregistre (ou remplace, si [id] est donné) un emoji. Renvoie son identifiant, ou null en cas d'échec. */
    fun save(recipe: EmojiRecipe, photo: Bitmap?, id: String? = null): String? = runCatching {
        dir.mkdirs()
        val target = id ?: newId()
        val keepPhoto = photo.takeIf { recipe.hasPhoto }
        val photoFile = File(dir, "$target.photo")
        if (keepPhoto == null) photoFile.delete()
        else photoFile.outputStream().use {
            if (keepPhoto.hasAlpha()) keepPhoto.compress(Bitmap.CompressFormat.PNG, 100, it)
            else keepPhoto.compress(Bitmap.CompressFormat.JPEG, 88, it)
        }
        File(dir, "$target.json").writeText(recipe.copy(hasPhoto = keepPhoto != null).toJson())
        // Le PNG en dernier : c'est lui qui rend l'emoji visible dans la liste.
        val temp = File(dir, "$target.tmp")
        temp.outputStream().use { EmojiComposer(context).render(recipe, keepPhoto, SIZE).compress(Bitmap.CompressFormat.PNG, 100, it) }
        check(temp.renameTo(png(target)))
        cache.remove(target)
        target
    }.getOrNull()

    fun duplicate(id: String): String? = recipe(id)?.let { save(it, photo(id)) }

    fun delete(id: String) {
        listOf("png", "json", "photo").forEach { File(dir, "$id.$it").delete() }
        cache.remove(id)
    }

    /** Image pleine taille (512 px), pour l'envoi. */
    fun fullImage(id: String): Bitmap? = BitmapFactory.decodeFile(png(id).path)

    /** Image réduite (128 px), gardée en mémoire, pour l'affichage. */
    fun thumbnail(id: String): Bitmap? = cache.get(id)
        ?: BitmapFactory.decodeFile(png(id).path, BitmapFactory.Options().apply { inSampleSize = 4 })?.also { cache.put(id, it) }

    /** Texte contenant l'image de l'emoji, haute de [sizePx] : affichable dans n'importe quel TextView. */
    fun asText(id: String, sizePx: Int): CharSequence {
        val image = thumbnail(id)?.toDrawable(context.resources) ?: return "▫"
        image.setBounds(0, 0, sizePx, sizePx)
        return SpannableString(OBJECT).apply {
            setSpan(ImageSpan(image, ImageSpan.ALIGN_BASELINE), 0, 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun png(id: String) = File(dir, "$id.png")

    private fun newId(): String {
        var candidate = System.currentTimeMillis()
        while (exists(candidate.toString())) candidate++
        return candidate.toString()
    }

    companion object {
        const val SIZE = 512
        private const val PREFIX = "custom:"
        private const val OBJECT = "\uFFFC"

        /** Case « ＋ » de l'onglet « Mes emojis » : ouvre l'éditeur au lieu d'écrire. */
        const val CREATE_TOKEN = "custom:+"

        // Partagée entre le clavier et les écrans de l'application (même processus).
        private val cache = LruCache<String, Bitmap>(120)

        /** Identifiant de l'emoji créé que désigne [token], ou null pour un emoji ordinaire. */
        fun idOf(token: String): String? =
            token.takeIf { it.startsWith(PREFIX) && it != CREATE_TOKEN }?.removePrefix(PREFIX)
    }
}
