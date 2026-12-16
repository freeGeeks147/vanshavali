package com.vanshavali.core.calendar

import com.vanshavali.core.model.HinduDate
import com.vanshavali.core.model.Paksha
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Positions of the sun and moon, from the shortened series in Jean Meeus, "Astronomical Algorithms"
 * (chapters 25 and 47). The moon is good to about 0.01°, so a tithi boundary (12° of elongation)
 * comes out within a few minutes of a printed panchang.
 */
object Astro {
    private const val DEG = PI / 180

    fun julianDay(instant: Instant): Double = instant.epochSecond / 86400.0 + instant.nano / 86400e9 + 2440587.5

    fun instantOf(julianDay: Double): Instant {
        val seconds = (julianDay - 2440587.5) * 86400.0
        return Instant.ofEpochSecond(floor(seconds).toLong(), ((seconds - floor(seconds)) * 1e9).toLong())
    }

    private fun centuries(jd: Double) = (jd - 2451545.0) / 36525.0

    fun norm(degrees: Double): Double = ((degrees % 360.0) + 360.0) % 360.0

    /** Apparent geocentric longitude of the sun, degrees (tropical). */
    fun sunLongitude(jd: Double): Double {
        val t = centuries(jd)
        val l0 = 280.46646 + 36000.76983 * t + 0.0003032 * t * t
        val m = (357.52911 + 35999.05029 * t - 0.0001537 * t * t) * DEG
        val c = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(m) +
            (0.019993 - 0.000101 * t) * sin(2 * m) + 0.000289 * sin(3 * m)
        val omega = (125.04 - 1934.136 * t) * DEG
        return norm(l0 + c - 0.00569 - 0.00478 * sin(omega))
    }

    // Periodic terms for the moon's longitude: multiples of D, M, M', F and the coefficient (1e-6 degrees).
    private val MOON_TERMS = arrayOf(
        intArrayOf(0, 0, 1, 0, 6288774), intArrayOf(2, 0, -1, 0, 1274027), intArrayOf(2, 0, 0, 0, 658314),
        intArrayOf(0, 0, 2, 0, 213618), intArrayOf(0, 1, 0, 0, -185116), intArrayOf(0, 0, 0, 2, -114332),
        intArrayOf(2, 0, -2, 0, 58793), intArrayOf(2, -1, -1, 0, 57066), intArrayOf(2, 0, 1, 0, 53322),
        intArrayOf(2, -1, 0, 0, 45758), intArrayOf(0, 1, -1, 0, -40923), intArrayOf(1, 0, 0, 0, -34720),
        intArrayOf(0, 1, 1, 0, -30383), intArrayOf(2, 0, 0, -2, 15327), intArrayOf(0, 0, 1, 2, -12528),
        intArrayOf(0, 0, 1, -2, 10980), intArrayOf(4, 0, -1, 0, 10675), intArrayOf(0, 0, 3, 0, 10034),
        intArrayOf(4, 0, -2, 0, 8548), intArrayOf(2, 1, -1, 0, -7888), intArrayOf(2, 1, 0, 0, -6766),
        intArrayOf(1, 0, -1, 0, -5163), intArrayOf(1, 1, 0, 0, 4987), intArrayOf(2, -1, 1, 0, 4036),
        intArrayOf(2, 0, 2, 0, 3994), intArrayOf(4, 0, 0, 0, 3861), intArrayOf(2, 0, -3, 0, 3665),
        intArrayOf(0, 1, -2, 0, -2689), intArrayOf(2, 0, -1, 2, -2602), intArrayOf(2, -1, -2, 0, 2390),
        intArrayOf(1, 0, 1, 0, -2348), intArrayOf(2, -2, 0, 0, 2236), intArrayOf(0, 1, 2, 0, -2120),
        intArrayOf(0, 2, 0, 0, -2069), intArrayOf(2, -2, -1, 0, 2048), intArrayOf(2, 0, 1, -2, -1773),
        intArrayOf(2, 0, 0, 2, -1595), intArrayOf(4, -1, -1, 0, 1215), intArrayOf(0, 0, 2, 2, -1110),
        intArrayOf(3, 0, -1, 0, -892), intArrayOf(2, 1, 1, 0, -810), intArrayOf(4, -1, -2, 0, 759),
        intArrayOf(0, 2, -1, 0, -713), intArrayOf(2, 2, -1, 0, -700), intArrayOf(2, 1, -2, 0, 691),
        intArrayOf(2, -1, 0, -2, 596), intArrayOf(4, 0, 1, 0, 549), intArrayOf(0, 0, 4, 0, 537),
        intArrayOf(4, -1, 0, 0, 520), intArrayOf(1, 0, -2, 0, -487), intArrayOf(2, 1, 0, -2, -399),
        intArrayOf(0, 0, 2, -2, -381), intArrayOf(1, 1, 1, 0, 351), intArrayOf(3, 0, -2, 0, -340),
        intArrayOf(4, 0, -3, 0, 330), intArrayOf(2, -1, 2, 0, 327), intArrayOf(0, 2, 1, 0, -323),
        intArrayOf(1, 1, -1, 0, 299), intArrayOf(2, 0, 3, 0, 294),
    )

