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
            val v = ContentValues().apply { put(Events.TITLE, n.text); put(Events.DTSTART, n.at); put(Events.DTEND, n.at + 30 * 60000L); put(Events.EVENT_TIMEZONE, TimeZone.getDefault().id) }
            if (n.event > 0 && c.contentResolver.update(ContentUris.withAppendedId(Events.CONTENT_URI, n.event), v, null, null) > 0) n.event
            else { val cal = calendar(c); if (cal == null) 0L else { v.put(Events.CALENDAR_ID, cal); v.put(Events.DESCRIPTION, "Orma"); c.contentResolver.insert(Events.CONTENT_URI, v)?.lastPathSegment?.toLongOrNull() ?: 0L } }
        }.getOrDefault(0L)
    }

    fun drop(c: Context, event: Long) { if (event > 0 && allowed(c)) runCatching { c.contentResolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, event), null, null) } }
}
