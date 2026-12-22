package app.emojet.keyboard.style

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.core.graphics.scale
import kotlin.math.max

/** Lecture d'une image choisie par l'utilisateur, réduite et remise à l'endroit. */
internal object ImageImport {

    /** Image dont le plus grand côté ne dépasse pas [maxSide], ou null si elle est illisible. */
    fun decode(context: Context, uri: Uri, maxSide: Int): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) decodeModern(context, uri, maxSide)
        else decodeLegacy(context, uri, maxSide)
    } catch (_: Exception) {
        null   // fichier corrompu, format inconnu, accès révoqué…
    } catch (_: OutOfMemoryError) {
        null
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.P)
    private fun decodeModern(context: Context, uri: Uri, maxSide: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE   // dessinable sur un Canvas logiciel
            val side = max(info.size.width, info.size.height)
            if (side > maxSide) {
                val f = maxSide.toFloat() / side
                decoder.setTargetSize(max(1, (info.size.width * f).toInt()), max(1, (info.size.height * f).toInt()))
            }
        }

    // android.media.ExifInterface suffit pour lire l'orientation d'une photo sur Android 7 et 8.
    @SuppressLint("ExifInterface")
    private fun decodeLegacy(context: Context, uri: Uri, maxSide: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        var bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val side = max(bitmap.width, bitmap.height)
        if (side > maxSide) {
            val f = maxSide.toFloat() / side
            bitmap = bitmap.scale(max(1, (bitmap.width * f).toInt()), max(1, (bitmap.height * f).toInt()))
        }
        // Valeurs normalisées EXIF : 6 = tournée de 90°, 3 = 180°, 8 = 270°.
        val angle = resolver.openInputStream(uri)?.use {
            when (android.media.ExifInterface(it).getAttributeInt("Orientation", 1)) {
                6 -> 90f
                3 -> 180f
                8 -> 270f
                else -> 0f
            }
        } ?: 0f
        if (angle == 0f) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(angle) }, true)
    }
}
