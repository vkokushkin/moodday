package com.victor.moodday

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Единое хранилище данных и настроек поверх SharedPreferences.
 * Записи настроения храним строками "yyyy-MM-dd|slot=mood", по одной на ключ,
 * чтобы повторный ответ за тот же слот просто перезаписывался.
 */
object MoodStore {
    const val MOOD_GREAT = 2
    const val MOOD_NEUTRAL = 1
    const val MOOD_BAD = 0

    const val SLOT_MORNING = "morning"
    const val SLOT_MIDDAY = "midday"
    const val SLOT_EVENING = "evening"

    private const val PREFS = "moodday"
    private const val KEY_BIRTH = "birth"            // yyyy-MM-dd
    private const val KEY_LIFE_YEARS = "life_years"  // ожидаемая длительность жизни
    private const val KEY_MEMENTO_HARD = "memento_hard"
    private const val KEY_MORNING_H = "morning_h"
    private const val KEY_MORNING_M = "morning_m"
    private const val KEY_MIDDAY_H = "midday_h"
    private const val KEY_MIDDAY_M = "midday_m"
    private const val KEY_EVENING_H = "evening_h"
    private const val KEY_EVENING_M = "evening_m"
    private const val KEY_ENTRY_PREFIX = "e_"

    // Данные рождения для натальной карты (по умолчанию — владелец приложения).
    private const val KEY_BIRTH_HOUR = "birth_hour"   // локальный час рождения
    private const val KEY_BIRTH_MIN = "birth_min"
    private const val KEY_BIRTH_TZ = "birth_tz"       // смещение пояса, часы (Свердловск 1980 = +5)
    private const val KEY_LAT = "lat"
    private const val KEY_LON = "lon"

    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // --- Настройки ---

    /** Дата рождения по умолчанию — 25.07.1980 (задана владельцем). */
    fun birthDate(ctx: Context): Calendar {
        val s = prefs(ctx).getString(KEY_BIRTH, "1980-07-25")!!
        return Calendar.getInstance().apply { time = dateFmt.parse(s) ?: Date() }
    }

    fun setBirthDate(ctx: Context, year: Int, month0: Int, day: Int) {
        val c = Calendar.getInstance().apply { set(year, month0, day, 0, 0, 0) }
        prefs(ctx).edit().putString(KEY_BIRTH, dateFmt.format(c.time)).apply()
    }

    fun lifeExpectancyYears(ctx: Context): Int = prefs(ctx).getInt(KEY_LIFE_YEARS, 80)
    fun setLifeExpectancyYears(ctx: Context, years: Int) =
        prefs(ctx).edit().putInt(KEY_LIFE_YEARS, years).apply()

    fun isMementoHard(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_MEMENTO_HARD, false)
    fun setMementoHard(ctx: Context, hard: Boolean) =
        prefs(ctx).edit().putBoolean(KEY_MEMENTO_HARD, hard).apply()

    fun morningTime(ctx: Context): Pair<Int, Int> =
        prefs(ctx).getInt(KEY_MORNING_H, 9) to prefs(ctx).getInt(KEY_MORNING_M, 0)

    fun middayTime(ctx: Context): Pair<Int, Int> =
        prefs(ctx).getInt(KEY_MIDDAY_H, 14) to prefs(ctx).getInt(KEY_MIDDAY_M, 0)

    fun eveningTime(ctx: Context): Pair<Int, Int> =
        prefs(ctx).getInt(KEY_EVENING_H, 21) to prefs(ctx).getInt(KEY_EVENING_M, 0)

    fun setMorningTime(ctx: Context, h: Int, m: Int) =
        prefs(ctx).edit().putInt(KEY_MORNING_H, h).putInt(KEY_MORNING_M, m).apply()

    fun setMiddayTime(ctx: Context, h: Int, m: Int) =
        prefs(ctx).edit().putInt(KEY_MIDDAY_H, h).putInt(KEY_MIDDAY_M, m).apply()

    fun setEveningTime(ctx: Context, h: Int, m: Int) =
        prefs(ctx).edit().putInt(KEY_EVENING_H, h).putInt(KEY_EVENING_M, m).apply()

