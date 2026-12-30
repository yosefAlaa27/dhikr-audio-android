package com.dhikr.audio.prayer

import android.content.Context
import android.content.SharedPreferences

class PrayerPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var latitude: Double
        get() = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_LAT, java.lang.Double.doubleToRawLongBits(DEFAULT_LAT))
        )
        set(value) = prefs.edit().putLong(KEY_LAT, java.lang.Double.doubleToRawLongBits(value)).apply()

    var longitude: Double
        get() = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_LNG, java.lang.Double.doubleToRawLongBits(DEFAULT_LNG))
        )
        set(value) = prefs.edit().putLong(KEY_LNG, java.lang.Double.doubleToRawLongBits(value)).apply()

    var locationName: String
        get() = prefs.getString(KEY_LOCATION_NAME, DEFAULT_LOCATION_NAME) ?: DEFAULT_LOCATION_NAME
        set(value) = prefs.edit().putString(KEY_LOCATION_NAME, value).apply()

    var hasGpsFix: Boolean
        get() = prefs.getBoolean(KEY_HAS_GPS_FIX, false)
        set(value) = prefs.edit().putBoolean(KEY_HAS_GPS_FIX, value).apply()

    var calculationMethod: CalculationMethod
        get() = CalculationMethod.fromStored(prefs.getString(KEY_METHOD, null))
        set(value) = prefs.edit().putString(KEY_METHOD, value.name).apply()

    var asrMadhab: AsrMadhab
        get() = AsrMadhab.fromStored(prefs.getString(KEY_MADHAB, null))
        set(value) = prefs.edit().putString(KEY_MADHAB, value.name).apply()

    /**
     * false = 12-hour format (AM/PM, English digits), true = 24-hour format (English digits).
     */
    var use24HourClock: Boolean
        get() = prefs.getBoolean(KEY_USE_24H, false)
        set(value) = prefs.edit().putBoolean(KEY_USE_24H, value).apply()

    var prayerAlertsEnabled: Boolean
        get() = prefs.getBoolean(KEY_PRAYER_ALERTS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_PRAYER_ALERTS_ENABLED, value).apply()

    var prayerAlertSound: PrayerAlertSound
        get() = PrayerAlertSound.fromStored(prefs.getString(KEY_PRAYER_ALERT_SOUND, null))
        set(value) = prefs.edit().putString(KEY_PRAYER_ALERT_SOUND, value.name).apply()

    /**
     * Default false: plays the gentle chime / Takbir / Adhan directly WITHOUT showing a notification.
     */
    var prayerShowNotification: Boolean
        get() = prefs.getBoolean(KEY_PRAYER_SHOW_NOTIF, false)
        set(value) = prefs.edit().putBoolean(KEY_PRAYER_SHOW_NOTIF, value).apply()

    fun isPrayerEnabled(type: PrayerType): Boolean =
        prefs.getBoolean("prayer_enabled_${type.key}", type.isObligatory)

    fun setPrayerEnabled(type: PrayerType, enabled: Boolean) {
        prefs.edit().putBoolean("prayer_enabled_${type.key}", enabled).apply()
    }

    fun getPrayerOffsetMinutes(type: PrayerType): Int =
        PrayerTimesCalculator.clampOffsetMinutes(prefs.getInt("prayer_offset_${type.key}", 0))

    fun setPrayerOffsetMinutes(type: PrayerType, minutes: Int) {
        prefs.edit()
            .putInt("prayer_offset_${type.key}", PrayerTimesCalculator.clampOffsetMinutes(minutes))
            .apply()
    }

    fun getAllOffsetsMap(): Map<PrayerType, Int> =
        PrayerType.entries.associateWith { getPrayerOffsetMinutes(it) }

    // --- In-App Interactive Tasbih Preferences ---

    var inAppTasbihCount: Int
        get() = prefs.getInt(KEY_TASBIH_COUNT, 0).coerceIn(0, 9999)
        set(value) = prefs.edit().putInt(KEY_TASBIH_COUNT, value.coerceIn(0, 9999)).apply()

    var inAppTasbihTarget: Int
        get() = prefs.getInt(KEY_TASBIH_TARGET, 33).coerceIn(1, 9999)
        set(value) = prefs.edit().putInt(KEY_TASBIH_TARGET, value.coerceIn(1, 9999)).apply()

    var inAppTasbihPhrase: String
        get() = prefs.getString(KEY_TASBIH_PHRASE, "سبحان الله") ?: "سبحان الله"
        set(value) = prefs.edit().putString(KEY_TASBIH_PHRASE, value).apply()

    companion object {
        private const val PREFS_NAME = "dhikr_prayer_prefs"
        private const val KEY_LAT = "lat_bits"
        private const val KEY_LNG = "lng_bits"
        private const val KEY_LOCATION_NAME = "location_name"
        private const val KEY_HAS_GPS_FIX = "has_gps_fix"
        private const val KEY_METHOD = "calc_method"
        private const val KEY_MADHAB = "asr_madhab"
        private const val KEY_USE_24H = "use_24h_clock"
        private const val KEY_PRAYER_ALERTS_ENABLED = "prayer_alerts_enabled"
        private const val KEY_PRAYER_ALERT_SOUND = "prayer_alert_sound"
        private const val KEY_PRAYER_SHOW_NOTIF = "prayer_show_notif"

        private const val KEY_TASBIH_COUNT = "in_app_tasbih_count"
        private const val KEY_TASBIH_TARGET = "in_app_tasbih_target"
        private const val KEY_TASBIH_PHRASE = "in_app_tasbih_phrase"

        const val DEFAULT_LAT = 30.0444
        const val DEFAULT_LNG = 31.2357
        const val DEFAULT_LOCATION_NAME = "القاهرة، مصر (افتراضي)"
    }
}
