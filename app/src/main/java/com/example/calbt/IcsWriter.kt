package com.example.calbt

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Turns events into an RFC 5545 iCalendar (.ics) file that any calendar app can import. */
object IcsWriter {

    private fun fmt(pattern: String) = SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

    fun write(events: List<CalEvent>, calendarsById: Map<Long, CalendarInfo>): String {
        val utc = fmt("yyyyMMdd'T'HHmmss'Z'")
        val day = fmt("yyyyMMdd")   // all-day events are stored as UTC midnight
        val now = utc.format(Date())
        val lines = mutableListOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//CalendarBluetooth//Android//EN",
            "CALSCALE:GREGORIAN",
            "METHOD:PUBLISH",
        )
        for (e in events) {
            lines += "BEGIN:VEVENT"
            lines += "UID:android-event-${e.id}@calbt"
            lines += "DTSTAMP:$now"
            if (e.allDay) {
                lines += "DTSTART;VALUE=DATE:${day.format(Date(e.start))}"
                e.end?.let { lines += "DTEND;VALUE=DATE:${day.format(Date(it))}" }
            } else {
                lines += "DTSTART:${utc.format(Date(e.start))}"
                e.end?.let { lines += "DTEND:${utc.format(Date(it))}" }
            }
            if (e.end == null && !e.duration.isNullOrBlank()) lines += "DURATION:${e.duration}"
            if (!e.rrule.isNullOrBlank()) lines += "RRULE:${e.rrule}"
            if (!e.exdate.isNullOrBlank()) lines += exdateLine(e.exdate)
            lines += "SUMMARY:${esc(e.title)}"
            if (!e.description.isNullOrBlank()) lines += "DESCRIPTION:${esc(e.description)}"
            if (!e.location.isNullOrBlank()) lines += "LOCATION:${esc(e.location)}"
            if (!e.organizer.isNullOrBlank() && e.organizer.contains('@')) lines += "ORGANIZER:mailto:${e.organizer}"
            calendarsById[e.calendarId]?.let { lines += "CATEGORIES:${esc(it.name)}" }
            lines += "END:VEVENT"
        }
        lines += "END:VCALENDAR"
        return lines.joinToString("\r\n", postfix = "\r\n") { fold(it) }
    }

    /** Android may store EXDATE as "Area/City;20240101T090000,..." — convert to a TZID parameter. */
    private fun exdateLine(raw: String): String {
        val semi = raw.indexOf(';')
        return if (semi > 0 && !raw.substring(0, semi).all { it.isDigit() || it == 'T' || it == 'Z' })
            "EXDATE;TZID=${raw.substring(0, semi)}:${raw.substring(semi + 1)}"
        else "EXDATE:$raw"
    }

    private fun esc(s: String) = s
        .replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
        .replace("\r\n", "\\n").replace("\n", "\\n")

    /** Lines longer than 75 octets are continued on the next line with a leading space. */
    private fun fold(line: String): String {
        if (line.toByteArray().size <= 75) return line
        val sb = StringBuilder()
        var count = 0
        var i = 0
        while (i < line.length) {
            val cp = line.codePointAt(i)
            val chars = Character.charCount(cp)
            val bytes = String(Character.toChars(cp)).toByteArray().size
            if (count + bytes > 75) { sb.append("\r\n "); count = 1 }
            sb.appendCodePoint(cp); count += bytes; i += chars
        }
        return sb.toString()
    }
}
