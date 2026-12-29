package app.emojet.keyboard.fresco

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Grille où l'on peint au doigt. Un trait commencé sur une case déjà peinte avec le même emoji efface.
 */
@SuppressLint("ViewConstructor") // créé uniquement par le code
class FrescoCanvasView(context: Context) : View(context) {

    var fresco = Fresco(Fresco.COLUMNS, Fresco.ROWS)
        set(value) { field = value; invalidate() }
    var filler: String = "⬜"
        set(value) { field = value; invalidate() }
    var brush: String = "❤️"

    /** Un trait commence : l'appelant garde l'état précédent pour « Annuler ». */
    var onStrokeStart: () -> Unit = {}

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private var erasing = false
    private var lastX = 0f
    private var lastY = 0f

    private val cell get() = min(width.toFloat() / fresco.columns, height.toFloat() / fresco.rows)
    private val left get() = (width - cell * fresco.columns) / 2
    private val top get() = 0f   // la place libre, en bas, reçoit les messages

    override fun onDraw(canvas: Canvas) {
        paint.textSize = cell * 0.78f
        val baseline = (paint.descent() + paint.ascent()) / 2
        for (r in 0 until fresco.rows) for (c in 0 until fresco.columns) {
            canvas.drawText(fresco[c, r] ?: filler, left + (c + 0.5f) * cell, top + (r + 0.5f) * cell - baseline, paint)
        }
    }

    @SuppressLint("ClickableViewAccessibility") // dessin au doigt ; les modèles et le mot géant sont accessibles
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (cell <= 0f) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                onStrokeStart()
                val c = column(event.x)
                val r = row(event.y)
                erasing = c in 0 until fresco.columns && r in 0 until fresco.rows && fresco[c, r] == brush
                lastX = event.x
                lastY = event.y
                paintTo(event.x, event.y)
            }
            MotionEvent.ACTION_MOVE -> {
                for (h in 0 until event.historySize) paintTo(event.getHistoricalX(h), event.getHistoricalY(h))
                paintTo(event.x, event.y)
            }
        }
        return true
    }

    private fun column(x: Float) = Math.floor(((x - left) / cell).toDouble()).toInt()
    private fun row(y: Float) = Math.floor(((y - top) / cell).toDouble()).toInt()

    /** Peint toutes les cases traversées depuis la dernière position : un geste rapide ne laisse pas de trous. */
    private fun paintTo(x: Float, y: Float) {
        val steps = max(1, ceil(max(abs(x - lastX), abs(y - lastY)) / (cell / 2)).toInt())
        for (i in 1..steps) {
            fresco[column(lastX + (x - lastX) * i / steps), row(lastY + (y - lastY) * i / steps)] = if (erasing) null else brush
        }
        lastX = x
        lastY = y
        invalidate()
    }
}
