package com.victor.moodday

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * Полноэкранный вопрос «Какое настроение?» с тремя кнопками.
 * Запускается по будильнику (full-screen intent) поверх экрана блокировки.
 */
class MoodActivity : AppCompatActivity() {

    private var slot: String = MoodStore.SLOT_MORNING

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockscreen()
        setContentView(R.layout.activity_mood)

        slot = intent.getStringExtra(AlarmScheduler.EXTRA_SLOT) ?: MoodStore.SLOT_MORNING

        // Закрыть уведомление, если оно ещё висит.
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancelAll()

        bindHeader()

        findViewById<Button>(R.id.btnGreat).setOnClickListener { record(MoodStore.MOOD_GREAT) }
        findViewById<Button>(R.id.btnNeutral).setOnClickListener { record(MoodStore.MOOD_NEUTRAL) }
        findViewById<Button>(R.id.btnBad).setOnClickListener { record(MoodStore.MOOD_BAD) }
    }

    private fun bindHeader() {
        val day = MoodStore.dayOfLife(this)
        findViewById<TextView>(R.id.tvDay).text = "День №$day твоей жизни"

        val sub = if (MoodStore.isMementoHard(this)) {
            val days = MoodStore.daysRemaining(this)
            val pct = MoodStore.lifePercent(this)
            "Осталось ~$days дней • прожито $pct%"
        } else {
            "Проживи его осознанно"
        }
        findViewById<TextView>(R.id.tvMemento).text = sub

        // Практические советы на день.
        try {
            val r = AstroReading.today(this)
            val sb = StringBuilder(r.headline).append("\n\n")
            for (a in r.advices) sb.append("${a.icon} ${a.area}: ${a.text}\n")
            findViewById<TextView>(R.id.tvAstro).text = sb.toString().trimEnd()
        } catch (e: Exception) {
            findViewById<TextView>(R.id.tvAstro).text = ""
        }
    }

    private fun record(mood: Int) {
        MoodStore.saveMood(this, slot, mood)
        MoodWidget.updateAll(this)
        Toast.makeText(this, "Записано ✓", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun showOverLockscreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
    }
}
