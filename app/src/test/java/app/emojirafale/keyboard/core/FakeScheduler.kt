package app.emojirafale.keyboard.core

/** Minuterie virtuelle : le temps n'avance que lorsque le test appelle [advanceBy]. */
class FakeScheduler : Scheduler {
    private data class Task(val at: Long, val seq: Long, val task: Runnable)

    var now = 0L
        private set
    private var seq = 0L
    private val tasks = mutableListOf<Task>()

    override fun schedule(delayMs: Long, task: Runnable) {
        tasks += Task(now + delayMs, seq++, task)
    }

    override fun cancel(task: Runnable) {
        tasks.removeAll { it.task === task }
    }

    fun advanceBy(ms: Long) {
        val target = now + ms
        while (true) {
            val next = tasks.filter { it.at <= target }.minWithOrNull(compareBy({ it.at }, { it.seq })) ?: break
            tasks.remove(next)
            now = next.at
            next.task.run()
        }
        now = target
    }

    val pending: Int get() = tasks.size
}
