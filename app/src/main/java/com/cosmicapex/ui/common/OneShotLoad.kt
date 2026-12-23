package com.cosmicapex.ui.common

/**
 * Work that runs at most once, away from the UI thread: reading a bundled resource into something that can be drawn. A failure is final.
 * The result stays null, `onFailed` is called once, and a later [start] does not try again, because a bundled resource that could not be
 * read once cannot be read the next time either. Only an exception or running out of memory counts as a failure. Any other error is a bug
 * and still ends the app.
 *
 * The app keeps one load for the whole process (the map of the microwave background, the galaxy field), so that turning the phone, which makes
 * a new activity and new views, does not read the file again. A caller that comes while the work runs is told when it ends instead of the
 * caller before it: that one is the activity that has just gone. A caller that comes after the work has ended is told nothing, and finds the
 * [result] there (or, after a failure, already reported).
 *
 * [run] starts the work, in the app on a thread of its own. It is a parameter so that the tests can run the work on the calling thread.
 * Pure Kotlin, unit tested.
 */
class OneShotLoad<T : Any>(private val run: (Runnable) -> Unit) {
    private val lock = Any()
    private var started = false
    private var onReady: (() -> Unit)? = null      // whom to tell when the work ends: the latest caller while it runs
    private var onFailed: (() -> Unit)? = null

    /** What the work made, once it has succeeded; null before that and after a failure. */
    @Volatile var result: T? = null
        private set

    @Volatile var failed = false
        private set

    /**
     * Starts [work] the first time it is called; a later call starts nothing. [onReady] or [onFailed] is called on the work's thread, for the
     * latest call made before the work ended.
     */
    fun start(work: () -> T, onReady: () -> Unit, onFailed: () -> Unit) {
        synchronized(lock) {
            if (started) {
                if (result == null && !failed) { this.onReady = onReady; this.onFailed = onFailed }
                return
            }
            started = true; this.onReady = onReady; this.onFailed = onFailed
        }
        run(Runnable {
            val made = try { work() } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }
            val tell = synchronized(lock) {
                if (made == null) failed = true else result = made
                val who = if (made == null) this.onFailed else this.onReady
                this.onReady = null; this.onFailed = null
                who
            }
            tell?.invoke()
        })
    }
}
