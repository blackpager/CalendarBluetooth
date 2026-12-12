package com.example.calbt

import android.content.Context
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events

data class CalendarInfo(
    val id: Long,
    val name: String,
    val accountName: String,
    val accountType: String,
) {
    /** On-device calendar not synced to any account (ACCOUNT_TYPE_LOCAL). */
    val isLocal: Boolean get() = accountType == "LOCAL"
}

data class CalEvent(
    val id: Long,
    val calendarId: Long,
    val title: String,
    val description: String?,
    val location: String?,
    val start: Long,          // epoch millis, UTC
    val end: Long?,           // null for recurring events (they use duration)
    val duration: String?,    // RFC 5545 duration, e.g. "P3600S"
    val allDay: Boolean,
    val rrule: String?,
    val exdate: String?,
    val timeZone: String?,
    val organizer: String?,
)

object CalendarReader {

    fun calendars(ctx: Context): List<CalendarInfo> {
        val out = mutableListOf<CalendarInfo>()
        ctx.contentResolver.query(
            Calendars.CONTENT_URI,
            arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE),
            null, null, Calendars.CALENDAR_DISPLAY_NAME + " ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                out += CalendarInfo(
                    id = c.getLong(0),
                    name = c.getString(1) ?: "(unnamed)",
                    accountName = c.getString(2) ?: "",
                    accountType = c.getString(3) ?: "",
                )
            }
        }
        return out
    }

    /** All non-deleted events in the given calendars (all calendars if [calendarIds] is empty). */
    fun events(ctx: Context, calendarIds: Set<Long>): List<CalEvent> {
        val sel = StringBuilder("${Events.DELETED} = 0")
        val args = mutableListOf<String>()
        if (calendarIds.isNotEmpty()) {
            sel.append(" AND ${Events.CALENDAR_ID} IN (${calendarIds.joinToString(",") { "?" }})")
            calendarIds.forEach { args += it.toString() }
        }
        val proj = arrayOf(
            Events._ID, Events.CALENDAR_ID, Events.TITLE, Events.DESCRIPTION, Events.EVENT_LOCATION,
            Events.DTSTART, Events.DTEND, Events.DURATION, Events.ALL_DAY, Events.RRULE, Events.EXDATE,
            Events.EVENT_TIMEZONE, Events.ORGANIZER,
        )
        val out = mutableListOf<CalEvent>()
        ctx.contentResolver.query(Events.CONTENT_URI, proj, sel.toString(), args.toTypedArray(), Events.DTSTART + " ASC")
            ?.use { c ->
                while (c.moveToNext()) {
                    out += CalEvent(
                        id = c.getLong(0),
                        calendarId = c.getLong(1),
                        title = c.getString(2) ?: "",
                        description = c.getString(3),
                        location = c.getString(4),
                        start = c.getLong(5),
                        end = if (c.isNull(6)) null else c.getLong(6),
                        duration = c.getString(7),
                        allDay = c.getInt(8) == 1,
                        rrule = c.getString(9),
                        exdate = c.getString(10),
                        timeZone = c.getString(11),
                        organizer = c.getString(12),
                    )
                }
            }
        return out
    }
}
