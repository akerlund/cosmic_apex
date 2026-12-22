package com.cosmicapex.ui.common

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Work that runs at most once, away from the UI thread: reading a bundled resource into something that can be drawn. A failure is final.
 * The result stays null, `onFailed` is called once, and a later [start] does not try again, because a bundled resource that could not be
 * read once cannot be read the next time either. Only an exception or running out of memory counts as a failure. Any other error is a bug
 * and still ends the app.
 *
 * [run] starts the work, in the app on a thread of its own. It is a parameter so that the tests can run the work on the calling thread.
 * Pure Kotlin, unit tested.
 */
class OneShotLoad<T : Any>(private val run: (Runnable) -> Unit) {
    private val started = AtomicBoolean(false)

    /** What the work made, once it has succeeded; null before that and after a failure. */
    @Volatile var result: T? = null
        private set

    @Volatile var failed = false
        private set

    /** Starts [work] the first time it is called and does nothing after that. [onReady] or [onFailed] is called on the work's thread. */
    fun start(work: () -> T, onReady: () -> Unit, onFailed: () -> Unit) {
        if (!started.compareAndSet(false, true)) return
        run(Runnable {
            val made = try { work() } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }
            if (made == null) { failed = true; onFailed() } else { result = made; onReady() }
        })
    }
}
