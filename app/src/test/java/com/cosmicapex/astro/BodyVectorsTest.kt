package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyVectorsTest {
    private val ctx = Ctx(1_767_225_600_000L, 57.7, 11.9)

    @Test fun everyMotionHasABody() {
        // fails (with the id in the message) when a vector is added to Motions without an anchor here
        val all = BodyVectors.all(ctx)
        assertEquals(Motions.all.size, all.size)
        assertEquals(Motions.all.map { it.id }, all.map { it.motion.id })
    }

    @Test fun theBodiesAreTheRightOnes() {
        val a = BodyVectors.all(ctx).associateBy { it.motion.id }
        assertEquals(Anchor.EARTH, a.getValue("rot").anchor)
        assertEquals(Anchor.EARTH, a.getValue("orb").anchor)
        assertEquals(Anchor.EARTH, a.getValue("tot").anchor)
        for (id in listOf("apx", "gal", "cmb", "nose")) assertEquals(Anchor.SUN, a.getValue(id).anchor)
        for (id in listOf("lg", "vir", "void", "lss")) assertEquals(Anchor.LOCAL_GROUP, a.getValue(id).anchor)
        assertEquals(Anchor.GALAXY, a.getValue("mw").anchor)
        assertEquals(0.0, (a.getValue("mw").position - SpaceScene.galacticCentre).length, 1e-6)
        assertEquals(Anchor.ANDROMEDA, a.getValue("m31").anchor)
        assertEquals(0.0, (a.getValue("lg").position - SpaceScene.localGroupBarycentre).length, 1e-6)
    }

    /** Only the Milky Way's and the Local Group's motions, and the three parts of the Local Sheet's, are kept visible beyond the stars. */
    @Test fun onlyTheMilkyWayAndTheLocalGroupAreLargeScale() {
        val large = BodyVectors.all(ctx).filter { it.anchor.largeScale }.map { it.motion.id }.toSet()
        assertEquals(setOf("mw", "lg") + Motions.LOCAL_SHEET_PARTS, large)
    }

    /** Only the Earth's and the Sun's arrows are drawn as stubs near the solar system; the other bodies are far behind the scene there. */
    @Test fun onlyTheEarthAndTheSunAreInTheSolarSystem() {
        assertEquals(setOf(Anchor.EARTH, Anchor.SUN), Anchor.entries.filter { it.inSolarSystem }.toSet())
        for (a in Anchor.entries) assertTrue("$a", !(a.inSolarSystem && a.largeScale))
    }

    @Test fun theSpeedOfEveryVectorIsTheListedSpeed() {
        for (b in BodyVectors.all(ctx)) assertEquals(b.motion.id, b.motion.speedKmS(ctx), b.velocityKmS.length, 1e-9)
    }

    @Test fun andromedaMovesTowardsTheSun() {
        val m31 = BodyVectors.all(ctx).first { it.motion.id == "m31" }
        val towardsSun = (-m31.position).normalized()
        assertTrue((m31.velocityKmS.normalized() dot towardsSun) > 0.9999)
        assertEquals(301.0, m31.velocityKmS.length, 1e-9)
    }

    @Test fun theSkyDirectionsAreKeptForTheOthers() {
        for (b in BodyVectors.all(ctx)) if (b.motion.id != "m31")
            assertTrue(b.motion.id, (b.velocityKmS.normalized() dot b.motion.direction(ctx).normalized()) > 0.999999)
    }
}
