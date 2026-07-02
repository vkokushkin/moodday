package com.victor.moodday

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.Toast

/**
 * Виджет на домашний экран: день жизни, короткий прогноз и три кнопки
 * настроения для записи в один тап прямо с рабочего стола.
 */
class MoodWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) render(ctx, mgr, id)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == ACTION_LOG) {
            val mood = intent.getIntExtra(EXTRA_MOOD, MoodStore.MOOD_NEUTRAL)
            // Слот по времени суток.
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            val slot = when {
                hour < 12 -> MoodStore.SLOT_MORNING
                hour < 18 -> MoodStore.SLOT_MIDDAY
                else -> MoodStore.SLOT_EVENING
            }
            MoodStore.saveMood(ctx, slot, mood)
            Toast.makeText(ctx, "Записано ✓", Toast.LENGTH_SHORT).show()
            updateAll(ctx)
        }
    }

    private fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val v = RemoteViews(ctx.packageName, R.layout.widget_mood)
        v.setTextViewText(R.id.wDay, "День №${MoodStore.dayOfLife(ctx)}")

        val sub = try {
            val r = AstroReading.today(ctx)
            "${r.moonSign}: ${r.headline}"
        } catch (e: Exception) {
            if (MoodStore.isMementoHard(ctx))
                "Осталось ~${MoodStore.daysRemaining(ctx)} дней"
            else "твоей жизни"
        }
        v.setTextViewText(R.id.wSub, sub)

        v.setOnClickPendingIntent(R.id.wGreat, logIntent(ctx, MoodStore.MOOD_GREAT))
        v.setOnClickPendingIntent(R.id.wNeutral, logIntent(ctx, MoodStore.MOOD_NEUTRAL))
        v.setOnClickPendingIntent(R.id.wBad, logIntent(ctx, MoodStore.MOOD_BAD))
        // Тап по заголовку открывает приложение.
        v.setOnClickPendingIntent(R.id.wDay, PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ))

        mgr.updateAppWidget(id, v)
    }

    private fun logIntent(ctx: Context, mood: Int): PendingIntent {
        val intent = Intent(ctx, MoodWidget::class.java).apply {
            action = ACTION_LOG
            putExtra(EXTRA_MOOD, mood)
        }
        return PendingIntent.getBroadcast(
            ctx, 100 + mood, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_LOG = "com.victor.moodday.WIDGET_LOG"
        const val EXTRA_MOOD = "mood"

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, MoodWidget::class.java))
            val provider = MoodWidget()
            provider.onUpdate(ctx, mgr, ids)
        }
    }
}
