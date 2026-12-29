package com.cosmicapex.astro

/**
 * The body that a motion vector belongs to: where its arrow starts in the Space view. [inSolarSystem] marks the Earth and the Sun, whose
 * arrows are drawn as stubs near the solar system. [largeScale] marks the motions of the Milky Way and the Local Group as a whole, the ones
 * the views beyond the stars are about: they are drawn there even when they would be stubs to scale, and not nearer in, where they would
 * start far behind the scene (see [com.cosmicapex.ui.space.ArrowTime.drawsStub]).
 */
enum class Anchor(val label: String, val inSolarSystem: Boolean = false, val largeScale: Boolean = false) {
    EARTH("Earth", inSolarSystem = true), SUN("the Sun", inSolarSystem = true),
    GALAXY("the Milky Way's centre", largeScale = true), LOCAL_GROUP("the Local Group's barycentre", largeScale = true),
    ANDROMEDA("Andromeda"),
}

/** A motion as the Space view draws it: the body, the body's position (light-years) and its velocity (km/s), both in equatorial J2000 axes. */
class BodyVector(val motion: MotionVector, val anchor: Anchor, val position: Vec3, val velocityKmS: Vec3)

/**
 * Turns the list of motions into arrows that start at the bodies that move.
 *  - rotation, orbit and the total belong to Earth; the solar-apex, galactic, CMB and heliosphere-nose motions belong to the Sun;
 *  - the Milky Way's own motion relative to the CMB (derived, see [Motions]) belongs to the galactic centre;
 *  - the Local Group's motion relative to the CMB belongs to the Local Group's barycentre (the midpoint between the Milky Way and Andromeda),
 *    and so do the three parts of the Local Sheet's motion ([Motions.LOCAL_SHEET_PARTS]), as the Local Group moves with the Local Sheet;
 *  - Andromeda's motion is the velocity of Andromeda relative to the Sun. In the Sky view the marker is the direction *to* Andromeda,
 *    but Andromeda moves towards us, so the velocity points the other way: from Andromeda to the Sun.
 */
object BodyVectors {
    fun anchorOf(id: String): Anchor = when (id) {
        "rot", "orb", "tot" -> Anchor.EARTH
        "apx", "gal", "cmb", "nose" -> Anchor.SUN
        "mw" -> Anchor.GALAXY
        "lg", "vir", "void", "lss" -> Anchor.LOCAL_GROUP
        "m31" -> Anchor.ANDROMEDA
        else -> throw IllegalArgumentException("no body for the motion '$id'")
    }

    fun position(a: Anchor, ctx: Ctx): Vec3 = when (a) {
        Anchor.EARTH -> SpaceScene.earth(ctx.epochMillis)
        Anchor.SUN -> SpaceScene.ORIGIN
        Anchor.GALAXY -> SpaceScene.galacticCentre
        Anchor.LOCAL_GROUP -> SpaceScene.localGroupBarycentre
        Anchor.ANDROMEDA -> SpaceScene.andromeda
    }

    fun velocity(v: MotionVector, ctx: Ctx): Vec3 {
        val dir = v.direction(ctx).normalized()
        // Andromeda's speed in the list is the rate at which it approaches; the arrow shows where it is going: towards the Sun.
        val d = if (v.id == "m31") -dir else dir
        return d * v.speedKmS(ctx)
    }

    fun all(ctx: Ctx): List<BodyVector> = Motions.all.map {
        val a = anchorOf(it.id)
        BodyVector(it, a, position(a, ctx), velocity(it, ctx))
    }
}
