package app.emojirafale.keyboard.core

import android.os.Handler
import android.os.Looper

/**
 * Abstraction minimale d'une minuterie, pour pouvoir tester la logique de
 * répétition sans Android (voir `FakeScheduler` dans les tests).
 */
interface Scheduler {
    /** Exécute [task] après [delayMs] millisecondes. */
    fun schedule(delayMs: Long, task: Runnable)

    /** Annule [task] s'il n'a pas encore été exécuté. */
    fun cancel(task: Runnable)
}

/** Implémentation Android, basée sur un [Handler] du thread principal. */
class HandlerScheduler(
    private val handler: Handler = Handler(Looper.getMainLooper()),
) : Scheduler {
    override fun schedule(delayMs: Long, task: Runnable) {
        handler.postDelayed(task, delayMs)
    }

    override fun cancel(task: Runnable) {
        handler.removeCallbacks(task)
    }
}
