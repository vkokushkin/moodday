package com.victor.moodday

import android.content.Context
import java.util.Calendar
import java.util.TimeZone

/**
 * Собирает персональный дневной астропрогноз: натальная карта считается из
 * данных рождения, затем берутся транзиты текущего дня к натальным точкам.
 * Трактовки — по шаблонным правилам (гармоничные vs напряжённые аспекты).
 */
object AstroReading {

    data class Reading(
        val sunSign: String,
        val moonSign: String,
        val ascSign: String,
        val headline: String,
        val lines: List<String>
    )

    fun natalLongitudes(ctx: Context): Map<String, Double> {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        val b = MoodStore.birthDate(ctx)
        cal.set(b.get(Calendar.YEAR), b.get(Calendar.MONTH), b.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        // Локальное время рождения → UTC
        val localMinutes = MoodStore.birthHour(ctx) * 60 + MoodStore.birthMin(ctx)
        val tzMinutes = (MoodStore.birthTz(ctx) * 60).toInt()
        cal.add(Calendar.MINUTE, localMinutes - tzMinutes)
        val d = Astro.dayNumber(cal)
        return Astro.longitudes(d)
    }

    private fun natalAsc(ctx: Context): Double {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        val b = MoodStore.birthDate(ctx)
        cal.set(b.get(Calendar.YEAR), b.get(Calendar.MONTH), b.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val localMinutes = MoodStore.birthHour(ctx) * 60 + MoodStore.birthMin(ctx)
        val tzMinutes = (MoodStore.birthTz(ctx) * 60).toInt()
        cal.add(Calendar.MINUTE, localMinutes - tzMinutes)
        val d = Astro.dayNumber(cal)
        return Astro.ascendant(d, MoodStore.lat(ctx), MoodStore.lon(ctx))
    }

    fun today(ctx: Context): Reading {
        val natal = natalLongitudes(ctx)
        val asc = natalAsc(ctx)

        // Транзиты на локальный полдень сегодняшнего дня.
        val now = Calendar.getInstance()
        val noon = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val d = Astro.dayNumber(noon)
        val transit = Astro.longitudes(d)

        val sunSign = Astro.signOf(natal["Солнце"] ?: 0.0)
        val moonSign = Astro.signOf(transit["Луна"] ?: 0.0)
        val ascSign = Astro.signOf(asc)

        val natalPlusAsc = LinkedHashMap(natal)
        natalPlusAsc["Асцендент"] = asc

        val asp = Astro.aspects(transit, natalPlusAsc)
            .filter { it.transit != it.natal }        // убираем тривиальные
            .distinctBy { it.transit + it.natal }     // по паре тел — сильнейший аспект
            .take(3)

        val lines = ArrayList<String>()
        lines.add("🌙 Луна в знаке ${moonSign} — ${moonMood(moonSign)}")
        for (a in asp) {
            lines.add("• ${interpret(a)}")
        }
        if (asp.isEmpty()) {
            lines.add("• День без резких транзитов — ровный фон, доверься рутине.")
        }

        val headline = headline(moonSign, asp)
        return Reading(sunSign, moonSign, ascSign, headline, lines)
    }

    private fun harmonious(type: String) = type == "тригон" || type == "секстиль"
    private fun tense(type: String) = type == "квадрат" || type == "оппозиция"

    private fun interpret(a: Astro.Aspect): String {
        val theme = planetTheme(a.transit)
        val target = natalTheme(a.natal)
        val nature = when {
            harmonious(a.type) -> "поддерживает"
            tense(a.type) -> "напрягает"
            else -> "усиливает"
        }
        return "${a.transit} ${a.type} к натальному «${a.natal}»: ${theme} $nature ${target}."
    }

    private fun planetTheme(p: String): String = when (p) {
        "Солнце" -> "фокус и воля"
        "Луна" -> "эмоции и настроение"
        "Меркурий" -> "мысли, разговоры, дела"
        "Венера" -> "отношения, деньги, удовольствие"
        "Марс" -> "энергия и напор"
        "Юпитер" -> "рост и удача"
        "Сатурн" -> "ответственность и границы"
        "Уран" -> "неожиданности и перемены"
        "Нептун" -> "интуиция и туман"
        else -> "внешние события"
    }

    private fun natalTheme(p: String): String = when (p) {
        "Солнце" -> "твою суть"
        "Луна" -> "твоё внутреннее состояние"
        "Меркурий" -> "твоё мышление"
        "Венера" -> "твои связи и вкус"
        "Марс" -> "твою активность"
        "Юпитер" -> "твои возможности"
        "Сатурн" -> "твою дисциплину"
        "Уран" -> "твою свободу"
        "Нептун" -> "твои мечты"
        "Асцендент" -> "то, как тебя видят"
        else -> "твою карту"
    }

    private fun moonMood(sign: String): String = when (sign) {
        "Овен" -> "тянет к действию, коротким рывкам"
        "Телец" -> "хочется покоя, комфорта и вкусного"
        "Близнецы" -> "день общения и лёгкости"
        "Рак" -> "чувствительность, тянет домой"
        "Лев" -> "хочется признания и яркости"
        "Дева" -> "хорош для порядка и мелких дел"
        "Весы" -> "тяга к балансу и людям"
        "Скорпион" -> "эмоции глубже обычного"
        "Стрелец" -> "оптимизм и желание простора"
        "Козерог" -> "собранность, дела важнее чувств"
        "Водолей" -> "тянет к новому и необычному"
        "Рыбы" -> "мечтательность, снижена энергия"
        else -> "ровный фон"
    }

    private fun headline(moonSign: String, asp: List<Astro.Aspect>): String {
        val tenseCount = asp.count { tense(it.type) }
        val harmCount = asp.count { harmonious(it.type) }
        return when {
            harmCount > tenseCount -> "День с попутным ветром"
            tenseCount > harmCount -> "День требует собранности"
            else -> "Ровный, рабочий день"
        }
    }
}
