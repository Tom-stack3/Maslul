package com.maslul.app.live

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.maslul.app.data.CalEvent
import java.time.Duration
import java.time.Instant

/** The phone's calendar, read only, and only once allowed (see the Settings switch). */
object CalendarEvents {
    fun allowed(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Events (each repeat on its own) starting from [now] to [ahead] later, in visible calendars, not declined. */
    fun upcoming(ctx: Context, now: Instant, ahead: Duration): List<CalEvent> {
        if (!allowed(ctx)) return emptyList()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now.toEpochMilli())
            ContentUris.appendId(it, now.plus(ahead).toEpochMilli())
        }.build()
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.ALL_DAY,
        )
        val selection = "${CalendarContract.Instances.VISIBLE} = 1 AND ${CalendarContract.Instances.SELF_ATTENDEE_STATUS} != " +
            CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED
        return runCatching {
            ctx.contentResolver.query(uri, projection, selection, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                buildList {
                    while (c.moveToNext()) add(
                        CalEvent(
                            id = c.getLong(0),
                            title = c.getString(1).orEmpty(),
                            start = Instant.ofEpochMilli(c.getLong(2)),
                            location = c.getString(3).orEmpty(),
                            allDay = c.getInt(4) == 1,
                        ),
                    )
                }
            }.orEmpty()
        }.getOrDefault(emptyList())
    }
}
