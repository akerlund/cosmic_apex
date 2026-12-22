package com.cosmicapex.astro

import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Distances from redshift in the flat ΛCDM model of Planck 2018 Results VI (arXiv:1807.06209), Table 2, TT,TE,EE+lowE+lensing+BAO:
 * H₀ = 67.66 km/s/Mpc, Ωm = 0.3111. Radiation is neglected (it changes the distance by less than 0.01 % at z < 0.3).
 * [comovingMpc] is the distance today that the Landmarks cards and the Space view use, of a redshift in the CMB frame ([cmbFrameZ]).
 */
object Cosmology {
    const val H0 = 67.66
    const val OMEGA_M = 0.3111

    /** Comoving distance to redshift [z] in megaparsecs, by Simpson's rule. */
    fun comovingMpc(z: Double, steps: Int = 2000): Double {
        if (z <= 0.0) return 0.0
        val n = if (steps % 2 == 0) steps else steps + 1
        val h = z / n
        fun f(x: Double) = 1.0 / sqrt(OMEGA_M * (1 + x).pow(3.0) + (1 - OMEGA_M))
        var sum = f(0.0) + f(z)
        for (i in 1 until n) sum += f(i * h) * (if (i % 2 == 1) 4.0 else 2.0)
        return SpaceUnits.C_KM_S / H0 * sum * h / 3.0
    }

    fun comovingLy(z: Double) = comovingMpc(z) * SpaceUnits.LY_PER_MPC

    private val cmbApex = Astro.fromGalactic(Motions.CMB_L, Motions.CMB_B)

    /**
     * The CMB-frame redshift of an object with the heliocentric redshift [zHelio] (as NED gives it) in the equatorial direction [dir], a
     * unit vector. Carr & Davis 2021 (arXiv:2102.06874), eq. 2: (1 + z_helio) = (1 + z_CMB)(1 + z_Sun), where z_Sun is the special-relativistic
     * Doppler shift of the Sun's velocity towards the CMB dipole (Planck 2018, [Motions.CMB_SPEED]) projected on the line of sight, negative
     * towards the apex. The galaxy field is made with the same correction (tools/make_galaxy_field.py, `cmb_frame_z`), so the structures
     * sit among its galaxies. The additive v_CMB = v_helio + 369.82 cos α is short by z_CMB · z_Sun.
     */
    fun cmbFrameZ(zHelio: Double, dir: Vec3): Double {
        val beta = Motions.CMB_SPEED / SpaceUnits.C_KM_S * (dir dot cmbApex)
        val zSun = sqrt((1 - beta) / (1 + beta)) - 1
        return (1 + zHelio) / (1 + zSun) - 1
    }
}
