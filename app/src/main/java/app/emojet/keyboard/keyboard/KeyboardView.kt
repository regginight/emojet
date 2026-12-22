package app.emojet.keyboard.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper
import app.emojet.keyboard.R
import app.emojet.keyboard.core.HandlerScheduler
import app.emojet.keyboard.core.RepeatConfig
import app.emojet.keyboard.core.RepeatGestureController
import app.emojet.keyboard.style.ColorTools
import app.emojet.keyboard.style.KeyLook
import app.emojet.keyboard.style.KeyboardStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Vue qui dessine et gère une page du clavier (lettres ou symboles).
 *
 * Tout est dessiné à la main sur un [Canvas] (aucune vue enfant) : c'est la méthode la
 * plus rapide et la plus fluide pour un clavier. Fonctionnalités :
 * - disposition proportionnelle (les rangées courtes sont centrées) ;
 * - multi‑touch « roll‑over » : une 2e touche pressée valide immédiatement la 1re ;
 * - glisser d'une touche à l'autre avant de relever le doigt ;
 * - appui long sur une lettre → bulle d'accents (é, è, ê…) à choisir en glissant ;
 * - touche effacer à répétition (via [RepeatGestureController]) ;
 * - accessibilité TalkBack complète (chaque touche est un nœud virtuel).
 */
class KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    /** Évènements remontés au service de saisie. */
    interface Listener {
        /** Une touche a été validée. [text] = texte à insérer pour une touche caractère (majuscule appliquée). */
        fun onKey(key: Key, text: String?)

        /** Une variante (accent…) a été choisie dans la bulle. */
        fun onAlternate(text: String)

        /** Effacer un caractère (appelé en boucle tant que la touche reste appuyée). */
        fun onDelete()

        /** Appui long sur la barre d'espace. */
        fun onSpaceLongPress()

        /** Doigt posé sur une touche : retour haptique / sonore. */
        fun onKeyDownFeedback(key: Key)
    }

    var listener: Listener? = null

    var keyboardLayout: KeyboardLayout = KeyboardLayouts.AZERTY
        set(value) {
            if (field == value) return
            field = value
            cancelActive()
            requestLayout()
            computeKeyRects()
            accessibilityHelper.invalidateRoot()
            invalidate()
        }

    var shiftState: ShiftState = ShiftState.OFF
        set(value) {
            if (field == value) return
            field = value
            accessibilityHelper.invalidateRoot()
            invalidate()
        }

    var enterAction: EnterAction = EnterAction.NEW_LINE
        set(value) {
            field = value
            invalidate()
        }

    /** Apparence complète : couleurs, police, forme des touches… */
    var style: KeyboardStyle = KeyboardStyle()
        set(value) {
            field = value
            applyStyle()
            computeKeyRects()
            invalidate()
        }

    private val theme: KeyboardTheme get() = style.theme

    /**
     * Nombre de rangées servant à fixer la hauteur : avec la rangée de chiffres, les pages de
     * symboles (4 rangées) gardent ainsi la hauteur des lettres (5), sans « saut » de l'écran.
     */
    var heightInRows: Int = 0
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    /** Durée d'appui avant la bulle d'accents. */
    var alternatesDelayMs: Long = 300L

    /** Hauteur d'une rangée, en pixels. */
    var keyHeightPx: Int = dp(54f).toInt()
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    /** Texte discret affiché sur la barre d'espace (nom du clavier). */
    var spaceLabel: String = ""
        set(value) {
            field = value
            invalidate()
        }

    var locale: Locale = Locale.getDefault()

    // --- Géométrie -------------------------------------------------------------
    private val flatKeys = ArrayList<Key>()
    private val cellRects = ArrayList<RectF>()   // zones tactiles (sans marge)
    private val drawRects = ArrayList<RectF>()   // zones dessinées (avec marge)
    private val rowOfKey = ArrayList<Int>()
    private var hGap = dp(3f)
    private var vGap = dp(5f)
    private var corner = dp(7f)
    private val rowHeight: Float
        get() = (desiredHeight() - paddingTop - paddingBottom).toFloat() / keyboardLayout.rows.size

    // --- Peinture --------------------------------------------------------------
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE }
    private val tmpRect = RectF()

    private val icShift = drawable(R.drawable.ic_key_shift)
    private val icShiftOn = drawable(R.drawable.ic_key_shift_on)
    private val icCapsLock = drawable(R.drawable.ic_key_caps_lock)
    private val icDelete = drawable(R.drawable.ic_key_delete)
    private val icEmoji = drawable(R.drawable.ic_key_emoji)
    private val icReturn = drawable(R.drawable.ic_key_return)
    private val icSearch = drawable(R.drawable.ic_key_search)
    private val icSend = drawable(R.drawable.ic_key_send)
    private val icGo = drawable(R.drawable.ic_key_go)
    private val icDone = drawable(R.drawable.ic_key_done)

    // --- État tactile ----------------------------------------------------------
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activePointerId = INVALID_POINTER
    private var activeIndex = NO_KEY
    private var activeConsumed = false     // vrai si l'appui long a déjà agi (espace)
    private val longPressTask = Runnable { onLongPress() }

    private val deleteRepeat = RepeatGestureController(
        scheduler = HandlerScheduler(mainHandler),
        configProvider = { RepeatConfig.DELETE },
        fireOnPress = true,
        listener = object : RepeatGestureController.Listener {
            override fun onFire(count: Int) {
                listener?.onDelete()
            }
        },
    )

    // --- Bulle d'accents -------------------------------------------------------
    private var popupItems: List<String> = emptyList()
    private val popupRect = RectF()
    private var popupCellWidth = 0f
    private var popupSelected = 0

    private val accessibilityHelper = KeyAccessibilityHelper()

    init {
        ViewCompat.setAccessibilityDelegate(this, accessibilityHelper)
        isHapticFeedbackEnabled = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    // ===========================================================================
    // Mesure et disposition
    // ===========================================================================

    private fun applyStyle() {
        hGap = dp(style.gapDp / 2f)
        vGap = dp(style.gapDp * 5f / 6f)
        corner = dp(style.cornerDp.toFloat())
        strokePaint.strokeWidth = dp(1.4f)
        textPaint.typeface = style.font.typeface(context, style.bold)
        hintPaint.typeface = style.font.typeface(context)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(width, desiredHeight())
    }

    /** Hauteur que prendra la vue (utilisée pour dimensionner le panneau emoji à l'identique). */
    fun desiredHeight(): Int =
        max(keyboardLayout.rows.size, heightInRows) * keyHeightPx + paddingTop + paddingBottom

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeKeyRects()
    }

    private fun computeKeyRects() {
        flatKeys.clear(); cellRects.clear(); drawRects.clear(); rowOfKey.clear()
        val available = (width - paddingLeft - paddingRight).toFloat()
        if (available <= 0f) return
        val unit = available / KeyboardLayout.ROW_WEIGHT
        val rowHeight = rowHeight
        keyboardLayout.rows.forEachIndexed { r, row ->
            val rowWidth = row.sumOf { it.weight.toDouble() }.toFloat() * unit
            var x = paddingLeft + (available - rowWidth) / 2f
            val top = paddingTop + r * rowHeight
            row.forEach { key ->
                val w = key.weight * unit
                val cell = RectF(x, top, x + w, top + rowHeight)
                flatKeys += key
                cellRects += cell
                drawRects += RectF(cell.left + hGap, cell.top + vGap / 2f, cell.right - hGap, cell.bottom - vGap / 2f)
                rowOfKey += r
                x += w
            }
        }
        // Les touches aux extrémités d'une rangée centrée « captent » aussi la marge latérale.
        keyboardLayout.rows.indices.forEach { r ->
            val indices = rowOfKey.indices.filter { rowOfKey[it] == r }
            if (indices.isNotEmpty()) {
                cellRects[indices.first()].left = 0f
                cellRects[indices.last()].right = width.toFloat()
            }
        }
    }

    /** Index de la touche la plus proche du point (x, y) — jamais « aucune touche » dans la vue. */
    private fun keyIndexAt(x: Float, y: Float): Int {
        if (cellRects.isEmpty()) return NO_KEY
        val rowCount = keyboardLayout.rows.size
        val row = ((y - paddingTop) / rowHeight).toInt().coerceIn(0, rowCount - 1)
        var best = NO_KEY
        var bestDistance = Float.MAX_VALUE
        for (i in cellRects.indices) {
            if (rowOfKey[i] != row) continue
            val c = cellRects[i]
            if (x >= c.left && x < c.right) return i
            val d = min(abs(x - c.left), abs(x - c.right))
            if (d < bestDistance) { bestDistance = d; best = i }
        }
        return best
    }

    // ===========================================================================
    // Dessin
    // ===========================================================================

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(theme.background)
        if (drawRects.size != flatKeys.size || flatKeys.isEmpty()) computeKeyRects()
        for (i in flatKeys.indices) drawKey(canvas, i)
        if (popupItems.isNotEmpty()) drawPopup(canvas)
    }

    private fun drawKey(canvas: Canvas, i: Int) {
        val key = flatKeys[i]
        val rect = drawRects[i]
        val pressed = i == activeIndex && popupItems.isEmpty()
        val modifier = key.isModifier
        val isEnter = key.type == KeyType.ENTER

        val bg = when {
            isEnter -> if (pressed) theme.popupSelected else theme.accent
            key.type == KeyType.SHIFT && shiftState == ShiftState.LOCKED -> theme.accent
            modifier -> if (pressed) theme.modifierKeyPressed else theme.modifierKey
            else -> if (pressed) theme.keyPressed else theme.key
        }

        val highlighted = isEnter || (key.type == KeyType.SHIFT && shiftState == ShiftState.LOCKED)
        // Un arrondi plus grand que la demi-touche déformerait les coins.
        val radius = min(corner, min(rect.width(), rect.height()) / 2f)
        if (theme.shadow != Color.TRANSPARENT) {   // ombre portée discrète sous la touche
            shadowPaint.color = theme.shadow
            tmpRect.set(rect.left, rect.top + dp(1.2f), rect.right, rect.bottom + dp(1.2f))
            canvas.drawRoundRect(tmpRect, radius, radius, shadowPaint)
        }
        if (style.look == KeyLook.FILLED || pressed || highlighted) {
            keyPaint.color = bg
            canvas.drawRoundRect(rect, radius, radius, keyPaint)
        }
        if (style.look == KeyLook.OUTLINED && !highlighted) {
            strokePaint.color = ColorTools.withAlpha(theme.keyText, 0.45f)
            canvas.drawRoundRect(rect, radius, radius, strokePaint)
        }

        val fg = if (highlighted) theme.onAccent else theme.keyText
        val icon = iconFor(key)
        if (icon != null) {
            val size = (min(rect.height(), rect.width()) * 0.5f).toInt()
            val cx = rect.centerX().toInt()
            val cy = rect.centerY().toInt()
            icon.setBounds(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2)
            icon.setTint(fg)
            icon.draw(canvas)
            return
        }

        val shifted = shiftState.isShifted
        val label = when (key.type) {
            KeyType.SPACE -> spaceLabel
            else -> key.labelFor(shifted, locale)
        }
        if (label.isEmpty()) return
        val isLetterLike = key.type == KeyType.CHARACTER && label.length <= 2
        textPaint.color = if (key.type == KeyType.SPACE) theme.keyHint else fg
        textPaint.textSize = when {
            key.type == KeyType.SPACE -> keyHeightPx * 0.26f
            isLetterLike -> keyHeightPx * 0.44f
            else -> keyHeightPx * 0.30f
        }
        textPaint.textSize *= style.textScale
        textPaint.isFakeBoldText = key.isModifier
        // Police large (Pacifico, Orbitron…) ou texte long : on réduit plutôt que de déborder.
        val room = rect.width() - dp(4f)
        val measured = textPaint.measureText(label)
        if (measured > room && room > 0) textPaint.textSize *= room / measured
        val y = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, rect.centerX(), y, textPaint)

        // Petit indice en haut à droite : la touche cache des variantes (appui long).
        if (style.showHints && key.alternates.isNotEmpty() && key.type == KeyType.CHARACTER) {
            hintPaint.color = theme.keyHint
            hintPaint.textSize = keyHeightPx * 0.20f
            val hint = key.alternatesFor(shifted, locale).first()
            canvas.drawText(hint, rect.right - hintPaint.textSize * 0.75f, rect.top + hintPaint.textSize * 1.05f, hintPaint)
        }
    }

    private fun iconFor(key: Key): Drawable? = when (key.type) {
        KeyType.SHIFT -> when (shiftState) {
            ShiftState.OFF -> icShift
            ShiftState.ON -> icShiftOn
            ShiftState.LOCKED -> icCapsLock
        }
        KeyType.DELETE -> icDelete
        KeyType.EMOJI -> icEmoji
        KeyType.ENTER -> when (enterAction) {
            EnterAction.SEARCH -> icSearch
            EnterAction.SEND -> icSend
            EnterAction.GO, EnterAction.NEXT -> icGo
            EnterAction.DONE -> icDone
            EnterAction.PREVIOUS, EnterAction.NEW_LINE -> icReturn
        }
        else -> null
    }

    private fun drawPopup(canvas: Canvas) {
        shadowPaint.color = theme.shadow
        tmpRect.set(popupRect)
        tmpRect.offset(0f, dp(2f))
        val corner = min(corner, popupRect.height() / 2f)
        canvas.drawRoundRect(tmpRect, corner, corner, shadowPaint)
        keyPaint.color = theme.popupBackground
        canvas.drawRoundRect(popupRect, corner, corner, keyPaint)

        textPaint.textSize = keyHeightPx * 0.42f * style.textScale
        textPaint.isFakeBoldText = false
        popupItems.forEachIndexed { i, item ->
            val left = popupRect.left + i * popupCellWidth
            if (i == popupSelected) {
                keyPaint.color = theme.popupSelected
                tmpRect.set(left + dp(2f), popupRect.top + dp(2f), left + popupCellWidth - dp(2f), popupRect.bottom - dp(2f))
                canvas.drawRoundRect(tmpRect, corner, corner, keyPaint)
                textPaint.color = ColorTools.readableOn(theme.popupSelected)
            } else {
                textPaint.color = style.palette.keyText
            }
            val y = popupRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(item, left + popupCellWidth / 2f, y, textPaint)
        }
    }

    // ===========================================================================
    // Gestion tactile
    // ===========================================================================

    @SuppressLint("ClickableViewAccessibility") // l'accessibilité passe par KeyAccessibilityHelper
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startPointer(event.getPointerId(0), event.x, event.y)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                if (activePointerId == INVALID_POINTER) {
                    startPointer(event.getPointerId(idx), event.getX(idx), event.getY(idx))
                } else if (canRollOver()) {
                    // Frappe rapide à deux pouces : on valide la touche précédente tout de suite.
                    releaseActive()
                    startPointer(event.getPointerId(idx), event.getX(idx), event.getY(idx))
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val idx = event.findPointerIndex(activePointerId)
                if (idx >= 0) movePointer(event.getX(idx), event.getY(idx))
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == activePointerId) releaseActive()
            }
            MotionEvent.ACTION_UP -> {
                if (event.getPointerId(event.actionIndex) == activePointerId) releaseActive()
                performClick()
            }
            MotionEvent.ACTION_CANCEL -> cancelActive()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun canRollOver(): Boolean {
        val key = flatKeys.getOrNull(activeIndex) ?: return true
        return popupItems.isEmpty() && (key.type == KeyType.CHARACTER || key.type == KeyType.SPACE)
    }

    private fun startPointer(pointerId: Int, x: Float, y: Float) {
        val index = keyIndexAt(x, y)
        if (index == NO_KEY) return
        activePointerId = pointerId
        activeIndex = index
        activeConsumed = false
        val key = flatKeys[index]
        listener?.onKeyDownFeedback(key)
        when (key.type) {
            KeyType.DELETE -> deleteRepeat.press()
            KeyType.SHIFT -> {
                listener?.onKey(key, null)   // la majuscule réagit dès le contact
                activeConsumed = true
            }
            KeyType.CHARACTER -> if (key.alternates.isNotEmpty()) mainHandler.postDelayed(longPressTask, alternatesDelayMs)
            KeyType.SPACE -> mainHandler.postDelayed(longPressTask, SPACE_LONG_PRESS_MS)
            else -> Unit
        }
        invalidate()
    }

    private fun movePointer(x: Float, y: Float) {
        if (popupItems.isNotEmpty()) {
            val idx = ((x - popupRect.left) / popupCellWidth).toInt().coerceIn(0, popupItems.lastIndex)
            if (idx != popupSelected) {
                popupSelected = idx
                invalidate()
            }
            return
        }
        val current = flatKeys.getOrNull(activeIndex) ?: return
        if (current.type == KeyType.DELETE || current.type == KeyType.SHIFT || activeConsumed) return
        val newIndex = keyIndexAt(x, y)
        if (newIndex == NO_KEY || newIndex == activeIndex) return
        val newKey = flatKeys[newIndex]
        if (newKey.type == KeyType.DELETE || newKey.type == KeyType.SHIFT) return
        // Glissement vers une autre touche : c'est celle-ci qui sera validée au relâchement.
        mainHandler.removeCallbacks(longPressTask)
        activeIndex = newIndex
        if (newKey.type == KeyType.CHARACTER && newKey.alternates.isNotEmpty()) {
            mainHandler.postDelayed(longPressTask, alternatesDelayMs)
        }
        invalidate()
    }

    private fun onLongPress() {
        val key = flatKeys.getOrNull(activeIndex) ?: return
        when (key.type) {
            KeyType.CHARACTER -> showPopup(activeIndex, key)
            KeyType.SPACE -> {
                activeConsumed = true
                listener?.onSpaceLongPress()
                invalidate()
            }
            else -> Unit
        }
    }

    private fun showPopup(index: Int, key: Key) {
        val items = key.alternatesFor(shiftState.isShifted, locale)
        if (items.isEmpty()) return
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        val cell = cellRects[index]
        popupCellWidth = max(drawRects[index].width() + 2 * hGap, dp(36f))
        val totalWidth = popupCellWidth * items.size
        var left = cell.centerX() - totalWidth / 2f
        left = left.coerceIn(0f, max(0f, width - totalWidth))
        var top = cell.top - rowHeight
        if (top < 0f) top = 0f
        popupRect.set(left, top, left + totalWidth, top + rowHeight - vGap / 2f)
        popupItems = items
        popupSelected = 0
        accessibilityHelper.invalidateRoot()
        invalidate()
    }

    private fun releaseActive() {
        mainHandler.removeCallbacks(longPressTask)
        val key = flatKeys.getOrNull(activeIndex)
        if (popupItems.isNotEmpty()) {
            listener?.onAlternate(popupItems[popupSelected])
            popupItems = emptyList()
        } else if (key != null) {
            when (key.type) {
                KeyType.DELETE -> deleteRepeat.release()
                KeyType.SHIFT -> Unit
                else -> if (!activeConsumed) {
                    val text = if (key.type == KeyType.CHARACTER) key.outputFor(shiftState.isShifted, locale) else null
                    listener?.onKey(key, text)
                }
            }
        }
        resetPointer()
    }

    /** Annule le geste en cours sans rien écrire (fenêtre fermée, changement de page…). */
    fun cancelActive() {
        mainHandler.removeCallbacks(longPressTask)
        deleteRepeat.cancel()
        popupItems = emptyList()
        resetPointer()
    }

    private fun resetPointer() {
        activePointerId = INVALID_POINTER
        activeIndex = NO_KEY
        activeConsumed = false
        invalidate()
    }

    override fun onDetachedFromWindow() {
        cancelActive()
        super.onDetachedFromWindow()
    }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibilityHelper.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    // ===========================================================================
    // Accessibilité (TalkBack)
    // ===========================================================================

    private fun describe(key: Key): String = when (key.type) {
        KeyType.CHARACTER -> key.outputFor(shiftState.isShifted, locale)
        KeyType.SHIFT -> context.getString(
            when (shiftState) {
                ShiftState.OFF -> R.string.key_desc_shift
                ShiftState.ON -> R.string.key_desc_shift_on
                ShiftState.LOCKED -> R.string.key_desc_caps_lock
            },
        )
        KeyType.DELETE -> context.getString(R.string.key_desc_delete)
        KeyType.SPACE -> context.getString(R.string.key_desc_space)
        KeyType.ENTER -> context.getString(R.string.key_desc_enter)
        KeyType.TO_SYMBOLS -> context.getString(R.string.key_desc_symbols)
        KeyType.TO_SYMBOLS_2 -> context.getString(R.string.key_desc_symbols_2)
        KeyType.TO_LETTERS -> context.getString(R.string.key_desc_letters)
        KeyType.EMOJI -> context.getString(R.string.key_desc_emoji)
    }

    private inner class KeyAccessibilityHelper : ExploreByTouchHelper(this@KeyboardView) {
        override fun getVirtualViewAt(x: Float, y: Float): Int {
            val i = keyIndexAt(x, y)
            return if (i == NO_KEY) INVALID_ID else i
        }

        override fun getVisibleVirtualViews(virtualViewIds: MutableList<Int>) {
            flatKeys.indices.forEach { virtualViewIds.add(it) }
        }

        @Suppress("DEPRECATION") // setBoundsInParent reste obligatoire pour ExploreByTouchHelper
        override fun onPopulateNodeForVirtualView(virtualViewId: Int, node: AccessibilityNodeInfoCompat) {
            val key = flatKeys.getOrNull(virtualViewId)
            val rect = drawRects.getOrNull(virtualViewId)
            if (key == null || rect == null) {
                // Nœud obsolète : ExploreByTouchHelper exige néanmoins des bornes non vides.
                node.contentDescription = ""
                node.setBoundsInParent(android.graphics.Rect(0, 0, 1, 1))
                return
            }
            node.contentDescription = describe(key)
            node.className = "android.inputmethodservice.Keyboard\$Key"
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
            node.setBoundsInParent(
                android.graphics.Rect(rect.left.toInt(), rect.top.toInt(), rect.right.toInt(), rect.bottom.toInt()),
            )
        }

        override fun onPerformActionForVirtualView(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean {
            if (action != AccessibilityNodeInfoCompat.ACTION_CLICK) return false
            val key = flatKeys.getOrNull(virtualViewId) ?: return false
            when (key.type) {
                KeyType.DELETE -> listener?.onDelete()
                KeyType.CHARACTER -> listener?.onKey(key, key.outputFor(shiftState.isShifted, locale))
                else -> listener?.onKey(key, null)
            }
            return true
        }
    }

    // ===========================================================================
    // Utilitaires
    // ===========================================================================

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    private fun drawable(id: Int): Drawable =
        requireNotNull(ContextCompat.getDrawable(context, id)).mutate()

    companion object {
        private const val INVALID_POINTER = -1
        private const val NO_KEY = -1
        private const val SPACE_LONG_PRESS_MS = 600L
    }
}
