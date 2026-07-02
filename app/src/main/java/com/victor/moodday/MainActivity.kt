package com.victor.moodday

import android.Manifest
import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.util.Calendar

/** Домашний экран: счётчики жизни, сетка-история настроения, настройки, экспорт. */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        requestRuntimePermissions()
        AlarmScheduler.scheduleAll(this)

        findViewById<Button>(R.id.btnLogNow).setOnClickListener {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val slot = if (hour < 15) MoodStore.SLOT_MORNING else MoodStore.SLOT_EVENING
            startActivity(Intent(this, MoodActivity::class.java)
                .putExtra(AlarmScheduler.EXTRA_SLOT, slot))
        }
        findViewById<Button>(R.id.btnSettings).setOnClickListener { showSettings() }
        findViewById<Button>(R.id.btnExport).setOnClickListener { exportCsv() }
    }

    override fun onResume() {
        super.onResume()
        bindHeader()
        buildHistoryGrid()
    }

    private fun bindHeader() {
        findViewById<TextView>(R.id.tvDay).text = "День №${MoodStore.dayOfLife(this)}"
        findViewById<TextView>(R.id.tvMemento).text =
            if (MoodStore.isMementoHard(this))
                "Осталось ~${MoodStore.daysRemaining(this)} дней • прожито ${MoodStore.lifePercent(this)}%"
            else
                "твоей жизни"

        try {
            val r = AstroReading.today(this)
            findViewById<TextView>(R.id.tvAstro).text =
                "☀ ${r.sunSign} · Асц ${r.ascSign}\n\n${r.headline}\n" + r.lines.joinToString("\n")
        } catch (e: Exception) {
            findViewById<TextView>(R.id.tvAstro).text = "Прогноз недоступен"
        }
    }

    // --- Сетка-история (Year in Pixels): последние 18 недель ---

    private fun buildHistoryGrid() {
        val container = findViewById<LinearLayout>(R.id.gridContainer)
        container.removeAllViews()
        val weeks = 18
        val cellPx = dp(16)
        val gapPx = dp(3)

        // Идём с самого старого дня к сегодняшнему, строки = недели.
        val start = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -(weeks * 7 - 1)) }
        val cursor = start.clone() as Calendar
        for (w in 0 until weeks) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            for (d in 0 until 7) {
                val mood = MoodStore.dayMood(this, MoodStore.dateKey(cursor))
                val cell = View(this).apply {
                    setBackgroundColor(ContextCompat.getColor(this@MainActivity, colorFor(mood)))
                    layoutParams = LinearLayout.LayoutParams(cellPx, cellPx).apply {
                        rightMargin = gapPx; bottomMargin = gapPx
                    }
                }
                row.addView(cell)
                cursor.add(Calendar.DAY_OF_MONTH, 1)
            }
            container.addView(row)
        }
    }

    private fun colorFor(mood: Int?): Int = when (mood) {
        MoodStore.MOOD_GREAT -> R.color.mood_great
        MoodStore.MOOD_NEUTRAL -> R.color.mood_neutral
        MoodStore.MOOD_BAD -> R.color.mood_bad
        else -> R.color.mood_empty
    }

    // --- Настройки ---

    private fun showSettings() {
        val items = arrayOf(
            "Дата рождения",
            "Время рождения (для карты): ${two(MoodStore.birthHour(this))}:${two(MoodStore.birthMin(this))}",
            "Ожидаемая длительность жизни (лет): ${MoodStore.lifeExpectancyYears(this)}",
            "Memento-mori: ${if (MoodStore.isMementoHard(this)) "жёсткий" else "мягкий"}",
            "Время утром",
            "Время днём",
            "Время вечером"
        )
        AlertDialog.Builder(this)
            .setTitle("Настройки")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> pickBirthDate()
                    1 -> pickBirthTime()
                    2 -> pickLifeYears()
                    3 -> toggleMemento()
                    4 -> pickTime(MoodStore.SLOT_MORNING)
                    5 -> pickTime(MoodStore.SLOT_MIDDAY)
                    6 -> pickTime(MoodStore.SLOT_EVENING)
                }
            }
            .setPositiveButton("Готово", null)
            .show()
    }

    private fun pickBirthDate() {
        val b = MoodStore.birthDate(this)
        DatePickerDialog(this, { _, y, m, d ->
            MoodStore.setBirthDate(this, y, m, d)
            bindHeader()
        }, b.get(Calendar.YEAR), b.get(Calendar.MONTH), b.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun pickLifeYears() {
        val options = (60..110 step 5).map { it.toString() }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Длительность жизни, лет")
            .setItems(options) { _, i ->
                MoodStore.setLifeExpectancyYears(this, options[i].toInt())
                bindHeader()
            }.show()
    }

    private fun toggleMemento() {
        MoodStore.setMementoHard(this, !MoodStore.isMementoHard(this))
        bindHeader()
    }

    private fun pickTime(slot: String) {
        val (h, m) = when (slot) {
            MoodStore.SLOT_MORNING -> MoodStore.morningTime(this)
            MoodStore.SLOT_MIDDAY -> MoodStore.middayTime(this)
            else -> MoodStore.eveningTime(this)
        }
        TimePickerDialog(this, { _, hh, mm ->
            when (slot) {
                MoodStore.SLOT_MORNING -> MoodStore.setMorningTime(this, hh, mm)
                MoodStore.SLOT_MIDDAY -> MoodStore.setMiddayTime(this, hh, mm)
                else -> MoodStore.setEveningTime(this, hh, mm)
            }
            AlarmScheduler.scheduleAll(this)
        }, h, m, true).show()
    }

    private fun pickBirthTime() {
        TimePickerDialog(this, { _, hh, mm ->
            MoodStore.setBirthTime(this, hh, mm)
            bindHeader()
        }, MoodStore.birthHour(this), MoodStore.birthMin(this), true).show()
    }

    private fun two(v: Int): String = v.toString().padStart(2, '0')

    // --- Экспорт CSV ---

    private fun exportCsv() {
        val csv = MoodStore.exportCsv(this)
        val dir = File(cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "moodday_export.csv")
        file.writeText(csv)
        val uri: Uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(share, "Экспорт настроения"))
    }

    // --- Разрешения ---

    private fun requestRuntimePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100
            )
        }
        // Точные будильники (Android 12+): если запрещены — ведём в системные настройки.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!am.canScheduleExactAlarms()) {
                try {
                    startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                } catch (_: Exception) { /* не на всех прошивках есть экран */ }
            }
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
