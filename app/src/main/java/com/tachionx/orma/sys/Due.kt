package com.tachionx.orma.sys

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.tachionx.orma.core.Plan
import com.tachionx.orma.data.Store
import com.tachionx.orma.ui.Fmt
import com.tachionx.orma.ui.tr
import java.time.Instant

/**
 * Says reminders and medicines at their time. One alarm is set for the next thing due; when it rings everything due is said
 * and the next alarm is set. The quarter-hour background job runs the same check, so a restart of the phone loses nothing.
 */
object Due {
    private const val LATE = 180          // a medicine more than three hours late is not announced any more
    private fun nid(s: String) = 1000 + (s.hashCode() and 0xFFFFF)

    fun check(c: Context) {
        val now = System.currentTimeMillis(); val x = Store.x; val z = Instant.ofEpochMilli(now).atZone(Store.zone); val day = z.toLocalDate().toEpochDay(); val min = z.hour * 60 + z.minute
        // a repeated reminder left unticked gives way to its next turn when that one's time comes
        val rolled = Store.x.notes.map { n -> if (n.every <= 0 || n.done) n else { var cur = n; var k = 0; while (Store.later(cur) - cur.lead * 60000L <= now && !Store.over(cur, Store.later(cur)) && k++ < 800) cur = cur.copy(at = Store.later(cur), told = false); cur } }
        if (rolled != Store.x.notes) Store.keep(Store.x.copy(notes = rolled))
        val due = Store.x.notes.filter { !it.done && !it.told && it.at - it.lead * 60000L <= now }
        if (due.isNotEmpty()) {
            due.forEach { n -> Alerts.remind(c, nid(n.id), n.text.ifBlank { tr("Promemoria", "Reminder") }, (if (n.at - now > 90000) tr("Tra ${Fmt.dur(n.at - now)}, alle ", "In ${Fmt.dur(n.at - now)}, at ") else tr("Alle ", "At ")) + Fmt.hour(n.at)) }
            val ids = due.map { it.id }.toSet(); Store.keep(Store.x.copy(notes = Store.x.notes.map { if (it.id in ids) it.copy(told = true) else it }))
        }
        val p = Store.sensor; val said = (p.getStringSet("meds", emptySet()) ?: emptySet()).filterTo(HashSet()) { it.split('|').getOrNull(1) == day.toString() }; var more = false
        x.meds.filter { it.on }.forEach { m -> m.times.forEach { t -> val k = Plan.key(m.id, day, t)
            if (t <= min && min - t <= LATE && k !in x.taken && said.add(k)) { more = true; Alerts.remind(c, nid(k), m.name, tr("È l’ora della medicina delle ", "Time for the medicine of ") + "%d:%02d".format(t / 60, t % 60)) } } }
        if (more) p.edit().putStringSet("meds", said).apply()
        plan(c)
    }

    /** The next moment something has to be said, or null. */
    fun next(now: Long): Long? {
        val x = Store.x; val z = Instant.ofEpochMilli(now).atZone(Store.zone); val d = z.toLocalDate(); val min = z.hour * 60 + z.minute
        val a = x.notes.filter { !it.done && !it.told }.minOfOrNull { it.at - it.lead * 60000L }
        val times = x.meds.filter { it.on }.flatMap { it.times }
        val b = (times.filter { it > min }.minOrNull()?.let { Store.minute(d, it) }) ?: times.minOrNull()?.let { Store.minute(d.plusDays(1), it) }
        return listOfNotNull(a, b).minOrNull()?.coerceAtLeast(now + 1000)
    }

    fun plan(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(c, 7, Intent(c, DueReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val t = next(System.currentTimeMillis()); Alerts.schedule(c)
        runCatching { if (t == null) am.cancel(pi) else if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi) }
            .onFailure { runCatching { if (t != null) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi) } }
    }
    fun clear(c: Context, id: String) = Alerts.forget(c, nid(id))
}

class DueReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) { runCatching { Store.init(c.applicationContext); Due.check(c.applicationContext) } }
}
