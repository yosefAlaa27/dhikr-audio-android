package com.dhikr.audio.data

import android.content.Context
import android.content.SharedPreferences

class DhikrPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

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

    var selectionMode: SelectionMode
        get() = SelectionMode.fromStored(prefs.getString(KEY_SELECTION_MODE, null))
        set(value) = prefs.edit().putString(KEY_SELECTION_MODE, value.name).apply()

    var selectedDhikrIds: Set<String>
        get() {
            val stored = prefs.getStringSet(KEY_SELECTED_IDS, null)
            val valid = stored?.filter { DhikrCatalog.findById(it) != null }?.toSet()
            return if (!valid.isNullOrEmpty()) valid else DhikrCatalog.defaultSelectedIds()
        }
        set(value) {
            val valid = value.filter { DhikrCatalog.findById(it) != null }.toSet()
            val safeSet = if (valid.isNotEmpty()) valid else DhikrCatalog.defaultSelectedIds()
            // Pass a fresh HashSet copy to avoid Android SharedPreferences StringSet mutation pitfalls
            prefs.edit().putStringSet(KEY_SELECTED_IDS, HashSet(safeSet)).apply()
        }

    var lastPlayedIndex: Int
        get() = prefs.getInt(KEY_LAST_PLAYED_INDEX, -1)
        set(value) = prefs.edit().putInt(KEY_LAST_PLAYED_INDEX, value).apply()

    var nextTriggerAtMillis: Long
        get() = prefs.getLong(KEY_NEXT_TRIGGER_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_NEXT_TRIGGER_AT, value).apply()

    fun getOrderedSelectedItems(): List<DhikrItem> =
        DhikrCatalog.orderedSelected(selectedDhikrIds)

    fun pickAndAdvanceNextItem(): DhikrItem {
        val activeItems = getOrderedSelectedItems()
        val ids = activeItems.map { it.id }
        val (chosenId, newIndex) = DhikrSelector.pickNextId(
            orderedIds = ids,
            lastIndex = lastPlayedIndex,
            mode = selectionMode
        )
        lastPlayedIndex = newIndex
        return DhikrCatalog.findById(chosenId) ?: activeItems.first()
    }

    companion object {
        private const val PREFS_NAME = "dhikr_audio_prefs"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_INTERVAL_MINUTES = "interval_minutes"
        private const val KEY_SHOW_NOTIFICATION = "show_notification"
        private const val KEY_RESPECT_SILENT_MODE = "respect_silent_mode"
        private const val KEY_VOLUME = "volume"
        private const val KEY_SELECTION_MODE = "selection_mode"
        private const val KEY_SELECTED_IDS = "selected_dhikr_ids"
        private const val KEY_LAST_PLAYED_INDEX = "last_played_index"
        private const val KEY_NEXT_TRIGGER_AT = "next_trigger_at_millis"

        const val DEFAULT_INTERVAL_MINUTES = 15
        const val DEFAULT_VOLUME = 0.9f
        const val MIN_VOLUME = 0.1f
    }
}
