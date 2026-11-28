package com.unipulse.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

class LectureAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("lectureId", 0)
        val title = intent.getStringExtra("title") ?: "موعد محاضرتك"
        val sound = intent.getStringExtra("soundUri").orEmpty()
        val message = intent.getStringExtra("message") ?: "موعد محاضرتك"

        // Schedule the next occurrence first, so the weekly chain continues even if this notification is blocked.
        loadLectures(context).firstOrNull { it.id == id }?.let { scheduleLecture(context, it) }

        // Without the notification permission, or with notifications turned off, nothing can be shown.
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        val minutesBefore = intent.getIntExtra("minutesBefore", 0)
        // Android fixes a channel's sound when it is created, so a different sound needs a different channel id.
        val channelId = "lecture_${id}_${minutesBefore}_${sound.hashCode()}"
        val channel = NotificationChannel(channelId, "تنبيه $title", NotificationManager.IMPORTANCE_HIGH)
        if (sound.isNotBlank()) {
            channel.setSound(
                Uri.parse(sound),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("حان موعد المحاضرة")
            .setContentText("$message: $title")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        manager.notify(id, notification)
    }
}
