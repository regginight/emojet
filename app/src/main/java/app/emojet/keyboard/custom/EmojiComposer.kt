package app.emojet.keyboard.custom

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import app.emojet.keyboard.style.ColorTools
import app.emojet.keyboard.style.KeyboardFont
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Dessine une [EmojiRecipe]. Tous les éléments sont des dessins originaux, tracés dans un repère
 * de 100 × 100 puis mis à l'échelle : la même recette donne la vignette de l'éditeur (56 dp)
 * et l'image envoyée (512 px).
 */
class EmojiComposer(context: Context) {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val pen = Paint(line)
    private val clear = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = KeyboardFont.BANGERS.typeface(context)
        strokeJoin = Paint.Join.ROUND
    }
    private val rect = RectF()

    fun render(recipe: EmojiRecipe, photo: Bitmap?, size: Int): Bitmap =
        createBitmap(size, size).also { draw(Canvas(it), size.toFloat(), recipe, photo) }

    fun draw(canvas: Canvas, size: Float, recipe: EmojiRecipe, photo: Bitmap?) = canvas.withSave {
        scale(size / UNIT, size / UNIT)
        drawFace(this, recipe, photo)
        // Visage : placé et réduit selon la forme (une étoile a moins de place qu'un rond).
        val area = faceArea(recipe.shape)
        withTranslation(50f, area.centerY) {
            scale(area.scale, area.scale)
            translate(-50f, -50f)
            drawBehindEyes(this, recipe.extras)
            drawEyes(this, recipe.eyes, recipe.eyeScale)
            drawBrows(this, recipe.brows)
            if (Extra.BEARD in recipe.extras) drawBeard(this)
            drawMouth(this, recipe.mouth, recipe.mouthScale)
            drawAccessories(this, recipe.extras)
        }
        drawHats(this, recipe.extras, area)
        drawStrokes(this, recipe.strokes)
        drawText(this, recipe)
    }

    private class FaceArea(val centerY: Float, val scale: Float, val top: Float)

    private fun faceArea(shape: FaceShape) = when (shape) {
        FaceShape.CIRCLE, FaceShape.SQUIRCLE, FaceShape.NONE -> FaceArea(52f, 1f, 10f)
        FaceShape.CAT -> FaceArea(57f, 0.92f, 20f)
        FaceShape.BEAR -> FaceArea(56f, 0.92f, 18f)
        FaceShape.BUNNY -> FaceArea(65f, 0.76f, 36f)
        FaceShape.HEART -> FaceArea(47f, 0.88f, 20f)
        FaceShape.STAR -> FaceArea(55f, 0.68f, 10f)
        FaceShape.GHOST -> FaceArea(46f, 0.88f, 8f)
        FaceShape.CLOUD -> FaceArea(57f, 0.86f, 20f)
        FaceShape.FLOWER -> FaceArea(50f, 0.68f, 12f)
        FaceShape.DROP -> FaceArea(62f, 0.80f, 24f)
        FaceShape.ALIEN -> FaceArea(47f, 0.88f, 8f)
    }

    // --- Forme -------------------------------------------------------------------

    private fun shapePath(shape: FaceShape): Path = Path().apply {
        when (shape) {
            FaceShape.CIRCLE -> addCircle(50f, 51f, 42f, CW)
            FaceShape.SQUIRCLE -> addRoundRect(RectF(9f, 10f, 91f, 92f), 27f, 27f, CW)
            FaceShape.CAT -> {
                addCircle(50f, 57f, 38f, CW)
                union(Path().apply { moveTo(15f, 50f); quadTo(11f, 18f, 17f, 11f); quadTo(26f, 11f, 46f, 26f); close() })
                union(Path().apply { moveTo(85f, 50f); quadTo(89f, 18f, 83f, 11f); quadTo(74f, 11f, 54f, 26f); close() })
            }
            FaceShape.BEAR -> {
                addCircle(50f, 56f, 38f, CW)
                union(Path().apply { addCircle(20f, 25f, 14f, CW) })
                union(Path().apply { addCircle(80f, 25f, 14f, CW) })
            }
            FaceShape.BUNNY -> {
                addCircle(50f, 65f, 31f, CW)
                union(Path().apply { addOval(RectF(24f, 3f, 43f, 52f), CW) })
                union(Path().apply { addOval(RectF(57f, 3f, 76f, 52f), CW) })
            }
            FaceShape.HEART -> set(heart(50f, 52f, 44f))
            FaceShape.STAR -> set(star(50f, 53f, 47f, 0.60f, rounded = true))
            FaceShape.GHOST -> {
                moveTo(12f, 90f)
                lineTo(12f, 46f)
                cubicTo(12f, -4f, 88f, -4f, 88f, 46f)
                lineTo(88f, 90f)
                quadTo(78f, 100f, 69f, 88f)
                quadTo(59f, 100f, 50f, 88f)
                quadTo(41f, 100f, 31f, 88f)
                quadTo(22f, 100f, 12f, 90f)
                close()
            }
            FaceShape.CLOUD -> {
                addRoundRect(RectF(6f, 46f, 94f, 86f), 20f, 20f, CW)
                union(Path().apply { addCircle(33f, 42f, 21f, CW) })
                union(Path().apply { addCircle(60f, 37f, 26f, CW) })
            }
            FaceShape.FLOWER -> {
                addCircle(50f, 50f, 30f, CW)
                for (i in 0 until 8) {
                    val a = i * PI / 4
                    union(Path().apply { addCircle(50f + (31 * cos(a)).toFloat(), 50f + (31 * sin(a)).toFloat(), 14f, CW) })
                }
            }
            FaceShape.DROP -> {
                moveTo(50f, 4f)
                cubicTo(58f, 24f, 85f, 40f, 85f, 62f)
                cubicTo(85f, 106f, 15f, 106f, 15f, 62f)
                cubicTo(15f, 40f, 42f, 24f, 50f, 4f)
                close()
            }
            FaceShape.ALIEN -> {
                moveTo(50f, 96f)
                cubicTo(24f, 88f, 9f, 62f, 9f, 42f)
                cubicTo(9f, -6f, 91f, -6f, 91f, 42f)
                cubicTo(91f, 62f, 76f, 88f, 50f, 96f)
                close()
            }
            FaceShape.NONE -> Unit
        }
    }

    private fun drawFace(canvas: Canvas, recipe: EmojiRecipe, photo: Bitmap?) {
        val path = shapePath(recipe.shape)
        val showPhoto = recipe.hasPhoto && photo != null
        if (recipe.shape == FaceShape.NONE) {
            if (showPhoto) drawPhoto(canvas, photo, recipe)
            return
        }
        fill.shader = RadialGradient(
            36f, 28f, 78f,
            intArrayOf(ColorTools.lighten(recipe.color, 0.38f), recipe.color, ColorTools.darken(recipe.color, 0.16f)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawPath(path, fill)
        fill.shader = null
        if (showPhoto) {
            canvas.withSave {
                clipPath(path)
                drawPhoto(this, photo, recipe)
            }
        } else {
            drawInnerEars(canvas, recipe)
        }
        line.color = ColorTools.darken(recipe.color, 0.30f)
        line.strokeWidth = if (showPhoto) 3f else 1.6f
        canvas.drawPath(path, line)
    }

    private fun drawInnerEars(canvas: Canvas, recipe: EmojiRecipe) {
        fill.color = ColorTools.blend(recipe.color, 0xFFFF8FA3.toInt(), 0.6f)
        when (recipe.shape) {
            FaceShape.CAT -> {
                canvas.drawPath(polygon(20f, 34f, 20f, 18f, 34f, 25f), fill)
                canvas.drawPath(polygon(80f, 34f, 80f, 18f, 66f, 25f), fill)
            }
            FaceShape.BEAR -> { canvas.drawCircle(20f, 24f, 7f, fill); canvas.drawCircle(80f, 24f, 7f, fill) }
            FaceShape.BUNNY -> { canvas.drawOval(29f, 10f, 38f, 38f, fill); canvas.drawOval(62f, 10f, 71f, 38f, fill) }
            else -> Unit
        }
    }

    /** Photo couvrant le carré, agrandie et déplacée selon la recette. */
    private fun drawPhoto(canvas: Canvas, photo: Bitmap, recipe: EmojiRecipe) {
        val base = max(UNIT / photo.width, UNIT / photo.height) * recipe.photoScale
        val matrix = Matrix().apply {
            setScale(base, base)
            postTranslate(
                (UNIT - photo.width * base) / 2f + recipe.photoX,
                (UNIT - photo.height * base) / 2f + recipe.photoY,
            )
        }
        fill.color = Color.BLACK
        canvas.drawBitmap(photo, matrix, fill)
    }

    // --- Yeux ----------------------------------------------------------------------

    private fun drawEyes(canvas: Canvas, eyes: Eyes, scale: Float) {
        if (eyes == Eyes.NONE) return
        if (eyes == Eyes.CYCLOPS) {
            canvas.withTranslation(50f, 40f) { scale(scale * 1.5f, scale * 1.5f); bigEye(this, 0f) }
            return
        }
        for (side in intArrayOf(-1, 1)) {
            canvas.withTranslation(50f + side * 16f, 41f) {
                scale(scale, scale)
                drawEye(this, eyes, side)
            }
        }
    }

    private fun drawEye(canvas: Canvas, eyes: Eyes, side: Int) {
        ink(3.2f)
        when (eyes) {
            Eyes.DOTS -> dotEye(canvas)
            Eyes.BIG -> bigEye(canvas, -side * 1.5f)
            Eyes.HAPPY -> canvas.drawArc(-7f, -4f, 7f, 10f, 200f, 140f, false, line)
            Eyes.SLEEPY -> canvas.drawArc(-7f, -8f, 7f, 5f, 20f, 140f, false, line)
            Eyes.WINK -> if (side < 0) dotEye(canvas) else canvas.drawArc(-7f, -3f, 7f, 9f, 200f, 140f, false, line)
            Eyes.HEARTS -> { fill.color = RED; canvas.drawPath(heart(0f, 0f, 9.5f), fill) }
            Eyes.STARS -> {
                fill.color = 0xFFFFE066.toInt()
                val star = star(0f, 0f, 10.5f, 0.45f)
                canvas.drawPath(star, fill)
                line.strokeWidth = 1.2f
                line.color = 0xFFE67E22.toInt()
                canvas.drawPath(star, line)
            }
            Eyes.CROSSES -> { canvas.drawLine(-5f, -5f, 5f, 5f, line); canvas.drawLine(5f, -5f, -5f, 5f, line) }
            Eyes.TEARY -> {
                bigEye(canvas, 0f, pupil = 7f)
                fill.color = 0xCC74C7FF.toInt()
                canvas.withSave { clipRect(-9f, 4f, 9f, 9f); drawCircle(0f, 0f, 8.6f, fill) }
            }
            Eyes.KITTY -> {
                fill.color = 0xFF9BE564.toInt()
                canvas.drawOval(-8f, -7f, 8f, 7f, fill)
                fill.color = INK
                canvas.drawOval(-2f, -6.5f, 2f, 6.5f, fill)
                fill.color = Color.WHITE
                canvas.drawCircle(-2.6f, -3f, 1.5f, fill)
            }
            Eyes.ROBOT -> {
                fill.color = INK
                canvas.drawRoundRect(-8f, -7f, 8f, 7f, 3f, 3f, fill)
                fill.color = 0xFF4DEBFF.toInt()
                canvas.drawRoundRect(-5f, -4f, 5f, 4f, 1.5f, 1.5f, fill)
            }
            Eyes.MONEY -> {
                fill.color = 0xFF1E9E4A.toInt()
                line.color = fill.color
                line.strokeWidth = 2.6f
                canvas.drawArc(-4.5f, -7f, 4.5f, 0.5f, -30f, -240f, false, line)
                canvas.drawArc(-4.5f, 0f, 4.5f, 7.5f, 150f, -240f, false, line)
                canvas.drawLine(0f, -10f, 0f, 10.5f, line)
            }
            Eyes.DIZZY -> {
                line.strokeWidth = 1.9f
                val spiral = Path()
                for (i in 0..40) {
                    val a = i * 0.36
                    val r = i * 0.2
                    val x = (r * cos(a)).toFloat() * side
                    val y = (r * sin(a)).toFloat()
                    if (i == 0) spiral.moveTo(x, y) else spiral.lineTo(x, y)
                }
                canvas.drawPath(spiral, line)
            }
            Eyes.CYCLOPS, Eyes.NONE -> Unit
        }
    }

    private fun dotEye(canvas: Canvas) {
        fill.color = INK
        canvas.drawOval(-4.6f, -6.6f, 4.6f, 6.6f, fill)
        fill.color = Color.WHITE
        canvas.drawCircle(-1.4f, -2.8f, 1.6f, fill)
    }

    private fun bigEye(canvas: Canvas, look: Float, pupil: Float = 5.2f) {
        fill.color = Color.WHITE
        canvas.drawCircle(0f, 0f, 9f, fill)
        line.strokeWidth = 1f
        line.color = 0x55000000
        canvas.drawCircle(0f, 0f, 9f, line)
        fill.color = INK
        canvas.drawCircle(look, 0.6f, pupil, fill)
        fill.color = Color.WHITE
        canvas.drawCircle(look - pupil * 0.35f, -pupil * 0.35f, pupil * 0.32f, fill)
    }

    private fun drawBrows(canvas: Canvas, brows: Brows) {
        if (brows == Brows.NONE) return
        ink(3f)
        for (side in intArrayOf(-1, 1)) {
            val inner = 50f + side * 9f
            val outer = 50f + side * 24f
            when (brows) {
                Brows.RAISED -> canvas.drawArc(min(inner, outer), 22f, max(inner, outer), 34f, 200f, 140f, false, line)
                Brows.ANGRY -> canvas.drawLine(inner, 32f, outer, 25f, line)
                Brows.SAD -> canvas.drawLine(inner, 24f, outer, 30f, line)
                Brows.FLAT -> canvas.drawLine(inner, 28f, outer, 28f, line)
                Brows.ONE_UP ->
                    if (side < 0) canvas.drawLine(inner, 31f, outer, 30f, line)
                    else canvas.drawArc(inner, 17f, outer, 31f, 200f, 140f, false, line)
                Brows.NONE -> Unit
            }
        }
    }

    // --- Bouche --------------------------------------------------------------------

    private fun drawMouth(canvas: Canvas, mouth: Mouth, scale: Float) = canvas.withTranslation(50f, 67f) {
        scale(scale, scale)
        ink(3.2f)
        when (mouth) {
            Mouth.SMILE -> drawArc(-16f, -16f, 16f, 10f, 25f, 130f, false, line)
            Mouth.LAUGH -> openSmile(this, 19f, 17f, teeth = true)
            Mouth.GRIN -> openSmile(this, 15f, 11f, teeth = false)
            Mouth.SMIRK -> drawPath(Path().apply { moveTo(-9f, 2f); quadTo(5f, 6f, 14f, -5f) }, line)
            Mouth.TONGUE -> {
                fill.color = TONGUE
                drawRoundRect(-6f, 1f, 7f, 15f, 6.5f, 6.5f, fill)
                line.strokeWidth = 1.2f
                line.color = ColorTools.darken(TONGUE, 0.25f)
                drawLine(0.5f, 3f, 0.5f, 10f, line)
                ink(3.2f)
                drawArc(-16f, -14f, 16f, 6f, 20f, 140f, false, line)
            }
            Mouth.KISS -> {
                fill.color = 0xFFE0355B.toInt()
                drawPath(Path().apply {
                    moveTo(-8f, 0f); quadTo(-3f, -7f, 0f, -3.5f); quadTo(3f, -7f, 8f, 0f); quadTo(0f, 10f, -8f, 0f); close()
                }, fill)
                line.strokeWidth = 1.2f
                line.color = 0xFF8E1B38.toInt()
                drawLine(-7f, 0f, 7f, 0f, line)
            }
            Mouth.OPEN -> {
                fill.color = INSIDE
                drawOval(-7.5f, -7f, 7.5f, 11f, fill)
                fill.color = TONGUE
                withSave { clipPath(Path().apply { addOval(-7.5f, -7f, 7.5f, 11f, CW) }); drawCircle(0f, 12f, 7f, fill) }
            }
            Mouth.FLAT -> drawLine(-12f, 1f, 12f, 1f, line)
            Mouth.SAD -> drawArc(-14f, -1f, 14f, 21f, 205f, 130f, false, line)
            Mouth.WAVY -> drawPath(Path().apply {
                moveTo(-15f, 2f); quadTo(-10f, -6f, -5f, 1f); quadTo(0f, 8f, 5f, 1f); quadTo(10f, -6f, 15f, 2f)
            }, line)
            Mouth.TEETH -> {
                fill.color = Color.WHITE
                drawRoundRect(-15f, -6f, 15f, 8f, 5f, 5f, fill)
                line.strokeWidth = 1.6f
                drawLine(-15f, 1f, 15f, 1f, line)
                for (x in intArrayOf(-9, -3, 3, 9)) drawLine(x.toFloat(), -6f, x.toFloat(), 8f, line)
                line.strokeWidth = 2.4f
                drawRoundRect(-15f, -6f, 15f, 8f, 5f, 5f, line)
            }
            Mouth.VAMPIRE -> {
                fill.color = Color.WHITE
                drawPath(polygon(-11f, 1f, -4f, 3.2f, -7f, 12f), fill)
                drawPath(polygon(11f, 1f, 4f, 3.2f, 7f, 12f), fill)
                drawArc(-16f, -16f, 16f, 5f, 20f, 140f, false, line)
            }
            Mouth.CAT -> {
                fill.color = 0xFFE58CA0.toInt()
                drawPath(polygon(-3.6f, -8f, 3.6f, -8f, 0f, -4f), fill)
                drawPath(Path().apply { moveTo(-13f, -2f); quadTo(-8f, 8f, 0f, -3f); quadTo(8f, 8f, 13f, -2f) }, line)
            }
            Mouth.NONE -> Unit
        }
    }

    private fun openSmile(canvas: Canvas, halfWidth: Float, depth: Float, teeth: Boolean) {
        val mouth = Path().apply {
            moveTo(-halfWidth, -6f)
            quadTo(0f, -2f, halfWidth, -6f)
            cubicTo(halfWidth, depth, -halfWidth, depth, -halfWidth, -6f)
            close()
        }
        fill.color = INSIDE
        canvas.drawPath(mouth, fill)
        canvas.withSave {
            clipPath(mouth)
            fill.color = TONGUE
            drawOval(-halfWidth * 0.6f, depth * 0.28f, halfWidth * 0.6f, depth * 1.3f, fill)
            if (teeth) {
                fill.color = Color.WHITE
                drawRect(-halfWidth, -8f, halfWidth, -0.8f, fill)
            }
        }
    }

    // --- Accessoires --------------------------------------------------------------

    private fun drawBehindEyes(canvas: Canvas, extras: Set<Extra>) {
        if (Extra.BLUSH in extras) {
            fill.color = 0x88FF5C7A.toInt()
            canvas.drawOval(15f, 50f, 31f, 60f, fill)
            canvas.drawOval(69f, 50f, 85f, 60f, fill)
        }
        if (Extra.FRECKLES in extras) {
            fill.color = 0x998D5524.toInt()
            for ((x, y) in listOf(22f to 53f, 27f to 57f, 21f to 59f, 32f to 53f)) {
                canvas.drawCircle(x, y, 1.4f, fill)
                canvas.drawCircle(100 - x, y, 1.4f, fill)
            }
        }
    }

    private fun drawBeard(canvas: Canvas) {
        fill.color = HAIR
        canvas.drawPath(Path().apply {
            moveTo(14f, 52f)
            quadTo(28f, 62f, 50f, 58f)
            quadTo(72f, 62f, 86f, 52f)
            cubicTo(86f, 104f, 14f, 104f, 14f, 52f)
            close()
        }, fill)
        // Contour clair derrière la bouche, sinon noir sur brun.
        fill.color = 0xFFEFC9A8.toInt()
        canvas.drawOval(29f, 58f, 71f, 82f, fill)
    }

    private fun drawAccessories(canvas: Canvas, extras: Set<Extra>) {
        if (Extra.TEARS in extras) {
            for (x in floatArrayOf(30f, 70f)) drop(canvas, x, 60f, 6f)
        }
        if (Extra.SWEAT in extras) drop(canvas, 84f, 28f, 6f)
        if (Extra.MUSTACHE in extras) {
            fill.color = HAIR
            canvas.drawPath(Path().apply {
                moveTo(50f, 56f)
                cubicTo(44f, 50f, 34f, 53f, 30f, 60f)
                cubicTo(27f, 64f, 23f, 63f, 21f, 60f)
                cubicTo(24f, 72f, 44f, 70f, 50f, 61f)
                cubicTo(56f, 70f, 76f, 72f, 79f, 60f)
                cubicTo(77f, 63f, 73f, 64f, 70f, 60f)
                cubicTo(66f, 53f, 56f, 50f, 50f, 56f)
                close()
            }, fill)
        }
        if (Extra.GLASSES in extras) {
            fill.color = 0x40FFFFFF
            ink(2.8f)
            for (x in floatArrayOf(34f, 66f)) {
                canvas.drawCircle(x, 41f, 12.5f, fill)
                canvas.drawCircle(x, 41f, 12.5f, line)
            }
            canvas.drawArc(45f, 36f, 55f, 44f, 200f, 140f, false, line)
            canvas.drawLine(21f, 39f, 11f, 36f, line)
            canvas.drawLine(79f, 39f, 89f, 36f, line)
        }
        if (Extra.SUNGLASSES in extras) {
            fill.color = INK
            canvas.drawPath(Path().apply {
                moveTo(12f, 31f); lineTo(88f, 31f); lineTo(87f, 38f)
                cubicTo(84f, 58f, 57f, 58f, 54f, 39f)
                quadTo(50f, 35f, 46f, 39f)
                cubicTo(43f, 58f, 16f, 58f, 13f, 38f)
                close()
            }, fill)
            line.color = 0x66FFFFFF
            line.strokeWidth = 2.4f
            canvas.drawLine(22f, 45f, 30f, 36f, line)
            canvas.drawLine(63f, 45f, 71f, 36f, line)
        }
    }

    private fun drop(canvas: Canvas, x: Float, y: Float, r: Float) {
        fill.color = 0xFF5BC0FF.toInt()
        canvas.drawPath(Path().apply {
            moveTo(x, y - r * 1.7f)
            cubicTo(x + r * 0.5f, y - r * 0.6f, x + r, y - r * 0.2f, x + r, y + r * 0.4f)
            cubicTo(x + r, y + r * 1.7f, x - r, y + r * 1.7f, x - r, y + r * 0.4f)
            cubicTo(x - r, y - r * 0.2f, x - r * 0.5f, y - r * 0.6f, x, y - r * 1.7f)
            close()
        }, fill)
        fill.color = 0xAAFFFFFF.toInt()
        canvas.drawCircle(x - r * 0.35f, y + r * 0.35f, r * 0.28f, fill)
    }

    /** Accessoires posés sur la tête : suivent le sommet de chaque forme. */
    private fun drawHats(canvas: Canvas, extras: Set<Extra>, area: FaceArea) = canvas.withTranslation(0f, area.top) {
        if (Extra.HEADPHONES in extras) {
            line.color = 0xFF2D3436.toInt()
            line.strokeWidth = 5f
            drawArc(9f, -4f, 91f, 78f, 190f, 160f, false, line)
            fill.color = 0xFFE84393.toInt()
            drawRoundRect(2f, 28f, 16f, 54f, 6f, 6f, fill)
            drawRoundRect(84f, 28f, 98f, 54f, 6f, 6f, fill)
        }
        if (Extra.HORNS in extras) {
            fill.color = 0xFFC0392B.toInt()
            drawPath(Path().apply { moveTo(18f, 16f); quadTo(6f, 6f, 10f, -8f); quadTo(18f, 2f, 34f, 5f); close() }, fill)
            drawPath(Path().apply { moveTo(82f, 16f); quadTo(94f, 6f, 90f, -8f); quadTo(82f, 2f, 66f, 5f); close() }, fill)
        }
        if (Extra.HALO in extras) {
            line.color = 0xFFFFD54A.toInt()
            line.strokeWidth = 4f
            drawOval(28f, -8f, 72f, 5f, line)
        }
        if (Extra.CROWN in extras) {
            fill.color = 0xFFFFC312.toInt()
            drawPath(polygon(26f, 13f, 21f, -8f, 36f, 2f, 50f, -9f, 64f, 2f, 79f, -8f, 74f, 13f), fill)
            line.color = 0xFFCC8E00.toInt()
            line.strokeWidth = 1.6f
            drawPath(polygon(26f, 13f, 21f, -8f, 36f, 2f, 50f, -9f, 64f, 2f, 79f, -8f, 74f, 13f), line)
            fill.color = RED; drawCircle(50f, 6f, 3f, fill)
            fill.color = 0xFF3498DB.toInt(); drawCircle(36f, 8f, 2.2f, fill); drawCircle(64f, 8f, 2.2f, fill)
        }
        if (Extra.PARTY_HAT in extras) {
            fill.color = 0xFF6C5CE7.toInt()
            drawPath(Path().apply { moveTo(32f, 14f); lineTo(52f, -8f); lineTo(70f, 12f); quadTo(50f, 20f, 32f, 14f); close() }, fill)
            fill.color = 0xFFFDCB6E.toInt()
            drawCircle(47f, 4f, 2.3f, fill); drawCircle(57f, 7f, 2.3f, fill); drawCircle(43f, 12f, 2.3f, fill)
            fill.color = 0xFFFF7675.toInt()
            drawCircle(52f, -6f, 4f, fill)
        }
        if (Extra.TOP_HAT in extras) {
            fill.color = 0xFF2D3436.toInt()
            drawRoundRect(30f, -10f, 70f, 12f, 3f, 3f, fill)
            drawRoundRect(17f, 9f, 83f, 16f, 3.5f, 3.5f, fill)
            fill.color = RED
            drawRect(30f, 3f, 70f, 9f, fill)
        }
        if (Extra.SANTA_HAT in extras) {
            fill.color = 0xFFD63031.toInt()
            drawPath(Path().apply { moveTo(16f, 17f); cubicTo(26f, -18f, 70f, -14f, 88f, 20f); lineTo(76f, 16f); close() }, fill)
            fill.color = Color.WHITE
            drawRoundRect(11f, 10f, 80f, 21f, 5.5f, 5.5f, fill)
            drawCircle(89f, 22f, 6.5f, fill)
            line.color = 0x33000000
            line.strokeWidth = 1f
            drawRoundRect(11f, 10f, 80f, 21f, 5.5f, 5.5f, line)
            drawCircle(89f, 22f, 6.5f, line)
        }
        if (Extra.BOW in extras) {
            fill.color = 0xFFFF4D8D.toInt()
            drawPath(Path().apply { moveTo(74f, 8f); quadTo(56f, -7f, 56f, 6f); quadTo(56f, 20f, 74f, 8f); close() }, fill)
            drawPath(Path().apply { moveTo(74f, 8f); quadTo(92f, -7f, 92f, 6f); quadTo(92f, 20f, 74f, 8f); close() }, fill)
            fill.color = 0xFFC2185B.toInt()
            drawCircle(74f, 7.5f, 4f, fill)
        }
        if (Extra.FLOWER in extras) {
            fill.color = 0xFFFF9FF3.toInt()
            for (i in 0 until 5) {
                val a = i * 2 * PI / 5 - PI / 2
                drawCircle(24f + (6.5 * cos(a)).toFloat(), 9f + (6.5 * sin(a)).toFloat(), 5f, fill)
            }
            fill.color = 0xFFFFD32A.toInt()
            drawCircle(24f, 9f, 4f, fill)
        }
    }

    // --- Dessin libre et texte --------------------------------------------------------

    private fun drawStrokes(canvas: Canvas, strokes: List<Stroke>) {
        if (strokes.isEmpty()) return
        // Calque séparé : la gomme n'efface que le dessin, jamais le visage.
        val layer = canvas.saveLayer(0f, 0f, UNIT, UNIT, null)
        strokes.forEach { drawStroke(canvas, it) }
        canvas.restoreToCount(layer)
    }

    private fun drawStroke(canvas: Canvas, stroke: Stroke) {
        val p = stroke.points
        if (p.size < 2) return
        pen.color = stroke.color
        pen.strokeWidth = stroke.width
        pen.xfermode = if (stroke.eraser) clear else null
        val path = Path().apply {
            moveTo(p[0], p[1])
            if (p.size < 4) lineTo(p[0] + 0.01f, p[1])   // simple point
            var i = 2
            while (i + 1 < p.size) {   // courbe passant par le milieu de chaque segment : trait lissé
                quadTo(p[i - 2], p[i - 1], (p[i - 2] + p[i]) / 2f, (p[i - 1] + p[i + 1]) / 2f)
                i += 2
            }
            if (p.size >= 4) lineTo(p[p.size - 2], p[p.size - 1])
        }
        canvas.drawPath(path, pen)
    }

    private fun drawText(canvas: Canvas, recipe: EmojiRecipe) {
        val text = recipe.text.trim()
        if (text.isEmpty()) return
        textPaint.style = Paint.Style.FILL
        textPaint.textSize = 26f
        val width = textPaint.measureText(text)
        if (width > 90f) textPaint.textSize *= 90f / width
        val y = 97f - textPaint.descent() * 0.6f
        textPaint.style = Paint.Style.STROKE
        textPaint.strokeWidth = textPaint.textSize * 0.22f
        textPaint.color = ColorTools.readableOn(recipe.textColor)
        canvas.drawText(text, 50f, y, textPaint)
        textPaint.style = Paint.Style.FILL
        textPaint.color = recipe.textColor
        canvas.drawText(text, 50f, y, textPaint)
    }

    // --- Tracés de base ------------------------------------------------------------

    private fun ink(width: Float) {
        line.color = INK
        line.strokeWidth = width
    }

    private fun Path.union(other: Path) { op(other, Path.Op.UNION) }

    private fun polygon(vararg p: Float) = Path().apply {
        moveTo(p[0], p[1])
        for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1])
        close()
    }

    private fun heart(cx: Float, cy: Float, r: Float) = Path().apply {
        moveTo(cx, cy + r * 0.92f)
        cubicTo(cx - r * 1.9f, cy - r * 0.35f, cx - r * 0.75f, cy - r * 1.5f, cx, cy - r * 0.48f)
        cubicTo(cx + r * 0.75f, cy - r * 1.5f, cx + r * 1.9f, cy - r * 0.35f, cx, cy + r * 0.92f)
        close()
    }

    private fun star(cx: Float, cy: Float, r: Float, inner: Float, rounded: Boolean = false) = Path().apply {
        val points = (0 until 10).map { i ->
            val radius = if (i % 2 == 0) r else r * inner
            val a = i * PI / 5 - PI / 2
            (cx + radius * cos(a)).toFloat() to (cy + radius * sin(a)).toFloat()
        }
        if (!rounded) {
            points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }
        } else {   // sommets arrondis : courbe de milieu en milieu
            points.indices.forEach { i ->
                val (x, y) = points[i]
                val (px, py) = points[(i + 9) % 10]
                val (nx, ny) = points[(i + 1) % 10]
                val t = if (i % 2 == 0) 0.32f else 0.2f
                val sx = x + (px - x) * t; val sy = y + (py - y) * t
                if (i == 0) moveTo(sx, sy) else lineTo(sx, sy)
                quadTo(x, y, x + (nx - x) * t, y + (ny - y) * t)
            }
        }
        close()
    }

    companion object {
        const val UNIT = 100f
        private val CW = Path.Direction.CW
        private const val INK = 0xFF3B2314.toInt()
        private const val INSIDE = 0xFF6B1D2A.toInt()
        private const val TONGUE = 0xFFFF6B81.toInt()
        private const val RED = 0xFFE8304A.toInt()
        private const val HAIR = 0xFF5D3A22.toInt()
    }
}
