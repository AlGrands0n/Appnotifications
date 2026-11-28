package com.unipulse.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

/** Reminder offsets in minutes before a lecture starts. */
val REMINDER_OFFSETS = listOf(30, 10, 0)

private fun calendarDayOf(day: Int): Int = when (day) {
    1 -> Calendar.SATURDAY
    2 -> Calendar.SUNDAY
    3 -> Calendar.MONDAY
    4 -> Calendar.TUESDAY
    5 -> Calendar.WEDNESDAY
    6 -> Calendar.THURSDAY
    else -> Calendar.FRIDAY
}

private fun requestCode(lectureId: Int, minutesBefore: Int) = lectureId * 100 + minutesBefore

/** Epoch millis of the next occurrence of this reminder that is still in the future. */
fun nextTriggerMillis(lecture: Lecture, minutesBefore: Int, now: Long = System.currentTimeMillis()): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.DAY_OF_WEEK, calendarDayOf(lecture.day))
        set(Calendar.HOUR_OF_DAY, lecture.hour)
        set(Calendar.MINUTE, lecture.minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.MINUTE, -minutesBefore)
    }
    if (cal.timeInMillis <= now) cal.add(Calendar.WEEK_OF_YEAR, 1)
    return cal.timeInMillis
}

/** The lecture whose start comes soonest from now, or null if there are none. */
fun nextLecture(lectures: List<Lecture>, now: Long = System.currentTimeMillis()): Lecture? =
    lectures.minByOrNull { nextTriggerMillis(it, 0, now) }

/** Exact alarms are always allowed before Android 12; from Android 12 the user can revoke them. */
fun canUseExactAlarms(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

fun scheduleLecture(context: Context, lecture: Lecture) {
    val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val exact = canUseExactAlarms(context)
    REMINDER_OFFSETS.forEach { minutesBefore ->
        val triggerAt = nextTriggerMillis(lecture, minutesBefore)
        val message = when (minutesBefore) {
            30 -> "باقي 30 دقيقة على محاضرتك"
            10 -> "باقي 10 دقائق على محاضرتك"
            else -> "حان موعد المحاضرة الآن"
        }
        val intent = Intent(context, LectureAlarmReceiver::class.java).apply {
            putExtra("lectureId", lecture.id)
            putExtra("title", lecture.title)
            putExtra("soundUri", lecture.soundUri)
            putExtra("message", message)
            putExtra("minutesBefore", minutesBefore)
        }
        val pi = PendingIntent.getBroadcast(
            context, requestCode(lecture.id, minutesBefore), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (exact) {
            alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } else {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }
}

fun cancelAlarm(context: Context, lectureId: Int) {
    val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    REMINDER_OFFSETS.forEach { minutesBefore ->
        val pi = PendingIntent.getBroadcast(
            context, requestCode(lectureId, minutesBefore),
            Intent(context, LectureAlarmReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) alarm.cancel(pi)
    }
}
