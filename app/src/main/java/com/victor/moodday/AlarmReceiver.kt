package com.victor.moodday

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

/**
 * Срабатывает по будильнику: показывает full-screen уведомление, открывающее
 * полноэкранный вопрос о настроении. После — перепланирует тот же слот на завтра.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val slot = intent.getStringExtra(AlarmScheduler.EXTRA_SLOT) ?: MoodStore.SLOT_MORNING
        ensureChannel(context)

        val fullScreen = Intent(context, MoodActivity::class.java).apply {
            putExtra(AlarmScheduler.EXTRA_SLOT, slot)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val reqCode = when (slot) {
            MoodStore.SLOT_MORNING -> 11
            MoodStore.SLOT_MIDDAY -> 13
            else -> 12
        }
        val pi = PendingIntent.getActivity(
            context, reqCode, fullScreen,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when (slot) {
            MoodStore.SLOT_MORNING -> "Доброе утро"
            MoodStore.SLOT_MIDDAY -> "Середина дня"
            else -> "Добрый вечер"
        }
        val notif = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_mood)
            .setContentTitle(title)
            .setContentText("Какое сейчас настроение?")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(when (slot) {
            MoodStore.SLOT_MORNING -> 21
            MoodStore.SLOT_MIDDAY -> 23
            else -> 22
        }, notif)

        // Перепланируем на следующий день.
        AlarmScheduler.scheduleAll(context)
    }

    private fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(
                CHANNEL, "Напоминания о настроении",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Утренний и вечерний вопрос о настроении" }
            nm.createNotificationChannel(ch)
        }
    }

    companion object {
        const val CHANNEL = "mood_prompt"
    }
}