    /** Apparent geocentric longitude of the moon, degrees (tropical). */
    fun moonLongitude(jd: Double): Double {
        val t = centuries(jd)
        val lp = 218.3164477 + 481267.88123421 * t - 0.0015786 * t * t
        val d = (297.8501921 + 445267.1114034 * t - 0.0018819 * t * t) * DEG
        val m = (357.5291092 + 35999.0502909 * t - 0.0001536 * t * t) * DEG
        val mp = (134.9633964 + 477198.8675055 * t + 0.0087414 * t * t) * DEG
        val f = (93.2720950 + 483202.0175233 * t - 0.0036539 * t * t) * DEG
        val e = 1 - 0.002516 * t - 0.0000074 * t * t
        var sum = 0.0
        for (term in MOON_TERMS) {
            val arg = term[0] * d + term[1] * m + term[2] * mp + term[3] * f
            val eFactor = when (abs(term[1])) { 1 -> e; 2 -> e * e; else -> 1.0 }
            sum += term[4] * eFactor * sin(arg)
        }
        val a1 = (119.75 + 131.849 * t) * DEG
        val a2 = (53.09 + 479264.290 * t) * DEG
        sum += 3958 * sin(a1) + 1962 * sin(lp * DEG - f) + 318 * sin(a2)
        val omega = (125.04452 - 1934.136261 * t) * DEG
        val nutation = -0.004778 * sin(omega) // the main term; the same shift is in sunLongitude
        return norm(lp + sum / 1e6 + nutation)
    }

    /** Moon minus sun, 0..360. 0 is new moon, 180 full moon; each tithi is 12°. */
    fun elongation(jd: Double): Double = norm(moonLongitude(jd) - sunLongitude(jd))

    /** Lahiri ayanamsa, degrees: tropical longitude minus this is the sidereal (nirayana) longitude. */
    fun ayanamsa(jd: Double): Double = 23.85306 + 1.39663 * centuries(jd)

    fun siderealSunLongitude(jd: Double): Double = norm(sunLongitude(jd) - ayanamsa(jd))

    /** The moment, near [jdGuess] (within ~10 days), when the elongation equals [target] degrees. */
    fun elongationCrossing(jdGuess: Double, target: Double): Double {
        var jd = jdGuess
        repeat(12) {
            var diff = norm(elongation(jd) - target)
            if (diff > 180) diff -= 360
            val step = diff / 12.19 // the moon gains about 12.19° a day on the sun
            jd -= step
            if (abs(step) < 1e-6) return jd
        }
        return jd
    }

