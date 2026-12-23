package com.tachionx.orma.sys

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.min

/** Knows when the screen is covered, as in a pocket, so that a touch there does not start or stop a timer. */
object Pocket : SensorEventListener {
    private var since = 0L        // when the sensor was covered; 0 while it is free
    /** A hand passing over the sensor is not a pocket: it has to stay covered for a moment. */
    val covered: Boolean get() = since != 0L && SystemClock.elapsedRealtime() - since > 700

    fun start(c: Context) { val m = c.getSystemService(Context.SENSOR_SERVICE) as SensorManager; m.getDefaultSensor(Sensor.TYPE_PROXIMITY)?.let { m.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) } }
    fun stop(c: Context) { (c.getSystemService(Context.SENSOR_SERVICE) as SensorManager).unregisterListener(this); since = 0 }
    override fun onSensorChanged(e: SensorEvent) { val near = e.values[0] < min(e.sensor.maximumRange, 5f); if (!near) since = 0 else if (since == 0L) since = SystemClock.elapsedRealtime() }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
}
