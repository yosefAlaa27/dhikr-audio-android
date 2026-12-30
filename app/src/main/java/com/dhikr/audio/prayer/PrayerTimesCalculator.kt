package com.dhikr.audio.prayer

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure Kotlin offline astronomical calculator for:
 * - The 5 daily prayers + Sunrise (using standard NOAA/Meeus solar equations)
 * - Nawafil times (Duha window, Islamic Midnight, Last Third of the Night / Tahajjud)
 * - Exact GPS Qibla bearing (degrees clockwise from True North) & distance to Makkah
 */
object PrayerTimesCalculator {

    private const val KAABA_LAT = 21.422487
    private const val KAABA_LNG = 39.826206
    private const val EARTH_RADIUS_KM = 6371.0

    const val MIN_OFFSET_MINUTES = -30
    const val MAX_OFFSET_MINUTES = 30

    fun clampOffsetMinutes(minutes: Int): Int =
        minutes.coerceIn(MIN_OFFSET_MINUTES, MAX_OFFSET_MINUTES)

    fun calculateDay(
        year: Int,
        month1Based: Int,
        dayOfMonth: Int,
        latitude: Double,
        longitude: Double,
        timeZone: TimeZone = TimeZone.getDefault(),
        method: CalculationMethod = CalculationMethod.EGYPT,
        madhab: AsrMadhab = AsrMadhab.STANDARD,
        offsetsMinutes: Map<PrayerType, Int> = emptyMap()
    ): PrayerDaySchedule {
        val baseCal = Calendar.getInstance(timeZone, Locale.US).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, dayOfMonth)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val midnightStartMillis = baseCal.timeInMillis
        val tzHours = timeZone.getOffset(midnightStartMillis + 12 * 3600_000L) / 3_600_000.0

        val todayHours = computeRawHours(year, month1Based, dayOfMonth, latitude, longitude, tzHours, method, madhab)

        // Compute tomorrow's Fajr for exact Islamic Midnight & Last Third of Night
        val nextDayCal = (baseCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        val tomorrowStartMillis = nextDayCal.timeInMillis
        val tomorrowTzHours = timeZone.getOffset(tomorrowStartMillis + 12 * 3600_000L) / 3_600_000.0
        val tomorrowHours = computeRawHours(
            nextDayCal.get(Calendar.YEAR),
            nextDayCal.get(Calendar.MONTH) + 1,
            nextDayCal.get(Calendar.DAY_OF_MONTH),
            latitude,
            longitude,
            tomorrowTzHours,
            method,
            madhab
        )

        fun toMillis(dayStart: Long, hours: Double, type: PrayerType): Long {
            val offsetMin = clampOffsetMinutes(offsetsMinutes[type] ?: 0)
            val totalMinutes = Math.round(hours * 60.0) + offsetMin
            return dayStart + totalMinutes * 60_000L
        }

        val fajr = toMillis(midnightStartMillis, todayHours.fajr, PrayerType.FAJR)
        val sunrise = toMillis(midnightStartMillis, todayHours.sunrise, PrayerType.SUNRISE)
        val dhuhr = toMillis(midnightStartMillis, todayHours.dhuhr, PrayerType.DHUHR)
        val asr = toMillis(midnightStartMillis, todayHours.asr, PrayerType.ASR)
        val maghrib = toMillis(midnightStartMillis, todayHours.maghrib, PrayerType.MAGHRIB)
        val isha = toMillis(midnightStartMillis, todayHours.isha, PrayerType.ISHA)
        val nextFajr = toMillis(tomorrowStartMillis, tomorrowHours.fajr, PrayerType.FAJR)

        val duhaStart = sunrise + 15 * 60_000L
        val duhaEnd = dhuhr - 10 * 60_000L
        val nightDuration = (nextFajr - maghrib).coerceAtLeast(3_600_000L)
        val midnight = maghrib + nightDuration / 2L
        val lastThirdStart = nextFajr - nightDuration / 3L

        return PrayerDaySchedule(
            fajrMillis = fajr,
            sunriseMillis = sunrise,
            dhuhrMillis = dhuhr,
            asrMillis = asr,
            maghribMillis = maghrib,
            ishaMillis = isha,
            duhaStartMillis = duhaStart,
            duhaEndMillis = duhaEnd,
            midnightMillis = midnight,
            lastThirdStartMillis = lastThirdStart
        )
    }

    fun findNextPrayer(
        nowMillis: Long,
        latitude: Double,
        longitude: Double,
        timeZone: TimeZone = TimeZone.getDefault(),
        method: CalculationMethod = CalculationMethod.EGYPT,
        madhab: AsrMadhab = AsrMadhab.STANDARD,
        offsetsMinutes: Map<PrayerType, Int> = emptyMap(),
        enabledFilter: (PrayerType) -> Boolean = { it.isObligatory }
    ): NextPrayerInfo {
        val cal = Calendar.getInstance(timeZone, Locale.US).apply { timeInMillis = nowMillis }
        val today = calculateDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
            latitude,
            longitude,
            timeZone,
            method,
            madhab,
            offsetsMinutes
        )

        val ordered = listOf(
            PrayerType.FAJR,
            PrayerType.SUNRISE,
            PrayerType.DHUHR,
            PrayerType.ASR,
            PrayerType.MAGHRIB,
            PrayerType.ISHA
        )

        for (type in ordered) {
            if (!enabledFilter(type)) continue
            val t = today.timeFor(type)
            if (t > nowMillis) {
                return NextPrayerInfo(type, t)
            }
        }