    /** Sunrise (UTC instant) on [date] at the given place, using the standard -0.833° altitude. */
    fun sunrise(date: LocalDate, latitude: Double, longitude: Double): Instant {
        // Start from 6:00 local mean time and refine once.
        var jd = julianDay(date.atStartOfDay().toInstant(ZoneOffset.UTC)) + 0.25 - longitude / 360.0
        repeat(2) {
            val t = centuries(jd)
            val lambda = sunLongitude(jd) * DEG
            val epsilon = (23.439291 - 0.0130042 * t) * DEG
            val alpha = Astro.norm(atan2(cos(epsilon) * sin(lambda), cos(lambda)) / DEG)
            val delta = asin(sin(epsilon) * sin(lambda))
            val l0 = norm(280.46646 + 36000.76983 * t)
            var eot = l0 - 0.0057183 - alpha // degrees
            if (eot > 180) eot -= 360
            if (eot < -180) eot += 360
            val phi = latitude * DEG
            val cosH = (sin(-0.833 * DEG) - sin(phi) * sin(delta)) / (cos(phi) * cos(delta))
            val h = acos(cosH.coerceIn(-1.0, 1.0)) / DEG
            val noonUtcHours = 12.0 - longitude / 15.0 - eot / 15.0
            val riseUtcHours = noonUtcHours - h / 15.0
            jd = julianDay(date.atStartOfDay().toInstant(ZoneOffset.UTC)) + riseUtcHours / 24.0
        }
        return instantOf(jd)
    }

    /** Sunset, from sunrise by symmetry about local noon (accurate to a minute or two). */
    fun daylightHours(date: LocalDate, latitude: Double): Double {
        val jd = julianDay(date.atStartOfDay().toInstant(ZoneOffset.UTC)) + 0.25
        val t = centuries(jd)
        val lambda = sunLongitude(jd) * DEG
        val epsilon = (23.439291 - 0.0130042 * t) * DEG
        val delta = asin(sin(epsilon) * sin(lambda))
        val phi = latitude * DEG
        val cosH = (sin(-0.833 * DEG) - sin(phi) * sin(delta)) / (cos(phi) * cos(delta))
        return 2 * acos(cosH.coerceIn(-1.0, 1.0)) / DEG / 15.0
    }
}

/** A place for sunrise. Ujjain is the traditional reference of Indian astronomy. */
data class Place(val latitude: Double, val longitude: Double) {
    companion object {
        val NEW_DELHI = Place(28.6139, 77.2090)
        val UJJAIN = Place(23.1765, 75.7885)
    }
}

/** When in the day the tithi is read: sunrise for most observances, the afternoon (aparahna) for shraddh. */
enum class Observance { SUNRISE, APARAHNA }

/** The Hindu date of one civil day. [adhik] marks an intercalary (adhik / purushottam) month. */
data class HinduDay(val date: LocalDate, val hindu: HinduDate, val adhik: Boolean)

/**
 * Panchang for a range of days: tithi, paksha and lunar month (amanta, with adhik maas).
 *
 * Results match printed panchangs on nearly every day; when a tithi starts or ends within minutes
 * of sunrise, a local panchang may differ by a day, so the app says "about" and leaves the final
 * word to the family's own panchang or pandit.
 */
