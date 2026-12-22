package com.cosmicapex.ui.sky

import com.cosmicapex.astro.AimInfo
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.Landmark
import java.time.ZoneId

/**
 * The facts of one info box (the pinned object, or the one in the crosshair), rebuilt only when [FactsFreshness] says they are out of date or the
 * object is another one. Kept free of Android types so that the rules can be unit tested on the JVM; [build] is `AimFacts.build` in the app.
 */
class FactsCache(private val build: (Any, Ctx) -> AimInfo?) {
    var info: AimInfo? = null
        private set
    private var ref: Any? = null
    private var stamp: FactsStamp? = null
    private var wasAvailable = true

    fun clear() { info = null; ref = null; stamp = null }

    /** The facts for [target] at [ctx]; null (and the cache emptied) if there is no target. [nowMs] is a monotonic clock, and [zone] the one the facts' dates are in (the system's: `AimFacts.sun`). */
    fun get(target: Any?, ctx: Ctx, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): AimInfo? {
        if (target == null) { clear(); return null }
        val available = target !is Landmark || target.available(ctx)
        if (target == ref && available == wasAvailable && info != null && FactsFreshness.isFresh(stamp, ctx, nowMs, zone)) return info
        wasAvailable = available
        val fresh = build(target, ctx)
        // The box is laid out (every row measured) when it is a new object, which is costly. The same object with the same text keeps the old
        // one, and with it its layouts; anything that differs, or another object, is new.
        info = if (target == ref) keepIfSame(info, fresh) else fresh
        ref = target
        stamp = FactsFreshness.stamp(ctx, nowMs, zone)
        return info
    }

    private fun keepIfSame(old: AimInfo?, new: AimInfo?): AimInfo? =
        if (old != null && new != null && old.title == new.title && old.subtitle == new.subtitle && old.rows == new.rows &&
            old.source == new.source && old.color == new.color) old else new
}
