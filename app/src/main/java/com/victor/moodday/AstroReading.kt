package com.victor.moodday

import android.content.Context
import java.util.Calendar
import java.util.TimeZone

/**
 * Персональный дневной разбор на практическом языке: натальная карта считается
 * из данных рождения, берутся транзиты дня к натальным точкам, а затем тон дня
 * переводится в практические советы по 4 сферам: здоровье, деньги, семья, бизнес.
 * Без астрологического жаргона в выводе.
 */
object AstroReading {

    const val GOOD = "good"
    const val NEUTRAL = "neutral"
    const val CAUTION = "caution"

    data class Advice(val area: String, val icon: String, val rating: String, val text: String)

    data class Reading(
        val moonSign: String,
        val headline: String,
        val advices: List<Advice>
    )

    private fun natalLongitudes(ctx: Context): Map<String, Double> {
        val cal = birthUtc(ctx)
        return Astro.longitudes(Astro.dayNumber(cal))
    }

    private fun birthUtc(ctx: Context): Calendar {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        val b = MoodStore.birthDate(ctx)
        cal.set(b.get(Calendar.YEAR), b.get(Calendar.MONTH), b.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val localMinutes = MoodStore.birthHour(ctx) * 60 + MoodStore.birthMin(ctx)
        val tzMinutes = (MoodStore.birthTz(ctx) * 60).toInt()
        cal.add(Calendar.MINUTE, localMinutes - tzMinutes)
        return cal
    }

    fun today(ctx: Context): Reading {
        val natal = natalLongitudes(ctx)
        val noon = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val transit = Astro.longitudes(Astro.dayNumber(noon))
        val moonSign = Astro.signOf(transit["Луна"] ?: 0.0)

        val asp = Astro.aspects(transit, natal).filter { it.transit != it.natal }

        // Скор по сфере: гармоничные аспекты релевантных планет +1, напряжённые -1.
        fun score(planets: Set<String>): Int {
            var s = 0
            for (a in asp) {
                if (a.transit !in planets && a.natal !in planets) continue
                when (a.type) {
                    "тригон", "секстиль", "соединение" -> s++
                    "квадрат", "оппозиция" -> s--
                }
            }
            return s
        }

        // Детерминированное «разнообразие» по номеру дня, чтобы совет не был одинаковым.
        val seed = (MoodStore.dayOfLife(ctx) % 3).toInt()

        val advices = listOf(
            advice("Здоровье", "❤️", score(setOf("Солнце", "Марс", "Луна", "Сатурн")), moonSign, HEALTH, seed),
            advice("Деньги", "💰", score(setOf("Венера", "Юпитер", "Сатурн")), moonSign, MONEY, seed),
            advice("Семья", "👨‍👩‍👧", score(setOf("Луна", "Венера", "Солнце")), moonSign, FAMILY, seed),
            advice("Бизнес", "💼", score(setOf("Меркурий", "Марс", "Юпитер", "Солнце")), moonSign, BUSINESS, seed)
        )

        val net = advices.count { it.rating == GOOD } - advices.count { it.rating == CAUTION }
        val headline = when {
            net > 0 -> "День с попутным ветром"
            net < 0 -> "День требует собранности"
            else -> "Ровный рабочий день"
        }
        return Reading(moonSign, headline, advices)
    }

    private fun advice(
        area: String, icon: String, score: Int, moonSign: String,
        bank: Map<String, List<String>>, seed: Int
    ): Advice {
        val rating = when {
            score > 0 -> GOOD
            score < 0 -> CAUTION
            else -> NEUTRAL
        }
        val list = bank[rating] ?: bank[NEUTRAL]!!
        val text = list[seed % list.size]
        return Advice(area, icon, rating, text)
    }

    // --- Банки практических советов (без астро-жаргона) ---

    private val HEALTH = mapOf(
        GOOD to listOf(
            "Энергии много — хороший день для тренировки или долгой прогулки.",
            "Тело в ресурсе. Займись тем, что откладывал: спорт, баня, активность.",
            "Самочувствие на подъёме — можно нагрузить себя чуть сильнее обычного."
        ),
        NEUTRAL to listOf(
            "Держи режим: вода, сон, короткая разминка — без перегибов.",
            "Обычный день. Не геройствуй, но и не залёживайся.",
            "Поддержи форму лёгкой активностью и нормальной едой."
        ),
        CAUTION to listOf(
            "Береги силы: не перенапрягайся, добавь отдыха и сна.",
            "Тело просит покоя — снизь темп, больше воды, меньше кофе.",
            "Не лучший день для перегрузок. Ранний сон важнее подвигов."
        )
    )

    private val MONEY = mapOf(
        GOOD to listOf(
            "Удачный день для денежных дел: переговоры, счета, покупки по делу.",
            "Финансовое чутьё работает — можно решать вопросы с деньгами.",
            "Хороший момент попросить своё: оплату, скидку, выгодные условия."
        ),
        NEUTRAL to listOf(
            "С деньгами ровно — веди учёт, крупных решений не форсируй.",
            "Обычный финансовый фон. Плати по плану, не импровизируй.",
            "Ничего срочного по деньгам — просто держи бюджет под контролем."
        ),
        CAUTION to listOf(
            "Не лучший день для крупных трат и рискованных вложений — подожди.",
            "С деньгами осторожно: перепроверь суммы, не поддавайся импульсу купить.",
            "Отложи финансовые решения — выше риск ошибиться или переплатить."
        )
    )

    private val FAMILY = mapOf(
        GOOD to listOf(
            "Тёплый день для близких — удели время семье, это зайдёт.",
            "Хороший момент для важного разговора по душам — тебя услышат.",
            "Побудь с родными: совместный ужин или звонок укрепят связь."
        ),
        NEUTRAL to listOf(
            "Дома ровно — просто будь внимателен к близким.",
            "Обычный семейный фон. Мелкая забота ценится больше слов.",
            "Спокойный день для дома — без выяснений, с простым вниманием."
        ),
        CAUTION to listOf(
            "Эмоции могут быть на взводе — не начинай споров с близкими.",
            "С семьёй помягче: сначала выслушай, потом реагируй.",
            "Возможны трения дома — сделай паузу, не руби сгоряча."
        )
    )

    private val BUSINESS = mapOf(
        GOOD to listOf(
            "Сильный день для дел: важные звонки, встречи, запуск задач.",
            "Голова ясная — берись за то, что двигает проекты вперёд.",
            "Хорошее время договариваться и презентовать — тебя поддержат."
        ),
        NEUTRAL to listOf(
            "Рабочий день без сюрпризов — закрывай текущие задачи по списку.",
            "Ровный фон для дел: рутина сегодня продуктивнее подвигов.",
            "Двигайся по плану, крупные ставки лучше отложить."
        ),
        CAUTION to listOf(
            "Не подписывай важное сгоряча — перепроверь детали и условия.",
            "Возможны задержки и недопонимание — уточняй, фиксируй письменно.",
            "Отложи ключевые решения по бизнесу — день путаный, легко ошибиться."
        )
    )
}
