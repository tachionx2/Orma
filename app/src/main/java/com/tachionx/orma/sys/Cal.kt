package com.tachionx.orma.sys

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import androidx.core.content.ContextCompat
import com.tachionx.orma.core.Note
import java.util.TimeZone

/** Copies reminders into the phone's own calendar (Google Calendar when the phone has a Google account). Orma still gives the alert. */
object Cal {
    val PERMS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
    fun allowed(c: Context) = PERMS.all { ContextCompat.checkSelfPermission(c, it) == PackageManager.PERMISSION_GRANTED }

    /** The calendar to write to: the main one of a Google account if there is one, else the first that can be written. */
    private fun calendar(c: Context): Long? = runCatching {
        c.contentResolver.query(Calendars.CONTENT_URI, arrayOf(Calendars._ID, Calendars.IS_PRIMARY, Calendars.ACCOUNT_TYPE, Calendars.CALENDAR_ACCESS_LEVEL), "${Calendars.VISIBLE} = 1", null, null)?.use { q ->
            var best: Long? = null; var score = -1
            while (q.moveToNext()) { if (q.getInt(3) < Calendars.CAL_ACCESS_CONTRIBUTOR) continue
                val s = (if (q.getInt(1) == 1) 2 else 0) + (if (q.getString(2) == "com.google") 1 else 0); if (s > score) { score = s; best = q.getLong(0) } }
            best }
    }.getOrNull()

    /** Writes or rewrites the event of a reminder. Returns its id, or 0 when the calendar could not be written. */
    fun put(c: Context, n: Note): Long {
        if (!allowed(c)) return 0
        return runCatching {
            val v = ContentValues().apply { put(Events.TITLE, n.text); put(Events.DTSTART, n.at); put(Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                // an event that repeats has a rule and a length; one that does not has an end
                val by = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU").filterIndexed { i, _ -> n.days shr i and 1 == 1 }.joinToString(",").let { if (it.isEmpty()) "" else ";BYDAY=$it" }
                val end = if (n.until > 0) ";UNTIL=" + java.time.LocalDate.ofEpochDay(n.until + 1).atStartOfDay(java.time.ZoneId.systemDefault()).minusSeconds(1).withZoneSameInstant(java.time.ZoneOffset.UTC).format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")) else ""
                val pace = (if (n.every == 14) 2 else n.step).let { if (it > 1) ";INTERVAL=$it" else "" }
                val which = if (n.every == 30 && n.nth != 0) ";BYDAY=" + (if (n.nth >= 5) "-1" else n.nth.toString()) + listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")[java.time.Instant.ofEpochMilli(n.at).atZone(java.time.ZoneId.systemDefault()).dayOfWeek.value - 1] else ""
                val rule = when (n.every) { 1 -> "FREQ=DAILY$pace"; 5 -> "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"; 7, 14 -> "FREQ=WEEKLY$pace$by"; 30 -> "FREQ=MONTHLY$pace$which"; 365 -> "FREQ=YEARLY$pace"; else -> null }?.plus(end)
                val z = java.time.Instant.ofEpochMilli(n.at).atZone(java.time.ZoneId.systemDefault())
                val out = n.skips.joinToString(",") { java.time.LocalDate.ofEpochDay(it).atTime(z.toLocalTime()).atZone(z.zone).withZoneSameInstant(java.time.ZoneOffset.UTC).format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")) }
                if (rule != null && out.isNotEmpty()) put(Events.EXDATE, out) else putNull(Events.EXDATE)
                if (rule != null) { put(Events.RRULE, rule); put(Events.DURATION, "PT30M"); putNull(Events.DTEND) } else { putNull(Events.RRULE); putNull(Events.DURATION); put(Events.DTEND, n.at + 30 * 60000L) } }
            if (n.event > 0 && c.contentResolver.update(ContentUris.withAppendedId(Events.CONTENT_URI, n.event), v, null, null) > 0) n.event
            else { val cal = calendar(c); if (cal == null) 0L else { v.put(Events.CALENDAR_ID, cal); v.put(Events.DESCRIPTION, "Orma"); c.contentResolver.insert(Events.CONTENT_URI, v)?.lastPathSegment?.toLongOrNull() ?: 0L } }
        }.getOrDefault(0L)
    }

    fun drop(c: Context, event: Long) { if (event > 0 && allowed(c)) runCatching { c.contentResolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, event), null, null) } }
}
