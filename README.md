# Calendar Bluetooth (Android)

Reads every event from the phone's calendars (local on-device calendars are selected by default,
synced Google/Exchange calendars can be ticked too), turns them into a standard `.ics` file, and
sends it over Bluetooth.

## Sending
- **Send file (Bluetooth)**: uses Android's built-in Bluetooth file transfer (OBEX Object Push).
  Pick any paired phone, tablet or computer that accepts Bluetooth files. The receiver gets
  `calendar-events.ics`, which can be opened in Google Calendar, Outlook, Apple Calendar and others.
- **Send raw (RFCOMM)**: connects straight to a paired device over the Serial Port Profile
  (UUID `00001101-0000-1000-8000-00805F9B34FB`) and sends `CALBT <bytes>\n` followed by the .ics
  bytes. This is for a custom receiver, such as `receiver/receive_rfcomm.py` (Linux), an ESP32,
  or another app.

## What is exported
Title, description, location, start/end (UTC), all-day events, recurrence (RRULE/EXDATE/DURATION)
and organizer. Deleted events are skipped. Recurring events are sent once, with their rule, not
expanded into every occurrence.

## Build
Pushing to `main` on GitHub runs `.github/workflows/build-apk.yml`, which publishes
`CalendarBluetooth.apk` to the `apk-latest` release. Locally: open in Android Studio, or run
`gradle assembleDebug` (Gradle 8.11, JDK 17).

Permissions: `READ_CALENDAR`, and `BLUETOOTH_CONNECT` on Android 12+ (only asked for when you use RFCOMM).
Min Android 8.0.
