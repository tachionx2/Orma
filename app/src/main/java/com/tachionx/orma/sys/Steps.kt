package com.tachionx.orma.sys

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.fitness.FitnessLocal
import com.google.android.gms.fitness.LocalRecordingClient
import com.google.android.gms.fitness.data.LocalDataType
import com.google.android.gms.fitness.data.LocalField
import com.google.android.gms.fitness.request.LocalDataReadRequest
import com.tachionx.orma.core.HourSteps
import com.tachionx.orma.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.max

/**
 * Steps without a permanent notification. Android's Recording API counts in the background and is read in
 * five-minute slices; while the app is open the step sensor adds the live steps on top.
 * Phones without up-to-date Google Play services fall back to the sensor alone.
 */
object Steps : SensorEventListener {
    private const val SLICE = 5L
    private const val BRISK = 130 * SLICE.toInt()          // steps in a slice that mean running or a very fast walk
    var live by mutableIntStateOf(0); private set           // steps not yet in the database
    private var base = -1; private var count = -1

    fun allowed(c: Context) = Build.VERSION.SDK_INT < 29 || ContextCompat.checkSelfPermission(c, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    fun hasSensor(c: Context) = (c.getSystemService(Context.SENSOR_SERVICE) as SensorManager).getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
    fun on(c: Context) = Store.s.trackSteps && allowed(c)
    private var rec: Boolean? = null
    private fun recorder(c: Context): Boolean = rec ?: check(c).also { rec = it }
    private fun check(c: Context) = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(c, LocalRecordingClient.LOCAL_RECORDING_CLIENT_MIN_VERSION_CODE) == ConnectionResult.SUCCESS

    private suspend fun <T> await(t: com.google.android.gms.tasks.Task<T>): T? = suspendCancellableCoroutine { k -> t.addOnCompleteListener { if (k.isActive) k.resume(if (it.isSuccessful) it.result else null) } }

    suspend fun subscribe(c: Context) { if (on(c) && recorder(c)) runCatching { await(FitnessLocal.getLocalRecordingClient(c).subscribe(LocalDataType.TYPE_STEP_COUNT_DELTA)) } }
    suspend fun unsubscribe(c: Context) { if (recorder(c)) runCatching { await(FitnessLocal.getLocalRecordingClient(c).unsubscribe(LocalDataType.TYPE_STEP_COUNT_DELTA)) } }

    /** Copies recorded steps into the database. Returns the steps of the last [recentMin] minutes, or null if unknown. */
    suspend fun sync(c: Context, recentMin: Int = 60): Int? {
        if (!on(c) || !recorder(c)) return null
        val now = System.currentTimeMillis() / 1000; val p = Store.sensor
        val since = max(p.getLong("since", now), now - 9 * 86400L); if (!p.contains("since")) p.edit().putLong("since", now).apply()
        val from = max(since, p.getLong("synced", since) - 6 * 3600L).let { it - it % 3600 }.coerceAtMost(now - 60)
        val at = count
        val res = runCatching { await(FitnessLocal.getLocalRecordingClient(c).readData(LocalDataReadRequest.Builder().aggregate(LocalDataType.TYPE_STEP_COUNT_DELTA).bucketByTime(SLICE.toInt(), TimeUnit.MINUTES).setTimeRange(from, now, TimeUnit.SECONDS).build())) }.getOrNull() ?: return null
        val sum = LinkedHashMap<Pair<Long, Int>, IntArray>(); var recent = 0
        for (b in res.buckets) for (ds in b.dataSets) for (dp in ds.dataPoints) {
            val n = dp.getValue(LocalField.FIELD_STEPS).asInt(); val s = b.getStartTime(TimeUnit.SECONDS)
            val z = Instant.ofEpochSecond(s).atZone(Store.zone); val a = sum.getOrPut(z.toLocalDate().toEpochDay() to z.hour) { IntArray(2) }
            a[0] += n; if (n >= BRISK) a[1] += n; if (s >= now - recentMin * 60L) recent += n
        }
        withContext(Dispatchers.Main) {
            Store.setSteps(sum.map { (k, v) -> HourSteps(k.first, k.second, v[0], v[1]) })
            if (at >= 0) { base = at; live = max(0, count - base) }
        }
        p.edit().putLong("synced", now).apply()
        return recent
    }

    fun start(c: Context) {
        if (!on(c)) return; val m = c.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        m.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let { m.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }
    fun stop(c: Context) { (c.getSystemService(Context.SENSOR_SERVICE) as SensorManager).unregisterListener(this) }

    /** Total since the phone was switched on: used to know the steps of a session. */
    fun total() = max(0, count)

    override fun onSensorChanged(e: SensorEvent) {
        count = e.values[0].toInt()
        if (recorder(Store.context)) { if (base < 0) base = count; live = max(0, count - base) } else keepMyself()
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    /** Fallback: the sensor's running total is compared with the last one saved. */
    private fun keepMyself() {
        val p = Store.sensor; val last = p.getInt("count", -1); val lastT = p.getLong("time", 0); val now = System.currentTimeMillis(); val boot = now - SystemClock.elapsedRealtime()
        val d = if (last < 0) 0 else if (count < last || boot > lastT + 60000) count else count - last
        if (last >= 0 && d < 20 && now - lastT < 30000) { live = d; return }
        if (d > 0) {
            val gap = (now - lastT) / 60000.0; val z = Instant.ofEpochMilli(now).atZone(Store.zone)
            if (gap <= 60) Store.addSteps(listOf(HourSteps(z.toLocalDate().toEpochDay(), z.hour, d, if (gap > .25 && d / gap >= 130) d else 0)))
            else {
                val h = generateSequence(Instant.ofEpochMilli(max(lastT, now - 5 * 86400000L)).atZone(Store.zone)) { it.plusHours(1) }.takeWhile { !it.isAfter(z) }.filter { it.hour in 7..22 }.toList().ifEmpty { listOf(z) }
                Store.addSteps(h.mapIndexed { i, q -> HourSteps(q.toLocalDate().toEpochDay(), q.hour, d / h.size + (if (i < d % h.size) 1 else 0), 0) }.filter { it.n > 0 })
            }
        }
        live = 0; p.edit().putInt("count", count).putLong("time", now).apply()
    }
}
