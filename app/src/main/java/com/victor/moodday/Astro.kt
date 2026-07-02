package com.victor.moodday

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Лёгкий эфемеридный движок (метод Paul Schlyter, "How to compute planetary
 * positions"). Считает эклиптические долготы Солнца, Луны и планет с точностью
 * порядка одной угловой минуты — достаточно для персональных транзитов.
 * Полностью офлайн, без внешних данных.
 */
object Astro {

    val PLANETS = listOf(
        "Солнце", "Луна", "Меркурий", "Венера", "Марс",
        "Юпитер", "Сатурн", "Уран", "Нептун"
    )

    private val SIGNS = listOf(
        "Овен", "Телец", "Близнецы", "Рак", "Лев", "Дева",
        "Весы", "Скорпион", "Стрелец", "Козерог", "Водолей", "Рыбы"
    )

    private const val RAD = Math.PI / 180.0

    // --- Публичное API ---

    /** Эклиптические долготы всех тел (градусы 0..360) на момент времени. */
    fun longitudes(d: Double): Map<String, Double> {
        val ecl = 23.4393 - 3.563e-7 * d
        val (sunLon, sunR, M) = sun(d)
        val result = LinkedHashMap<String, Double>()
        result["Солнце"] = rev(sunLon)
        result["Луна"] = moonLongitude(d, sunLon)
        result["Меркурий"] = planetGeo(d, ecl, sunLon, sunR, ::mercury)
        result["Венера"] = planetGeo(d, ecl, sunLon, sunR, ::venus)
        result["Марс"] = planetGeo(d, ecl, sunLon, sunR, ::mars)
        result["Юпитер"] = planetGeo(d, ecl, sunLon, sunR, ::jupiter)
        result["Сатурн"] = planetGeo(d, ecl, sunLon, sunR, ::saturn)
        result["Уран"] = planetGeo(d, ecl, sunLon, sunR, ::uranus)
        result["Нептун"] = planetGeo(d, ecl, sunLon, sunR, ::neptune)
        return result
    }

    /** Асцендент (градусы), нужен часовой пояс, широта, долгота места. */
    fun ascendant(d: Double, latDeg: Double, lonDeg: Double): Double {
        val ecl = 23.4393 - 3.563e-7 * d
        // Средняя долгота Солнца для звёздного времени
        val s = sun(d)
        val w = 282.9404 + 4.70935e-5 * d
        val Ls = rev(s.M + w)
        val gmst0 = rev(Ls + 180.0)
        val ut = (d - floor(d)) * 360.0 // доля суток → градусы
        val ramc = rev(gmst0 + ut + lonDeg)
        val obl = ecl * RAD
        val ramcR = ramc * RAD
        val latR = latDeg * RAD
        // Стандартная формула эклиптической долготы асцендента
        val asc = atan2(
            cos(ramcR),
            -(sin(ramcR) * cos(obl) + Math.tan(latR) * sin(obl))
        ) / RAD
        return rev(asc)
    }

    fun signOf(lon: Double): String = SIGNS[(rev(lon) / 30.0).toInt() % 12]

    fun degInSign(lon: Double): Double = rev(lon) % 30.0

    /** Юлианский день → параметр d (дни от эпохи 2000-01-01 00:00 UT). */
    fun dayNumber(cal: Calendar): Double {
        val utc = cal.clone() as Calendar
        utc.timeZone = TimeZone.getTimeZone("UTC")
        val y = utc.get(Calendar.YEAR)
        val m = utc.get(Calendar.MONTH) + 1
        val day = utc.get(Calendar.DAY_OF_MONTH)
        val hour = utc.get(Calendar.HOUR_OF_DAY) +
            utc.get(Calendar.MINUTE) / 60.0 + utc.get(Calendar.SECOND) / 3600.0
        // Формула Schlyter для d
        val dd = 367 * y - 7 * (y + (m + 9) / 12) / 4 + 275 * m / 9 + day - 730530
        return dd + hour / 24.0
    }

    // --- Солнце ---

    private data class Sun(val lon: Double, val r: Double, val M: Double)

    private fun sun(d: Double): Sun {
        val w = 282.9404 + 4.70935e-5 * d
        val e = 0.016709 - 1.151e-9 * d
        val M = rev(356.0470 + 0.9856002585 * d)
        val Mr = M * RAD
        val E = M + (180 / Math.PI) * e * sin(Mr) * (1 + e * cos(Mr))
        val Er = E * RAD
        val xv = cos(Er) - e
        val yv = sqrt(1 - e * e) * sin(Er)
        val v = atan2(yv, xv) / RAD
        val r = sqrt(xv * xv + yv * yv)
        val lon = rev(v + w)
        return Sun(lon, r, M)
    }

    // --- Луна ---

    private fun moonLongitude(d: Double, sunLon: Double): Double {
        val N = rev(125.1228 - 0.0529538083 * d)
        val i = 5.1454
        val w = rev(318.0634 + 0.1643573223 * d)
        val a = 60.2666
        val e = 0.054900
        val M = rev(115.3654 + 13.0649929509 * d)
        val (xg, yg) = helioToGeoMoon(N, i, w, a, e, M)
        var lon = atan2(yg, xg) / RAD

        // Основные периодические возмущения долготы Луны
        val Ms = rev(356.0470 + 0.9856002585 * d) // средняя аномалия Солнца
        val Ls = rev(Ms + 282.9404 + 4.70935e-5 * d)
        val Lm = rev(N + w + M)
        val D = rev(Lm - Ls)
        val F = rev(Lm - N)
        lon += -1.274 * sin((M - 2 * D) * RAD)
        lon += 0.658 * sin((2 * D) * RAD)
        lon += -0.186 * sin(Ms * RAD)
        lon += -0.059 * sin((2 * M - 2 * D) * RAD)
        lon += -0.057 * sin((M - 2 * D + Ms) * RAD)
        lon += 0.053 * sin((M + 2 * D) * RAD)
        lon += 0.046 * sin((2 * D - Ms) * RAD)
        lon += 0.041 * sin((M - Ms) * RAD)
        lon += -0.035 * sin(D * RAD)
        lon += -0.031 * sin((M + Ms) * RAD)
        lon += -0.015 * sin((2 * F - 2 * D) * RAD)
        lon += 0.011 * sin((M - 4 * D) * RAD)
        return rev(lon)
    }

    private fun helioToGeoMoon(
        N: Double, i: Double, w: Double, a: Double, e: Double, M: Double
    ): Pair<Double, Double> {
        val Mr = M * RAD
        var E = M + (180 / Math.PI) * e * sin(Mr) * (1 + e * cos(Mr))
        // одна итерация уточнения
        val Er0 = E * RAD
        E -= (E - (180 / Math.PI) * e * sin(Er0) - M) / (1 - e * cos(Er0))
        val Er = E * RAD
        val xv = a * (cos(Er) - e)
        val yv = a * (sqrt(1 - e * e) * sin(Er))
        val v = atan2(yv, xv)
        val r = sqrt(xv * xv + yv * yv)
        val Nr = N * RAD; val wr = w * RAD; val ir = i * RAD
        val xh = r * (cos(Nr) * cos(v + wr) - sin(Nr) * sin(v + wr) * cos(ir))
        val yh = r * (sin(Nr) * cos(v + wr) + cos(Nr) * sin(v + wr) * cos(ir))
        return xh to yh
    }

    // --- Планеты (гелиоцентрические элементы) ---

    private data class Elem(val N: Double, val i: Double, val w: Double, val a: Double, val e: Double, val M: Double)

    private fun mercury(d: Double) = Elem(
        rev(48.3313 + 3.24587e-5 * d), 7.0047 + 5.00e-8 * d,
        rev(29.1241 + 1.01444e-5 * d), 0.387098, 0.205635 + 5.59e-10 * d,
        rev(168.6562 + 4.0923344368 * d)
    )
    private fun venus(d: Double) = Elem(
        rev(76.6799 + 2.46590e-5 * d), 3.3946 + 2.75e-8 * d,
        rev(54.8910 + 1.38374e-5 * d), 0.723330, 0.006773 - 1.302e-9 * d,
        rev(48.0052 + 1.6021302244 * d)
    )
    private fun mars(d: Double) = Elem(
        rev(49.5574 + 2.11081e-5 * d), 1.8497 - 1.78e-8 * d,
        rev(286.5016 + 2.92961e-5 * d), 1.523688, 0.093405 + 2.516e-9 * d,
        rev(18.6021 + 0.5240207766 * d)
    )
    private fun jupiter(d: Double) = Elem(
        rev(100.4542 + 2.76854e-5 * d), 1.3030 - 1.557e-7 * d,
        rev(273.8777 + 1.64505e-5 * d), 5.20256, 0.048498 + 4.469e-9 * d,
        rev(19.8950 + 0.0830853001 * d)
    )
    private fun saturn(d: Double) = Elem(
        rev(113.6634 + 2.38980e-5 * d), 2.4886 - 1.081e-7 * d,
        rev(339.3939 + 2.97661e-5 * d), 9.55475, 0.055546 - 9.499e-9 * d,
        rev(316.9670 + 0.0334442282 * d)
    )
    private fun uranus(d: Double) = Elem(
        rev(74.0005 + 1.3978e-5 * d), 0.7733 + 1.9e-8 * d,
        rev(96.6612 + 3.0565e-5 * d), 19.18171 - 1.55e-8 * d, 0.047318 + 7.45e-9 * d,
        rev(142.5905 + 0.011725806 * d)
    )
    private fun neptune(d: Double) = Elem(
        rev(131.7806 + 3.0173e-5 * d), 1.7700 - 2.55e-7 * d,
        rev(272.8461 - 6.027e-6 * d), 30.05826 + 3.313e-8 * d, 0.008606 + 2.15e-9 * d,
        rev(260.2471 + 0.005995147 * d)
    )

    private fun planetGeo(
        d: Double, ecl: Double, sunLon: Double, sunR: Double, elemFn: (Double) -> Elem
    ): Double {
        val el = elemFn(d)
        val Mr = el.M * RAD
        var E = el.M + (180 / Math.PI) * el.e * sin(Mr) * (1 + el.e * cos(Mr))
        for (k in 0 until 5) {
            val Er0 = E * RAD
            E -= (E - (180 / Math.PI) * el.e * sin(Er0) - el.M) / (1 - el.e * cos(Er0))
        }
        val Er = E * RAD
        val xv = el.a * (cos(Er) - el.e)
        val yv = el.a * (sqrt(1 - el.e * el.e) * sin(Er))
        val v = atan2(yv, xv)
        val r = sqrt(xv * xv + yv * yv)
        val Nr = el.N * RAD; val wr = el.w * RAD; val ir = el.i * RAD
        // Гелиоцентрические эклиптические координаты
        val xh = r * (cos(Nr) * cos(v + wr) - sin(Nr) * sin(v + wr) * cos(ir))
        val yh = r * (sin(Nr) * cos(v + wr) + cos(Nr) * sin(v + wr) * cos(ir))
        val zh = r * (sin(v + wr) * sin(ir))
        // Гео = гелио планеты + гелио Солнца (Солнце из геоцентрики: -xs,-ys)
        val xs = sunR * cos(sunLon * RAD)
        val ys = sunR * sin(sunLon * RAD)
        val xg = xh + xs
        val yg = yh + ys
        return rev(atan2(yg, xg) / RAD)
    }

    // --- Аспекты ---

    data class Aspect(val transit: String, val natal: String, val type: String, val orb: Double)

    private val ASPECTS = listOf(
        Triple("соединение", 0.0, 6.0),
        Triple("секстиль", 60.0, 4.0),
        Triple("квадрат", 90.0, 5.0),
        Triple("тригон", 120.0, 5.0),
        Triple("оппозиция", 180.0, 6.0),
    )

    /** Аспекты транзитных тел к натальным долготам. Отсортированы по точности. */
    fun aspects(transit: Map<String, Double>, natal: Map<String, Double>): List<Aspect> {
        val out = ArrayList<Aspect>()
        for ((tp, tl) in transit) {
            for ((np, nl) in natal) {
                var diff = abs(rev(tl - nl))
                if (diff > 180) diff = 360 - diff
                for ((name, angle, orb) in ASPECTS) {
                    val delta = abs(diff - angle)
                    if (delta <= orb) out.add(Aspect(tp, np, name, delta))
                }
            }
        }
        return out.sortedBy { it.orb }
    }

    private fun rev(x: Double): Double {
        var v = x % 360.0
        if (v < 0) v += 360.0
        return v
    }
}