class Panchang(
    private val from: LocalDate,
    private val days: Int,
    private val place: Place = Place.NEW_DELHI,
) {
    private val newMoons: List<Double>
    private val sunriseDays: List<HinduDay>
    private val aparahnaDays: List<HinduDay>

    init {
        require(days in 1..2000)
        val startJd = Astro.julianDay(from.minusDays(40).atStartOfDay().toInstant(ZoneOffset.UTC))
        val endJd = startJd + days + 80
        val list = ArrayList<Double>()
        // First new moon before the range, then step one synodic month at a time.
        var nm = Astro.elongationCrossing(startJd - Astro.elongation(startJd) / 12.19, 0.0)
        while (nm < endJd) {
            list += nm
            nm = Astro.elongationCrossing(nm + 29.53, 0.0)
        }
        newMoons = list
        sunriseDays = (0 until days).map { dayAt(from.plusDays(it.toLong()), Observance.SUNRISE) }
        aparahnaDays = (0 until days).map { dayAt(from.plusDays(it.toLong()), Observance.APARAHNA) }
    }

    val lastDate: LocalDate get() = from.plusDays(days - 1L)

    private fun observanceJd(date: LocalDate, observance: Observance): Double {
        val rise = Astro.julianDay(Astro.sunrise(date, place.latitude, place.longitude))
        return when (observance) {
            Observance.SUNRISE -> rise
            // Aparahna is the 4th of the day's five parts; take its middle.
            Observance.APARAHNA -> rise + Astro.daylightHours(date, place.latitude) * 0.7 / 24.0
        }
    }

    private fun dayAt(date: LocalDate, observance: Observance): HinduDay {
        val jd = observanceJd(date, observance)
        val tithiIndex = (Astro.elongation(jd) / 12.0).toInt().coerceIn(0, 29) // 0..29
        val i = newMoons.indexOfLast { it <= jd }
        val start = newMoons[i]
        val end = newMoons[i + 1]
        val rasiStart = (Astro.siderealSunLongitude(start) / 30).toInt()
        val rasiEnd = (Astro.siderealSunLongitude(end) / 30).toInt()
        // A lunar month is named after the solar sign the sun is in when it begins (Meena → Chaitra).
        // When the sun changes no sign during the month, it is an adhik month.
        val month = (rasiStart + 1) % 12 + 1
        val paksha = if (tithiIndex < 15) Paksha.SHUKLA else Paksha.KRISHNA
        return HinduDay(date, HinduDate(month, paksha, tithiIndex % 15 + 1), adhik = rasiStart == rasiEnd)
    }

    private fun table(observance: Observance) = if (observance == Observance.SUNRISE) sunriseDays else aparahnaDays

    /** The Hindu date of [date] (which must be within the range). */
    fun day(date: LocalDate, observance: Observance = Observance.SUNRISE): HinduDay? {
        val index = java.time.temporal.ChronoUnit.DAYS.between(from, date)
        return table(observance).getOrNull(index.toInt())
    }

    /**
     * Civil days in the range that fall on [target], skipping adhik months. When the tithi is
     * "kshaya" (never current at the observance time), the day it was skipped over is used.
     */
    fun occurrences(target: HinduDate, observance: Observance = Observance.SUNRISE): List<LocalDate> {
        val list = table(observance)
        val result = ArrayList<LocalDate>()
        val targetIndex = ordinal(target)
        for (i in list.indices) {
            val d = list[i]
            if (d.adhik) continue
            if (d.hindu == target) {
                if (result.lastOrNull() != d.date.minusDays(1)) result += d.date // a repeated (vriddhi) tithi counts once
                continue
            }
            // Kshaya: yesterday was before the target, today is after it, in the same month.
            val prev = list.getOrNull(i - 1) ?: continue
            if (prev.adhik || prev.hindu.month != target.month || d.hindu.month != target.month) continue
            if (ordinal(prev.hindu) < targetIndex && ordinal(d.hindu) > targetIndex) result += d.date
        }
        return result
    }

    fun next(target: HinduDate, onOrAfter: LocalDate, observance: Observance = Observance.SUNRISE): LocalDate? =
        occurrences(target, observance).firstOrNull { !it.isBefore(onOrAfter) }

    private fun ordinal(h: HinduDate) = (if (h.paksha == Paksha.SHUKLA) 0 else 15) + h.tithi

    companion object {
        /** Pitru Paksha: Krishna paksha of Bhadrapada (amanta), i.e. Ashwin Krishna in North India. */
        const val PITRU_PAKSHA_MONTH = 6

        /** The Hindu date of a single day (e.g. a date of passing), read at [observance]. */
        fun dateOf(date: LocalDate, observance: Observance = Observance.SUNRISE, place: Place = Place.NEW_DELHI): HinduDay =
            Panchang(date, 1, place).day(date, observance)!!
    }
}
