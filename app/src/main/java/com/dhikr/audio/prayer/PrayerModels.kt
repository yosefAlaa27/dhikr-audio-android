package com.dhikr.audio.prayer

enum class PrayerType(
    val key: String,
    val arabicName: String,
    val isObligatory: Boolean
) {
    FAJR("fajr", "الفجر", true),
    SUNRISE("sunrise", "الشروق", false),
    DHUHR("dhuhr", "الظهر", true),
    ASR("asr", "العصر", true),
    MAGHRIB("maghrib", "المغرب", true),
    ISHA("isha", "العشاء", true);

    companion object {
        fun fromKey(key: String?): PrayerType? = entries.firstOrNull { it.key == key }
    }
}

enum class CalculationMethod(
    val arabicName: String,
    val fajrAngle: Double,
    val ishaAngle: Double?,
    val ishaMinutesAfterMaghrib: Int?
) {
    EGYPT("الهيئة المصرية العامة للمساحة", 19.5, 17.5, null),
    UMM_AL_QURA("أم القرى (مكة المكرمة)", 18.5, null, 90),
    MWL("رابطة العالم الإسلامي", 18.0, 17.0, null),
    KARACHI("جامعة العلوم الإسلامية بكراتشي", 18.0, 18.0, null),
    ISNA("الجمعية الإسلامية لأمريكا الشمالية", 15.0, 15.0, null);

    companion object {
        fun fromStored(name: String?): CalculationMethod =
            entries.firstOrNull { it.name == name } ?: EGYPT
    }
}

enum class AsrMadhab(
    val arabicName: String,
    val shadowFactor: Int
) {
    STANDARD("الجمهور (الشافعي / المالكي / الحنبلي)", 1),
    HANAFI("المذهب الحنفي", 2);

    companion object {
        fun fromStored(name: String?): AsrMadhab =
            entries.firstOrNull { it.name == name } ?: STANDARD
    }
}

enum class PrayerAlertSound(val arabicName: String) {
    SOFT_DING("نغمة تنبيه هادئة (تن)"),
    TAKBIR("تكبير (الله أكبر)"),
    ADHAN("الأذان الكامل (الحرم المكي)"),
    SILENT("صامت (بدون صوت)");

    companion object {
        fun fromStored(name: String?): PrayerAlertSound =
            entries.firstOrNull { it.name == name } ?: SOFT_DING
    }
}

data class PrayerDaySchedule(
    val fajrMillis: Long,
    val sunriseMillis: Long,
    val dhuhrMillis: Long,
    val asrMillis: Long,
    val maghribMillis: Long,
    val ishaMillis: Long,
    val duhaStartMillis: Long,
    val duhaEndMillis: Long,
    val midnightMillis: Long,
    val lastThirdStartMillis: Long
) {
    fun timeFor(type: PrayerType): Long = when (type) {
        PrayerType.FAJR -> fajrMillis
        PrayerType.SUNRISE -> sunriseMillis
        PrayerType.DHUHR -> dhuhrMillis
        PrayerType.ASR -> asrMillis
        PrayerType.MAGHRIB -> maghribMillis
        PrayerType.ISHA -> ishaMillis
    }
}

data class NextPrayerInfo(
    val type: PrayerType,
    val triggerAtMillis: Long
)

data class QiblaInfo(
    val bearingDegrees: Double,
    val distanceKm: Double
)
