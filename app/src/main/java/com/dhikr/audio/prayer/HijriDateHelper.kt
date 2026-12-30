package com.dhikr.audio.prayer

import java.util.Calendar
import java.util.Locale
import kotlin.math.floor

/**
 * Pure Kotlin tabular Hijri date converter (Kuwaiti algorithm), compatible across API 21–35.
 */
object HijriDateHelper {

    private val HIJRI_MONTHS = arrayOf(
        "المحرم",
        "صفر",
        "ربيع الأول",
        "ربيع الآخر",
        "جمادى الأولى",
        "جمادى الآخرة",
        "رجب",
        "شعبان",
        "رمضان",
        "شوال",
        "ذو القعدة",
        "ذو الحجة"
    )

    fun formatArabicHijri(calendar: Calendar): String {
        val (hy, hm, hd) = gregorianToHijri(
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH)
        )
        val monthName = HIJRI_MONTHS[(hm - 1).coerceIn(0, 11)]
        return String.format(Locale.US, "%d %s %d هـ", hd, monthName, hy)
    }

    fun gregorianToHijri(year: Int, month: Int, day: Int): Triple<Int, Int, Int> {
        var m = month.toDouble()
        var y = year.toDouble()
        if (m < 3.0) {
            y -= 1.0
            m += 12.0
        }
        var a = floor(y / 100.0)
        var b = 2.0 - a + floor(a / 4.0)
        if (y < 1583.0) b = 0.0
        val jd = floor(365.25 * (y + 4716.0)) + floor(30.6001 * (m + 1.0)) + day + b - 1524.0

        val iyear = 10631.0 / 30.0
        val epochAstro = 1948084.0
        val shift1 = 8.01 / 60.0

        var z = jd - epochAstro
        val cyc = floor(z / 10631.0)
        z -= 10631.0 * cyc
        val j = floor((z - shift1) / iyear)
        val iy = 30.0 * cyc + j
        z -= floor(j * iyear + shift1)
        var im = floor((z + 28.5001) / 29.5)
        if (im == 13.0) im = 12.0
        val id = z - floor(29.5001 * im - 29.0)

        return Triple(iy.toInt(), im.toInt().coerceIn(1, 12), id.toInt().coerceIn(1, 30))
    }
}
