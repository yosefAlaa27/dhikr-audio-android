package com.dhikr.audio.data

import android.content.Context
import android.content.SharedPreferences
import com.dhikr.audio.audio.PlaybackSpeed
import com.dhikr.audio.overlay.FloatingTasbihMath
import org.json.JSONObject

class DhikrPrefs(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val customStore = CustomDhikrStore(appContext)

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var intervalMinutes: Int
        get() = DhikrSelector.clampIntervalMinutes(prefs.getInt(KEY_INTERVAL_MINUTES, DEFAULT_INTERVAL_MINUTES))
        set(value) = prefs.edit()
            .putInt(KEY_INTERVAL_MINUTES, DhikrSelector.clampIntervalMinutes(value))
            .apply()

    /**
     * Default is false: plays spoken audio directly without posting any notification.
     */
    var showNotification: Boolean
        get() = prefs.getBoolean(KEY_SHOW_NOTIFICATION, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_NOTIFICATION, value).apply()

    var respectSilentMode: Boolean
        get() = prefs.getBoolean(KEY_RESPECT_SILENT_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_RESPECT_SILENT_MODE, value).apply()

    var volume: Float
        get() = prefs.getFloat(KEY_VOLUME, DEFAULT_VOLUME).coerceIn(MIN_VOLUME, 1.0f)
        set(value) = prefs.edit().putFloat(KEY_VOLUME, value.coerceIn(MIN_VOLUME, 1.0f)).apply()

    var playbackSpeed: Float
        get() = PlaybackSpeed.clamp(prefs.getFloat(KEY_PLAYBACK_SPEED, PlaybackSpeed.DEFAULT_SPEED))
        set(value) = prefs.edit().putFloat(KEY_PLAYBACK_SPEED, PlaybackSpeed.clamp(value)).apply()

    fun getCustomSpeedOverride(dhikrId: String): Float? {
        val raw = prefs.getString(KEY_PER_DHIKR_SPEEDS, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            if (obj.has(dhikrId)) PlaybackSpeed.clamp(obj.getDouble(dhikrId).toFloat()) else null
        } catch (_: Exception) {
            null
        }
    }

    fun setCustomSpeedOverride(dhikrId: String, speed: Float?) {
        val obj = try {
            JSONObject(prefs.getString(KEY_PER_DHIKR_SPEEDS, null) ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
        if (speed == null) {
            obj.remove(dhikrId)
        } else {
            obj.put(dhikrId, PlaybackSpeed.clamp(speed).toDouble())
        }
        prefs.edit().putString(KEY_PER_DHIKR_SPEEDS, obj.toString()).apply()
    }

    fun getAllSpeedOverrides(): Map<String, Float> {
        val raw = prefs.getString(KEY_PER_DHIKR_SPEEDS, null) ?: return emptyMap()
        val result = mutableMapOf<String, Float>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                result[k] = PlaybackSpeed.clamp(obj.optDouble(k, 1.0).toFloat())
            }
        } catch (_: Exception) {
        }
        return result
    }

    fun getEffectiveSpeed(dhikrId: String): Float =
        getCustomSpeedOverride(dhikrId) ?: playbackSpeed

    // --- Voice Dhikr Recognition Preferences ---

    var voiceSyncFloatingCounter: Boolean
        get() = prefs.getBoolean(KEY_VOICE_SYNC_FLOATING, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_SYNC_FLOATING, value).apply()

    fun getVoiceCountsMap(): Map<String, Int> {
        val raw = prefs.getString(KEY_VOICE_COUNTS, null) ?: return emptyMap()
        val result = mutableMapOf<String, Int>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optInt(k, 0)
                if (v > 0) result[k] = v
            }
        } catch (_: Exception) {
        }
        return result
    }

    fun incrementVoiceCount(dhikrId: String, delta: Int): Int {
        if (delta <= 0) return getVoiceCountsMap()[dhikrId] ?: 0
        val obj = try {
            JSONObject(prefs.getString(KEY_VOICE_COUNTS, null) ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
        val updated = (obj.optInt(dhikrId, 0) + delta).coerceAtMost(999_999)
        obj.put(dhikrId, updated)
        prefs.edit().putString(KEY_VOICE_COUNTS, obj.toString()).apply()
        return updated
    }

    fun getTotalVoiceCount(): Int = getVoiceCountsMap().values.sum()

    fun resetVoiceCounts() {
        prefs.edit().remove(KEY_VOICE_COUNTS).apply()
    }

    var selectionMode: SelectionMode
        get() = SelectionMode.fromStored(prefs.getString(KEY_SELECTION_MODE, null))
        set(value) = prefs.edit().putString(KEY_SELECTION_MODE, value.name).apply()

    var selectedDhikrIds: Set<String>
        get() {
            val customItems = customStore.getCustomItems()
            val stored = prefs.getStringSet(KEY_SELECTED_IDS, null)
            val valid = stored?.filter { DhikrCatalog.findById(it, customItems) != null }?.toSet()
            return if (!valid.isNullOrEmpty()) valid else DhikrCatalog.defaultSelectedIds()
        }
        set(value) {
            val customItems = customStore.getCustomItems()
            val valid = value.filter { DhikrCatalog.findById(it, customItems) != null }.toSet()
            val safeSet = if (valid.isNotEmpty()) valid else DhikrCatalog.defaultSelectedIds()
            prefs.edit().putStringSet(KEY_SELECTED_IDS, HashSet(safeSet)).apply()
        }

    var lastPlayedIndex: Int
        get() = prefs.getInt(KEY_LAST_PLAYED_INDEX, -1)
        set(value) = prefs.edit().putInt(KEY_LAST_PLAYED_INDEX, value).apply()

    var nextTriggerAtMillis: Long
        get() = prefs.getLong(KEY_NEXT_TRIGGER_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_NEXT_TRIGGER_AT, value).apply()

    // --- Floating Transparent Mini Tasbih Counter Preferences ---

    var floatingEnabled: Boolean
        get() = prefs.getBoolean(KEY_FLOATING_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_FLOATING_ENABLED, value).apply()

    var floatingCount: Int
        get() = FloatingTasbihMath.clampCount(prefs.getInt(KEY_FLOATING_COUNT, 0))
        set(value) = prefs.edit().putInt(KEY_FLOATING_COUNT, FloatingTasbihMath.clampCount(value)).apply()

    var floatingDiameterDp: Int
        get() = FloatingTasbihMath.clampDiameterDp(
            prefs.getInt(KEY_FLOATING_DIAMETER_DP, FloatingTasbihMath.DEFAULT_DIAMETER_DP)
        )
        set(value) = prefs.edit()
            .putInt(KEY_FLOATING_DIAMETER_DP, FloatingTasbihMath.clampDiameterDp(value))
            .apply()

    var floatingOpacityPercent: Int
        get() = FloatingTasbihMath.clampOpacityPercent(
            prefs.getInt(KEY_FLOATING_OPACITY, FloatingTasbihMath.DEFAULT_OPACITY_PERCENT)
        )
        set(value) = prefs.edit()
            .putInt(KEY_FLOATING_OPACITY, FloatingTasbihMath.clampOpacityPercent(value))
            .apply()

    var floatingPosX: Int
        get() = prefs.getInt(KEY_FLOATING_X, -1)
        set(value) = prefs.edit().putInt(KEY_FLOATING_X, value).apply()

    var floatingPosY: Int
        get() = prefs.getInt(KEY_FLOATING_Y, 320)
        set(value) = prefs.edit().putInt(KEY_FLOATING_Y, value).apply()

    var floatingDockedSide: FloatingTasbihMath.DockSide
        get() {
            val raw = prefs.getString(KEY_FLOATING_DOCK_SIDE, null)
            return FloatingTasbihMath.DockSide.entries.firstOrNull { it.name == raw }
                ?: FloatingTasbihMath.DockSide.NONE
        }
        set(value) = prefs.edit().putString(KEY_FLOATING_DOCK_SIDE, value.name).apply()

    fun getAllAvailableItems(): List<DhikrItem> =
        DhikrCatalog.allItems(customStore.getCustomItems())

    fun getOrderedSelectedItems(): List<DhikrItem> =
        DhikrCatalog.orderedSelected(selectedDhikrIds, customStore.getCustomItems())

    fun pickAndAdvanceNextItem(): DhikrItem {
        val customItems = customStore.getCustomItems()
        val activeItems = DhikrCatalog.orderedSelected(selectedDhikrIds, customItems)
        val ids = activeItems.map { it.id }
        val (chosenId, newIndex) = DhikrSelector.pickNextId(
            orderedIds = ids,
            lastIndex = lastPlayedIndex,
            mode = selectionMode
        )
        lastPlayedIndex = newIndex
        return DhikrCatalog.findById(chosenId, customItems) ?: activeItems.first()
    }

    companion object {
        private const val PREFS_NAME = "dhikr_audio_prefs"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_INTERVAL_MINUTES = "interval_minutes"
        private const val KEY_SHOW_NOTIFICATION = "show_notification"
        private const val KEY_RESPECT_SILENT_MODE = "respect_silent_mode"
        private const val KEY_VOLUME = "volume"
        private const val KEY_PLAYBACK_SPEED = "playback_speed"
        private const val KEY_PER_DHIKR_SPEEDS = "per_dhikr_speeds_json"
        private const val KEY_VOICE_SYNC_FLOATING = "voice_sync_floating"
        private const val KEY_VOICE_COUNTS = "voice_dhikr_counts_json"
        private const val KEY_SELECTION_MODE = "selection_mode"
        private const val KEY_SELECTED_IDS = "selected_dhikr_ids"
        private const val KEY_LAST_PLAYED_INDEX = "last_played_index"
        private const val KEY_NEXT_TRIGGER_AT = "next_trigger_at_millis"

        private const val KEY_FLOATING_ENABLED = "floating_enabled"
        private const val KEY_FLOATING_COUNT = "floating_count"
        private const val KEY_FLOATING_DIAMETER_DP = "floating_diameter_dp"
        private const val KEY_FLOATING_OPACITY = "floating_opacity_percent"
        private const val KEY_FLOATING_X = "floating_pos_x"
        private const val KEY_FLOATING_Y = "floating_pos_y"
        private const val KEY_FLOATING_DOCK_SIDE = "floating_dock_side"

        const val DEFAULT_INTERVAL_MINUTES = 15
        const val DEFAULT_VOLUME = 0.9f
        const val MIN_VOLUME = 0.1f
    }
}
