package com.example.data.calendar

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.util.TimeZone

class CalendarHelper(private val context: Context) {

    fun hasPermissions(): Boolean {
        return ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
               ContextCompat.checkSelfPermission(context, android.Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
    }

    private fun getDefaultCalendarId(): Long? {
        if (!hasPermissions()) return null
        
        val projection = arrayOf(CalendarContract.Calendars._ID)
        val cursor = context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            null,
            null,
            null
        )
        
        cursor?.use {
            if (it.moveToFirst()) {
                return it.getLong(0)
            }
        }
        return null
    }

    fun addEvent(title: String, description: String, timeMillis: Long): Long? {
        if (!hasPermissions()) return null
        val calendarId = getDefaultCalendarId() ?: return null

        val values = ContentValues().apply {
            put(CalendarContract.Events.DTSTART, timeMillis)
            put(CalendarContract.Events.DTEND, timeMillis + 3600000) // 1 hour duration
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DESCRIPTION, description)
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }
        
        return try {
            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            uri?.lastPathSegment?.toLongOrNull()
        } catch (e: SecurityException) {
            null
        }
    }

    fun updateEvent(eventId: Long, title: String, description: String, timeMillis: Long) {
        if (!hasPermissions()) return
        
        val values = ContentValues().apply {
            put(CalendarContract.Events.DTSTART, timeMillis)
            put(CalendarContract.Events.DTEND, timeMillis + 3600000)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DESCRIPTION, description)
        }
        
        val updateUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
        try {
            context.contentResolver.update(updateUri, values, null, null)
        } catch (e: SecurityException) {
            // Ignored
        }
    }

    fun deleteEvent(eventId: Long) {
        if (!hasPermissions()) return
        val deleteUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
        try {
            context.contentResolver.delete(deleteUri, null, null)
        } catch (e: SecurityException) {
            // Ignored
        }
    }
}
