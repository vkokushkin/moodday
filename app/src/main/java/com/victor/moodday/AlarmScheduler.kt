package com.victor.moodday

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.util.Calendar

/** Планирует два ежедневных будильника — утренний и вечерний. */
object AlarmScheduler {
    const val REQ_MORNING = 1001
    const val REQ_MIDDAY = 1003
    const val REQ_EVENING = 1002
    const val EXTRA_SLOT = "slot"

    fun scheduleAll(ctx: Context) {
        val (mh, mm) = MoodStore.morningTime(ctx)
        val (dh, dm) = MoodStore.middayTime(ctx)
        val (eh, em) = MoodStore.eveningTime(ctx)
        schedule(ctx, REQ_MORNING, MoodStore.SLOT_MORNING, mh, mm)
        schedule(ctx, REQ_MIDDAY, MoodStore.SLOT_MIDDAY, dh, dm)
        schedule(ctx, REQ_EVENING, MoodStore.SLOT_EVENING, eh, em)
    }

    private fun schedule(ctx: Context, req: Int, slot: String, hour: Int, minute: Int) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(ctx, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_SLOT, slot)
        }
        val pi = PendingIntent.getBroadcast(
            ctx, req, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_MONTH, 1)
        }

        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.timeInMillis, pi)
        } catch (e: SecurityException) {
            // Нет права на точные будильники — деградируем до неточного.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.timeInMillis, pi)
        }
    }
}
