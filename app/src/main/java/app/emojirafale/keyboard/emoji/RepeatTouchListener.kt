package app.emojirafale.keyboard.emoji

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import app.emojirafale.keyboard.core.HandlerScheduler
import app.emojirafale.keyboard.core.RepeatConfig
import app.emojirafale.keyboard.core.RepeatGestureController
import kotlin.math.hypot

/**
 * Adaptateur [View.OnTouchListener] → [RepeatGestureController].
 *
 * Posé sur chaque emoji (grille, barre rapide) et sur la touche « effacer » du panneau.
 * - appui court : 1 frappe au relâchement ;
 * - appui long : rafale tant que le doigt reste posé ;
 * - glissement avant la rafale : c'est un défilement, rien n'est écrit ;
 * - pendant la rafale, le parent (RecyclerView, HorizontalScrollView) n'a plus le droit
 *   d'intercepter le geste, pour que la rafale ne soit pas coupée par un léger mouvement.
 */
class RepeatTouchListener(
    configProvider: () -> RepeatConfig,
    fireOnPress: Boolean,
    private val callbacks: Callbacks,
) : View.OnTouchListener {

    interface Callbacks {
        fun onFire(view: View, count: Int)
        fun onRepeatStart(view: View) {}
        fun onLimitReached(view: View, count: Int) {}
        fun onGestureEnd(view: View, total: Int, wasRepeating: Boolean) {}
    }

    private var currentView: View? = null
    private var downX = 0f
    private var downY = 0f

    private val controller = RepeatGestureController(
        scheduler = HandlerScheduler(),
        configProvider = configProvider,
        fireOnPress = fireOnPress,
        listener = object : RepeatGestureController.Listener {
            override fun onFire(count: Int) {
                currentView?.let { callbacks.onFire(it, count) }
            }

            override fun onRepeatStart() {
                currentView?.let {
                    it.parent?.requestDisallowInterceptTouchEvent(true)
                    callbacks.onRepeatStart(it)
                }
            }

            override fun onLimitReached(count: Int) {
                currentView?.let { callbacks.onLimitReached(it, count) }
            }

            override fun onGestureEnd(total: Int, wasRepeating: Boolean) {
                val v = currentView ?: return
                v.isPressed = false
                callbacks.onGestureEnd(v, total, wasRepeating)
                currentView = null
            }
        },
    )

    @SuppressLint("ClickableViewAccessibility") // le clic accessibilité est géré par setOnClickListener côté adaptateur
    override fun onTouch(v: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                controller.cancel()
                currentView = v
                downX = event.rawX
                downY = event.rawY
                v.isPressed = true
                controller.press()
            }
            MotionEvent.ACTION_MOVE -> {
                val slop = ViewConfiguration.get(v.context).scaledTouchSlop
                if (hypot(event.rawX - downX, event.rawY - downY) > slop) {
                    controller.moveBeyondSlop()
                    if (controller.state == RepeatGestureController.State.IDLE) v.isPressed = false
                }
            }
            MotionEvent.ACTION_UP -> controller.release()
            MotionEvent.ACTION_CANCEL -> controller.cancel()
        }
        return true
    }

    /** À appeler quand le clavier se ferme, pour couper net une rafale en cours. */
    fun cancel() = controller.cancel()
}
