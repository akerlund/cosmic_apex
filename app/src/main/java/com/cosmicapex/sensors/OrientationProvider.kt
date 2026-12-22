package com.cosmicapex.sensors

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.cosmicapex.astro.Vec3

/**
 * The phone's orientation in local ENU coordinates (x east, y geographic north, z up).
 *
 * Uses TYPE_ROTATION_VECTOR (Android's own fusion of accelerometer, gyro and magnetometer).
 * If it is missing we fall back to TYPE_GEOMAGNETIC_ROTATION_VECTOR (no gyro, more noise).
 * Magnetic north is corrected to geographic north with the declination from the WMM via GeomagneticField.
 */
class OrientationProvider(
    private val sm: SensorManager,
    /** The display's rotation in quarter turns (`Surface.ROTATION_*`), read for every event because it changes while the app is running. */
    private val displayRotation: () -> Int = { 0 },
) : SensorEventListener {

    /** The screen's right direction, up direction and viewing direction (out through the back) in ENU. */
    data class Pose(val right: Vec3, val up: Vec3, val forward: Vec3)

    interface Listener {
        fun onPose(pose: Pose)
        fun onAccuracy(accuracy: Int)
    }

    var listener: Listener? = null
    var declinationDeg = 0.0
        private set

    private val rotSensor: Sensor? =
        sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sm.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
    private val magSensor: Sensor? = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    val available get() = rotSensor != null

    private val r = FloatArray(9)
    private var fwd: Vec3? = null
    private var up: Vec3? = null
    private var lastRotation = 0

    /**
     * Smoothing: 0 = no new data, 1 = no smoothing. It is applied once per sensor event, so how quickly the view follows the phone depends on the
     * event rate (about 50 Hz at `SENSOR_DELAY_GAME`): at 0.25 the view has covered 90 % of a turn after about 8 events, 0.16 s.
     */
    var smoothing = 0.25

    fun updateLocation(latDeg: Double, lonDeg: Double, altM: Double = 0.0) {
        declinationDeg = GeomagneticField(
            latDeg.toFloat(), lonDeg.toFloat(), altM.toFloat(), System.currentTimeMillis(),
        ).declination.toDouble()
    }

    /** Returns false if the rotation sensor could not be started (missing, or the system refused the registration): then no poses will come. */
    fun start(): Boolean {
        val rot = rotSensor ?: return false
        if (!sm.registerListener(this, rot, SensorManager.SENSOR_DELAY_GAME)) { sm.unregisterListener(this); return false }
        // the magnetometer is only listened to for its accuracy callbacks (the calibration warning), so the slow rate is enough
        magSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        return true
    }

    fun stop() {
        sm.unregisterListener(this)
        fwd = null; up = null
    }

    override fun onSensorChanged(e: SensorEvent) {
        if (e.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) return
        SensorManager.getRotationMatrixFromVector(r, e.values)
        // R is row-major: its columns are the device axes in world coordinates (x east, y magnetic north, z up).
        val rotation = displayRotation() and 3
        if (rotation != lastRotation) { fwd = null; up = null; lastRotation = rotation }   // the smoothed pose belongs to the old screen axes
        val (upM, fwdM) = PoseMath.upAndForward(r, rotation)

        val f = PoseMath.toTrueNorth(fwdM, declinationDeg)
        val u = PoseMath.toTrueNorth(upM, declinationDeg)

        val a = smoothing
        val sf = fwd?.let { (it * (1 - a) + f * a).normalized() } ?: f
        val su = up?.let { (it * (1 - a) + u * a).normalized() } ?: u
        // Gram–Schmidt so that the basis stays orthonormal after smoothing.
        val uo = (su - sf * (su dot sf)).normalized()
        fwd = sf; up = uo
        // Right = forward × up (device x = y × z, and z = −forward).
        listener?.onPose(Pose(right = (sf cross uo).normalized(), up = uo, forward = sf))
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD) listener?.onAccuracy(accuracy)
    }
}