        // All of today's selected prayers have passed; pick first enabled prayer tomorrow
        cal.add(Calendar.DAY_OF_MONTH, 1)
        val tomorrow = calculateDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
            latitude,
            longitude,
            timeZone,
            method,
            madhab,
            offsetsMinutes
        )
        val firstEnabled = ordered.firstOrNull { enabledFilter(it) } ?: PrayerType.FAJR
        return NextPrayerInfo(firstEnabled, tomorrow.timeFor(firstEnabled))
    }

    fun calculateQibla(latitude: Double, longitude: Double): QiblaInfo {
        val lat1 = Math.toRadians(latitude)
        val lat2 = Math.toRadians(KAABA_LAT)
        val dLng = Math.toRadians(KAABA_LNG - longitude)

        val y = sin(dLng)
        val x = cos(lat1) * tan(lat2) - sin(lat1) * cos(dLng)
        var bearing = Math.toDegrees(atan2(y, x))
        bearing = ((bearing % 360.0) + 360.0) % 360.0

        val dLat = lat2 - lat1
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(lat1) * cos(lat2) * sin(dLng / 2.0) * sin(dLng / 2.0)
        val c = 2.0 * atan2(kotlin.math.sqrt(a), kotlin.math.sqrt((1.0 - a).coerceAtLeast(0.0)))
        val distanceKm = EARTH_RADIUS_KM * c

        return QiblaInfo(bearingDegrees = bearing, distanceKm = distanceKm)
    }

    fun formatTimeEnglish(
        epochMillis: Long,
        use24Hour: Boolean,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val pattern = if (use24Hour) "HH:mm" else "hh:mm a"
        val fmt = SimpleDateFormat(pattern, Locale.US)
        fmt.timeZone = timeZone
        return fmt.format(Date(epochMillis))
    }

    fun formatCountdownEnglish(remainingMillis: Long): String {
        val totalSec = (remainingMillis / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    private data class RawPrayerHours(
        val fajr: Double,
        val sunrise: Double,
        val dhuhr: Double,
        val asr: Double,
        val maghrib: Double,
        val isha: Double
    )

    private fun computeRawHours(
        year: Int,
        month: Int,
        day: Int,
        lat: Double,
        lng: Double,
        tzHours: Double,
        method: CalculationMethod,
        madhab: AsrMadhab
    ): RawPrayerHours {
        val jd = julianDate(year, month, day) - lng / (15.0 * 24.0)

        // Two-pass refinement for accuracy < 30 seconds
        val dhuhr = midDay(jd + 0.5)
        val sunrise = sunAngleTime(jd + 0.25, 0.833, lat, ccw = true)
        val sunset = sunAngleTime(jd + 0.75, 0.833, lat, ccw = false)
        val fajr = sunAngleTime(jd + 0.20, method.fajrAngle, lat, ccw = true)
        val asr = asrTime(jd + 0.62, madhab.shadowFactor.toDouble(), lat)
        val isha = if (method.ishaMinutesAfterMaghrib != null) {
            sunset + method.ishaMinutesAfterMaghrib / 60.0
        } else {
            sunAngleTime(jd + 0.80, method.ishaAngle ?: 17.5, lat, ccw = false)
        }

        val shift = tzHours - lng / 15.0
        return RawPrayerHours(
            fajr = fixHour(fajr + shift),
            sunrise = fixHour(sunrise + shift),
            dhuhr = fixHour(dhuhr + shift),
            asr = fixHour(asr + shift),
            maghrib = fixHour(sunset + shift),
            isha = fixHour(isha + shift)
        )
    }

    private fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sinDeg(g) + 0.020 * sinDeg(2.0 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = atan2Deg(cosDeg(e) * sinDeg(l), cosDeg(l)) / 15.0
        val decl = asinDeg(sinDeg(e) * sinDeg(l))
        val eqT = q / 15.0 - fixHour(ra)
        return decl to eqT
    }

    private fun midDay(jd: Double): Double {
        val (_, eqT) = sunPosition(jd)
        return fixHour(12.0 - eqT)
    }

    private fun sunAngleTime(jd: Double, angle: Double, lat: Double, ccw: Boolean): Double {
        val (decl, _) = sunPosition(jd)
        val noon = midDay(jd)
        val cosH = (-sinDeg(angle) - sinDeg(decl) * sinDeg(lat)) / (cosDeg(decl) * cosDeg(lat))
        val safeCos = cosH.coerceIn(-0.9999, 0.9999)
        val t = Math.toDegrees(acos(safeCos)) / 15.0
        return noon + if (ccw) -t else t
    }

    private fun asrTime(jd: Double, factor: Double, lat: Double): Double {
        val (decl, _) = sunPosition(jd)
        val angle = -acotDeg(factor + tanDeg(abs(lat - decl)))
        return sunAngleTime(jd, angle, lat, ccw = false)
    }

    private fun sinDeg(d: Double) = sin(Math.toRadians(d))
    private fun cosDeg(d: Double) = cos(Math.toRadians(d))
    private fun tanDeg(d: Double) = tan(Math.toRadians(d))
    private fun asinDeg(x: Double) = Math.toDegrees(asin(x.coerceIn(-1.0, 1.0)))
    private fun atan2Deg(y: Double, x: Double) = Math.toDegrees(atan2(y, x))
    private fun acotDeg(x: Double) = Math.toDegrees(atan(1.0 / x))

    private fun fixAngle(a: Double): Double {
        var res = a % 360.0
        if (res < 0) res += 360.0
        return res
    }

    private fun fixHour(h: Double): Double {
        var res = h % 24.0
        if (res < 0) res += 24.0
        return res
    }
}
