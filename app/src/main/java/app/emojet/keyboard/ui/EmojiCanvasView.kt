package app.emojet.keyboard.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import androidx.core.graphics.withTranslation
import app.emojet.keyboard.custom.EmojiComposer
import app.emojet.keyboard.custom.EmojiRecipe
import app.emojet.keyboard.custom.Stroke
import kotlin.math.abs
import kotlin.math.min

/** Grand aperçu de l'atelier. Selon [mode], le doigt dessine ou déplace / agrandit la photo. */
class EmojiCanvasView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    enum class Mode { VIEW, DRAW, PHOTO }

    interface Listener {
        /** Un trait vient d'être terminé. */
        fun onStroke(stroke: Stroke)
        /** La photo a été déplacée ou agrandie (appelé à la fin du geste). */
        fun onPhotoMoved(recipe: EmojiRecipe)
    }

    var listener: Listener? = null
    var mode = Mode.VIEW
    var penColor = 0xFF2D3436.toInt()
    var penWidth = 4f
    var eraser = false

    var photo: Bitmap? = null
        set(value) { field = value; invalidate() }
    var recipe = EmojiRecipe()
        set(value) { field = value; invalidate() }

    private val composer = EmojiComposer(context)
    private val points = ArrayList<Float>()
    private val checker = Paint()
    private var lastX = 0f
    private var lastY = 0f
    private var lastPointers = 0

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            recipe = recipe.copy(photoScale = (recipe.photoScale * detector.scaleFactor).coerceIn(0.3f, 6f))
            return true
        }
    })

    private val side: Float get() = min(width - paddingLeft - paddingRight, height - paddingTop - paddingBottom).toFloat().coerceAtLeast(1f)
    private val originX: Float get() = (width - side) / 2f
    private val originY: Float get() = (height - side) / 2f

    override fun onDraw(canvas: Canvas) = canvas.withTranslation(originX, originY) {
        // Damier : montre ce qui sera transparent.
        val cells = 12
        val cell = side / cells
        for (row in 0 until cells) for (column in 0 until cells) {
            checker.color = if ((row + column) % 2 == 0) 0xFFF4F4F4.toInt() else 0xFFE4E4E4.toInt()
            drawRect(column * cell, row * cell, (column + 1) * cell, (row + 1) * cell, checker)
        }
        val shown = if (points.isEmpty()) recipe else recipe.copy(strokes = recipe.strokes + currentStroke())
        composer.draw(this, side, shown, photo)
    }

    private fun currentStroke() = Stroke(penColor, penWidth, eraser, points.toList())

    @SuppressLint("ClickableViewAccessibility") // dessin au doigt : pas d'équivalent « clic »
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (mode == Mode.VIEW || (mode == Mode.PHOTO && photo == null)) return false
        parent?.requestDisallowInterceptTouchEvent(true)
        if (mode == Mode.DRAW) draw(event) else movePhoto(event)
        return true
    }

    private fun draw(event: MotionEvent) {
        fun add(x: Float, y: Float) {
            val ux = (x - originX) / side * EmojiComposer.UNIT
            val uy = (y - originY) / side * EmojiComposer.UNIT
            val n = points.size
            // Points trop proches ignorés : tracé plus lisse et recette plus légère.
            if (n >= 2 && abs(points[n - 2] - ux) + abs(points[n - 1] - uy) < 0.6f) return
            points += ux
            points += uy
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { points.clear(); add(event.x, event.y) }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.historySize) add(event.getHistoricalX(i), event.getHistoricalY(i))
                add(event.x, event.y)
            }
            MotionEvent.ACTION_UP -> {
                val stroke = currentStroke()
                points.clear()
                if (stroke.points.isNotEmpty()) listener?.onStroke(stroke)
            }
            MotionEvent.ACTION_CANCEL -> points.clear()
        }
        invalidate()
    }

    private fun movePhoto(event: MotionEvent) {
        scaleDetector.onTouchEvent(event)
        val n = event.pointerCount
        val x = (0 until n).sumOf { event.getX(it).toDouble() }.toFloat() / n
        val y = (0 until n).sumOf { event.getY(it).toDouble() }.toFloat() / n
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (n == lastPointers) {
                val limit = EmojiComposer.UNIT * 2.5f
                recipe = recipe.copy(
                    photoX = (recipe.photoX + (x - lastX) / side * EmojiComposer.UNIT).coerceIn(-limit, limit),
                    photoY = (recipe.photoY + (y - lastY) / side * EmojiComposer.UNIT).coerceIn(-limit, limit),
                )
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> listener?.onPhotoMoved(recipe)
        }
        lastX = x
        lastY = y
        lastPointers = n
    }
}
