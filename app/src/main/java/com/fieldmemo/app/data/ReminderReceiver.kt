package com.fieldmemo.app.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.fieldmemo.app.MainActivity

object ReminderScheduler {
    private const val EXTRA_NOTE_ID = "note_id"

    fun schedule(context: Context, note: Note, timeMillis: Long) {
        val intent = reminderIntent(context, note.id).apply {
            putExtra("title", note.title.ifBlank { "현장메모" })
            putExtra("body", note.body.ifBlank { "저장한 메모를 확인하세요." })
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            note.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarms = context.getSystemService(AlarmManager::class.java)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timeMillis, pendingIntent)
    }

    fun cancel(context: Context, noteId: String) {
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            noteId.hashCode(),
            reminderIntent(context, noteId),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun reminderIntent(context: Context, noteId: String) =
        Intent(context, ReminderReceiver::class.java).putExtra(EXTRA_NOTE_ID, noteId)
}

class ReminderReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val channelId = "note-reminders"
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                android.app.NotificationChannel(
                    channelId,
                    "메모 알림",
                    android.app.NotificationManager.IMPORTANCE_DEFAULT
                )
            )
        }

        val noteId = intent.getStringExtra("note_id") ?: return
        val openNote = PendingIntent.getActivity(
            context,
            noteId.hashCode(),
            Intent(context, MainActivity::class.java).putExtra("note_id", noteId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
            .setContentTitle(intent.getStringExtra("title") ?: "현장메모")
            .setContentText(intent.getStringExtra("body") ?: "저장한 메모를 확인하세요.")
            .setContentIntent(openNote)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(noteId.hashCode(), notification)
    }
}