    // Данные рождения (дефолты: 14:00, UTC+5, Лесной Свердловской обл.)
    fun birthHour(ctx: Context): Int = prefs(ctx).getInt(KEY_BIRTH_HOUR, 14)
    fun birthMin(ctx: Context): Int = prefs(ctx).getInt(KEY_BIRTH_MIN, 0)
    fun birthTz(ctx: Context): Float = prefs(ctx).getFloat(KEY_BIRTH_TZ, 5f)
    fun lat(ctx: Context): Double = prefs(ctx).getFloat(KEY_LAT, 58.64f).toDouble()
    fun lon(ctx: Context): Double = prefs(ctx).getFloat(KEY_LON, 59.78f).toDouble()

    fun setBirthTime(ctx: Context, h: Int, m: Int) =
        prefs(ctx).edit().putInt(KEY_BIRTH_HOUR, h).putInt(KEY_BIRTH_MIN, m).apply()

    // --- Счётчики жизни ---

    /** Номер сегодняшнего дня жизни (день рождения = день №1). */
    fun dayOfLife(ctx: Context): Long {
        val birth = startOfDay(birthDate(ctx))
        val today = startOfDay(Calendar.getInstance())
        val days = TimeUnit.MILLISECONDS.toDays(today.timeInMillis - birth.timeInMillis)
        return days + 1
    }

    /** Осталось дней до ожидаемого конца жизни (не меньше 0). */
    fun daysRemaining(ctx: Context): Long {
        val end = birthDate(ctx).apply { add(Calendar.YEAR, lifeExpectancyYears(ctx)) }
        val now = Calendar.getInstance()
        val days = TimeUnit.MILLISECONDS.toDays(end.timeInMillis - now.timeInMillis)
        return days.coerceAtLeast(0)
    }

    /** Доля прожитого, %. */
    fun lifePercent(ctx: Context): Int {
        val total = lifeExpectancyYears(ctx) * 365.25
        val lived = dayOfLife(ctx).toDouble()
        return ((lived / total) * 100).toInt().coerceIn(0, 100)
    }

    // --- Записи настроения ---

    private fun todayKey(): String = dateFmt.format(Date())

    private fun entryKey(date: String, slot: String) = "$KEY_ENTRY_PREFIX${date}_$slot"

    fun saveMood(ctx: Context, slot: String, mood: Int) {
        prefs(ctx).edit().putInt(entryKey(todayKey(), slot), mood).apply()
    }

    /** Настроение за конкретный день+слот или null, если не отвечено. */
    fun moodFor(ctx: Context, date: String, slot: String): Int? {
        val k = entryKey(date, slot)
        return if (prefs(ctx).contains(k)) prefs(ctx).getInt(k, MOOD_NEUTRAL) else null
    }

    /** Усреднённое настроение за день по всем трём слотам, либо null. */
    fun dayMood(ctx: Context, date: String): Int? {
        val vals = listOfNotNull(
            moodFor(ctx, date, SLOT_MORNING),
            moodFor(ctx, date, SLOT_MIDDAY),
            moodFor(ctx, date, SLOT_EVENING)
        )
        if (vals.isEmpty()) return null
        return Math.round(vals.average()).toInt()
    }

    /** Сколько слотов из 3 отмечено за день (для индикатора заполненности). */
    fun daySlotsFilled(ctx: Context, date: String): Int =
        listOf(SLOT_MORNING, SLOT_MIDDAY, SLOT_EVENING).count { moodFor(ctx, date, it) != null }

    fun dateKey(cal: Calendar): String = dateFmt.format(cal.time)

    /** Экспорт всех записей в CSV-строку. */
    fun exportCsv(ctx: Context): String {
        val sb = StringBuilder("date,slot,mood\n")
        val all = prefs(ctx).all
        all.keys.filter { it.startsWith(KEY_ENTRY_PREFIX) }.sorted().forEach { key ->
            // e_yyyy-MM-dd_slot
            val rest = key.removePrefix(KEY_ENTRY_PREFIX)
            val idx = rest.lastIndexOf('_')
            if (idx > 0) {
                val date = rest.substring(0, idx)
                val slot = rest.substring(idx + 1)
                val mood = prefs(ctx).getInt(key, -1)
                sb.append("$date,$slot,${moodLabel(mood)}\n")
            }
        }
        return sb.toString()
    }

    fun moodLabel(mood: Int): String = when (mood) {
        MOOD_GREAT -> "great"
        MOOD_NEUTRAL -> "neutral"
        MOOD_BAD -> "bad"
        else -> "?"
    }

    private fun startOfDay(c: Calendar): Calendar = (c.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
}
