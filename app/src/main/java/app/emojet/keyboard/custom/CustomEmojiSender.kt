package app.emojet.keyboard.custom

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import app.emojet.keyboard.R
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Envoi d'un emoji créé. Il n'existe pas dans Unicode : aucune application ne pourrait
 * l'afficher comme du texte. Il part donc comme IMAGE, par le mécanisme standard d'Android pour
 * les claviers (`commitContent`), dans les applications qui l'acceptent ; sinon, partage ou copie.
 */
class CustomEmojiSender(private val context: Context) {

    private val store = CustomEmojiStore(context)

    /** Format à envoyer au champ [info], ou null s'il n'accepte pas d'image. */
    fun formatFor(info: EditorInfo?): Format? =
        info?.let { pickFormat(EditorInfoCompat.getContentMimeTypes(it).asList()) }

    /** Insère [count] exemplaires dans le champ. Renvoie faux si l'application les refuse. */
    fun commit(connection: InputConnection, info: EditorInfo, id: String, count: Int): Boolean {
        val format = formatFor(info) ?: return false
        val uri = prepare(id, count, format) ?: return false
        var flags = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            flags = InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION
        } else {
            info.packageName?.let { context.grantUriPermission(it, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        val label = context.getString(R.string.custom_emoji_description)
        val content = InputContentInfoCompat(uri, ClipDescription(label, arrayOf(format.mime)), null)
        return InputConnectionCompat.commitContent(connection, info, content, flags, null)
    }

    fun shareIntent(id: String, count: Int): Intent? {
        val uri = prepare(id, count, Format.PNG) ?: return null
        val send = Intent(Intent.ACTION_SEND).apply {
            type = Format.PNG.mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun copy(id: String, count: Int): Boolean {
        val uri = prepare(id, count, Format.PNG) ?: return false
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val label = context.getString(R.string.custom_emoji_description)
        clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver, label, uri))
        return true
    }

    /** Écrit l'image à envoyer dans le cache et renvoie son adresse partageable. */
    private fun prepare(id: String, count: Int, format: Format): Uri? = runCatching {
        val emoji = store.fullImage(id) ?: return null
        val image = compose(emoji, count, square = format == Format.STICKER)
        val dir = File(context.cacheDir, SHARED_DIR).apply { mkdirs() }
        cleanUp(dir)
        // Nom unique : l'application réceptrice peut lire l'image bien après l'envoi suivant.
        val file = File(dir, "emoji_${System.currentTimeMillis()}_$count.${format.extension}")
        file.writeBytes(if (format == Format.STICKER) webpUnderLimit(image) else png(image))
        FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file)
    }.getOrNull()

    private fun cleanUp(dir: File) {
        val limit = System.currentTimeMillis() - KEEP_MS
        dir.listFiles()?.filter { it.lastModified() < limit }?.forEach { it.delete() }
    }

    private fun png(image: Bitmap) = ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    /** Sticker : 512 × 512 et moins de 100 Ko, d'où la qualité dégressive. */
    @Suppress("DEPRECATION") // WEBP_LOSSY n'existe qu'à partir d'Android 11
    private fun webpUnderLimit(image: Bitmap): ByteArray {
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        var data = ByteArray(0)
        for (quality in intArrayOf(90, 75, 55, 35, 15)) {
            data = ByteArrayOutputStream().also { image.compress(format, quality, it) }.toByteArray()
            if (data.size < STICKER_MAX_BYTES) break
        }
        return data
    }

    enum class Format(val mime: String, val extension: String) {
        /** Type annoncé par WhatsApp pour recevoir de vrais stickers. */
        STICKER("image/webp.wasticker", "webp"),
        PNG("image/png", "png"),
    }

    companion object {
        const val AUTHORITY_SUFFIX = ".files"
        private const val SHARED_DIR = "shared"
        private const val KEEP_MS = 24 * 60 * 60 * 1000L
        private const val STICKER_MAX_BYTES = 100 * 1024

        /** Au-delà, chaque exemplaire serait trop petit pour être reconnu dans l'image. */
        const val MAX_COPIES = 900

        fun pickFormat(accepted: List<String>): Format? = when {
            Format.STICKER.mime in accepted -> Format.STICKER
            accepted.any { ClipDescription.compareMimeTypes(Format.PNG.mime, it) } -> Format.PNG
            else -> null
        }

        /** Colonnes et lignes d'une rafale de [count] exemplaires : une ligne jusqu'à 4, puis un pavé. */
        fun grid(count: Int, square: Boolean): Pair<Int, Int> {
            val columns = if (count <= 4 && !square) count else ceil(sqrt(count * if (square) 1.0 else 1.5)).toInt()
            return columns to (count + columns - 1) / columns
        }

        /** Une image contenant [count] fois l'emoji. */
        fun compose(emoji: Bitmap, count: Int, square: Boolean): Bitmap {
            val n = count.coerceIn(1, MAX_COPIES)
            if (n == 1) return emoji
            val (columns, rows) = grid(n, square)
            val width = if (square) CustomEmojiStore.SIZE else min(columns * 256, 1080)
            val cell = width / columns.toFloat()
            val height = if (square) width else (rows * cell).toInt()
            val out = createBitmap(width, height)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val target = RectF()
            val top = (height - rows * cell) / 2f
            repeat(n) { i ->
                val x = (i % columns) * cell
                val y = top + (i / columns) * cell
                target.set(x, y, x + cell, y + cell)
                canvas.drawBitmap(emoji, null, target, paint)
            }
            return out
        }
    }
}
