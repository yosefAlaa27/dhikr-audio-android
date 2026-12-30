package com.dhikr.audio.ui

import com.dhikr.audio.data.AdhkarCategory

/**
 * Shared actions hosted by [MainActivity] so all 4 tab fragments stay clean and share
 * ActivityResultLaunchers, GPS location fetching, BottomSheets, and permission flows safely.
 */
interface MainHost {
    fun requestGpsLocationUpdate()
    fun openQiblaCompass()
    fun openPrayerOffsetsEditor()
    fun openIntervalPicker()
    fun openGlobalSpeedPicker()
    fun openHisnAdhkarBox(category: AdhkarCategory)
    fun openAudioLibrarySheet()
    fun requestEnableFloatingCounter()
    fun disableFloatingCounter()
    fun toggleBackgroundVoiceRecognition()
    fun requestEnableDhikrNotification()
    fun requestEnablePrayerNotification()
    fun openExactAlarmSettings()
    fun requestBatteryExemption()
    fun notifyAllTabsChanged()
}

interface RefreshableTab {
    fun refreshUi()
}
