package com.dhikr.audio.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import com.dhikr.audio.R
import com.dhikr.audio.audio.DhikrAudioPlayer
import com.dhikr.audio.audio.PlaybackSpeed
import com.dhikr.audio.data.AdhkarCategory
import com.dhikr.audio.data.CustomDhikrStore
import com.dhikr.audio.data.DhikrItem
import com.dhikr.audio.data.DhikrPrefs
import com.dhikr.audio.data.DhikrSelector
import com.dhikr.audio.data.HisnAdhkarData
import com.dhikr.audio.databinding.ActivityMainBinding
import com.dhikr.audio.databinding.DialogCustomIntervalBinding
import com.dhikr.audio.databinding.DialogNameCustomDhikrBinding
import com.dhikr.audio.databinding.DialogRecordDhikrBinding
import com.dhikr.audio.databinding.SheetAudioLibraryBinding
import com.dhikr.audio.databinding.SheetHisnBoxBinding
import com.dhikr.audio.notification.DhikrNotifier
import com.dhikr.audio.overlay.FloatingTasbihService
import com.dhikr.audio.prayer.PrayerAlarmScheduler
import com.dhikr.audio.prayer.PrayerPrefs
import com.dhikr.audio.scheduler.DhikrScheduler
import com.dhikr.audio.ui.fragments.AdhkarFragment
import com.dhikr.audio.ui.fragments.PrayerFragment
import com.dhikr.audio.ui.fragments.SettingsFragment
import com.dhikr.audio.ui.fragments.TasbihFragment
import com.dhikr.audio.voice.VoiceDhikrService
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.abs

class MainActivity : AppCompatActivity(), MainHost {

    private enum class PendingMicAction { NONE, RECORD_CUSTOM, VOICE_RECOGNIZE }
    private enum class PendingNotifTarget { NONE, DHIKR, PRAYER }

    private lateinit var binding: ActivityMainBinding
    private lateinit var dhikrPrefs: DhikrPrefs
    private lateinit var prayerPrefs: PrayerPrefs
    private lateinit var customStore: CustomDhikrStore

    private var awaitingOverlayPermission = false
    private var pendingMicAction = PendingMicAction.NONE
    private var pendingNotifTarget = PendingNotifTarget.NONE
    private var lastShownVoiceError = ""
    private var activeTabId: Int = R.id.nav_prayer

    // Live sheet reference if Audio Library sheet is currently open
    private var activeAudioAdapter: DhikrListAdapter? = null
    private var activeAudioSheetBinding: SheetAudioLibraryBinding? = null

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val target = pendingNotifTarget
        pendingNotifTarget = PendingNotifTarget.NONE
        if (granted) {
            DhikrNotifier.ensureChannel(this)
            when (target) {
                PendingNotifTarget.DHIKR -> dhikrPrefs.showNotification = true
                PendingNotifTarget.PRAYER -> prayerPrefs.prayerShowNotification = true
                PendingNotifTarget.NONE -> {}
            }
        } else {
            when (target) {
                PendingNotifTarget.DHIKR -> dhikrPrefs.showNotification = false
                PendingNotifTarget.PRAYER -> prayerPrefs.prayerShowNotification = false
                PendingNotifTarget.NONE -> {}
            }
            Toast.makeText(this, R.string.toast_notification_permission_denied, Toast.LENGTH_LONG).show()
        }
        notifyAllTabsChanged()
    }

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingMicAction
        pendingMicAction = PendingMicAction.NONE
        if (granted) {
            when (action) {
                PendingMicAction.RECORD_CUSTOM -> showRecordDhikrDialog()
                PendingMicAction.VOICE_RECOGNIZE -> startBackgroundVoiceService()
                PendingMicAction.NONE -> {}
            }
        } else {
            val msgRes = if (action == PendingMicAction.VOICE_RECOGNIZE) {
                R.string.toast_voice_mic_required
            } else {
                R.string.toast_mic_permission_denied
            }
            Toast.makeText(this, msgRes, Toast.LENGTH_LONG).show()
        }
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val ok = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (ok) {
            fetchGpsLocationInternal()
        } else {
            Toast.makeText(this, R.string.gps_permission_denied, Toast.LENGTH_LONG).show()
        }
    }

    private val importAudioLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            showNameImportedDhikrDialog(uri)
        }
    }

    private val liveStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val err = VoiceDhikrService.lastErrorMessage
            if (err.isNotBlank() && err != lastShownVoiceError) {
                lastShownVoiceError = err
                Toast.makeText(this@MainActivity, err, Toast.LENGTH_LONG).show()
            } else if (err.isBlank()) {
                lastShownVoiceError = ""
            }
            notifyAllTabsChanged()
            refreshOpenAudioSheet()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dhikrPrefs = DhikrPrefs(this)
        prayerPrefs = PrayerPrefs(this)
        customStore = CustomDhikrStore(this)

        applyEdgeToEdgeInsets()
        setupBottomNavigation(savedInstanceState)

        // Ensure prayer time alerts are scheduled cleanly
        PrayerAlarmScheduler.scheduleNextPrayer(this)
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter().apply {
            addAction(DhikrScheduler.ACTION_SCHEDULE_UPDATED)
            addAction(FloatingTasbihService.ACTION_FLOATING_STATE_CHANGED)
            addAction(VoiceDhikrService.ACTION_VOICE_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(
            this,
            liveStateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onResume() {
        super.onResume()
        if (dhikrPrefs.isEnabled && dhikrPrefs.nextTriggerAtMillis <= System.currentTimeMillis()) {
            DhikrScheduler.scheduleNext(this)
        }
        if (awaitingOverlayPermission) {
            awaitingOverlayPermission = false
            if (FloatingTasbihService.canDrawOverlays(this)) {
                dhikrPrefs.floatingEnabled = true
                FloatingTasbihService.show(this)
            } else {
                dhikrPrefs.floatingEnabled = false
            }
        } else if (dhikrPrefs.floatingEnabled && !FloatingTasbihService.canDrawOverlays(this)) {
            dhikrPrefs.floatingEnabled = false
        }
        notifyAllTabsChanged()
    }

    override fun onStop() {
        super.onStop()
        try {
            unregisterReceiver(liveStateReceiver)
        } catch (_: IllegalArgumentException) {
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_ACTIVE_TAB, activeTabId)
    }

    private fun applyEdgeToEdgeInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.fragmentContainer.setPadding(0, bars.top, 0, 0)
            binding.bottomNavigation.setPadding(0, 0, 0, bars.bottom)
            insets
        }
    }

    private fun setupBottomNavigation(savedInstanceState: Bundle?) {
        activeTabId = savedInstanceState?.getInt(KEY_ACTIVE_TAB, R.id.nav_prayer) ?: R.id.nav_prayer

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            switchTab(item.itemId)
            true
        }

        if (savedInstanceState == null) {
            binding.bottomNavigation.selectedItemId = activeTabId
            switchTab(activeTabId, animate = false)
        }
    }

    private fun switchTab(tabId: Int, animate: Boolean = true) {
        activeTabId = tabId
        val tag = "tab_$tabId"
        val existing = supportFragmentManager.findFragmentByTag(tag)
        val fragment: Fragment = existing ?: when (tabId) {
            R.id.nav_prayer -> PrayerFragment()
            R.id.nav_adhkar -> AdhkarFragment()
            R.id.nav_tasbih -> TasbihFragment()
            R.id.nav_settings -> SettingsFragment()
            else -> PrayerFragment()
        }

        val tx = supportFragmentManager.beginTransaction()
        if (animate) {
            tx.setCustomAnimations(R.anim.tab_fade_in, R.anim.tab_fade_out)
        }
        tx.replace(R.id.fragmentContainer, fragment, tag)
        tx.commit()
    }

    override fun notifyAllTabsChanged() {
        val current = supportFragmentManager.findFragmentById(R.id.fragmentContainer)
        (current as? RefreshableTab)?.refreshUi()
    }

    // ==================== GPS & QIBLA ====================

    override fun requestGpsLocationUpdate() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            fetchGpsLocationInternal()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchGpsLocationInternal() {
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm == null) {
            Toast.makeText(this, R.string.gps_failed, Toast.LENGTH_SHORT).show()
            return
        }

        Toast.makeText(this, R.string.gps_updating, Toast.LENGTH_SHORT).show()

        // Try best cached last-known location immediately for snappy response
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        var bestCached: Location? = null
        for (p in providers) {
            try {
                val loc = lm.getLastKnownLocation(p)
                if (loc != null && (bestCached == null || loc.time > bestCached.time)) {
                    bestCached = loc
                }
            } catch (_: Exception) {
            }
        }
        if (bestCached != null) {
            applyNewLocation(bestCached)
        }

        // Also request a fresh single update cleanly
        val activeProvider = when {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> null
        }

        if (activeProvider == null) {
            if (bestCached == null) {
                Toast.makeText(this, R.string.gps_failed, Toast.LENGTH_LONG).show()
            }
            return
        }

        try {
            val handler = Handler(Looper.getMainLooper())
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    try {
                        lm.removeUpdates(this)
                    } catch (_: Exception) {
                    }
                    applyNewLocation(location)
                }

                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }
            lm.requestLocationUpdates(activeProvider, 0L, 0f, listener, Looper.getMainLooper())
            handler.postDelayed({
                try {
                    lm.removeUpdates(listener)
                } catch (_: Exception) {
                }
            }, 10_000L)
        } catch (_: Exception) {
            if (bestCached == null) {
                Toast.makeText(this, R.string.gps_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun applyNewLocation(loc: Location) {
        prayerPrefs.latitude = loc.latitude
        prayerPrefs.longitude = loc.longitude
        prayerPrefs.hasGpsFix = true
        prayerPrefs.locationName = String.format(Locale.US, "%.2f°, %.2f°", loc.latitude, loc.longitude)
        PrayerAlarmScheduler.scheduleNextPrayer(this)
        notifyAllTabsChanged()

        // Resolve readable city name asynchronously via Android Geocoder
        thread {
            val label = try {
                @Suppress("DEPRECATION")
                val list = Geocoder(this, Locale("ar")).getFromLocation(loc.latitude, loc.longitude, 1)
                val addr = list?.firstOrNull()
                val city = addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea
                val country = addr?.countryName
                when {
                    !city.isNullOrBlank() && !country.isNullOrBlank() -> "$city، $country"
                    !city.isNullOrBlank() -> city
                    !country.isNullOrBlank() -> country
                    else -> null
                }
            } catch (_: Exception) {
                null
            }
            runOnUiThread {
                if (!label.isNullOrBlank()) {
                    prayerPrefs.locationName = label
                }
                notifyAllTabsChanged()
                Toast.makeText(this, R.string.gps_updated, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun openQiblaCompass() {
        QiblaBottomSheetDialog(this) {
            requestGpsLocationUpdate()
        }.show()
    }

    override fun openPrayerOffsetsEditor() {
        PrayerOffsetsDialog.show(this) {
            notifyAllTabsChanged()
        }
    }

    // ==================== ADHKAR BOXES & AUDIO LIBRARY ====================

    override fun openHisnAdhkarBox(category: AdhkarCategory) {
        val sheetBinding = SheetHisnBoxBinding.inflate(layoutInflater)
        val sheetHeight = (resources.displayMetrics.heightPixels * 0.88).toInt()
        sheetBinding.root.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            sheetHeight
        )
        val dialog = BottomSheetDialog(this)
        dialog.setContentView(sheetBinding.root)
        dialog.behavior.peekHeight = sheetHeight
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true

        sheetBinding.tvHisnBoxTitle.text = category.arabicTitle
        sheetBinding.tvHisnBoxSubtitle.text = "${category.arabicSubtitle} • اضغط على البطاقة للعد"

        lateinit var hisnAdapter: HisnDhikrAdapter
        hisnAdapter = HisnDhikrAdapter(HisnAdhkarData.byCategory(category)) { entry ->
            val resId = entry.audioResId ?: return@HisnDhikrAdapter
            if (DhikrAudioPlayer.currentlyPlayingId == entry.id) {
                DhikrAudioPlayer.stop()
                hisnAdapter.setPlayingId(null)
            } else {
                hisnAdapter.setPlayingId(entry.id)
                DhikrAudioPlayer.play(
                    context = this,
                    item = DhikrItem(entry.id, entry.text, entry.source, rawResId = resId),
                    volume = dhikrPrefs.volume,
                    checkEnvironment = false,
                    respectSilentMode = false,
                    speed = dhikrPrefs.playbackSpeed
                ) {
                    hisnAdapter.setPlayingId(DhikrAudioPlayer.currentlyPlayingId)
                }
            }
        }

        sheetBinding.recyclerHisnBox.layoutManager = LinearLayoutManager(this)
        sheetBinding.recyclerHisnBox.adapter = hisnAdapter
        sheetBinding.btnHisnResetAll.setOnClickListener {
            hisnAdapter.resetAllCounts()
        }
        dialog.setOnDismissListener {
            DhikrAudioPlayer.stop()
        }
        dialog.show()
    }

    override fun openAudioLibrarySheet() {
        val sheetBinding = SheetAudioLibraryBinding.inflate(layoutInflater)
        val sheetHeight = (resources.displayMetrics.heightPixels * 0.88).toInt()
        sheetBinding.root.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            sheetHeight
        )
        val dialog = BottomSheetDialog(this)
        dialog.setContentView(sheetBinding.root)
        dialog.behavior.peekHeight = sheetHeight
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true

        val audioAdapter = DhikrListAdapter(
            items = dhikrPrefs.getAllAvailableItems(),
            selectedIds = dhikrPrefs.selectedDhikrIds,
            globalSpeed = dhikrPrefs.playbackSpeed,
            speedOverrides = dhikrPrefs.getAllSpeedOverrides(),
            voiceCounts = dhikrPrefs.getVoiceCountsMap(),
            onToggleItem = { item, checked -> handleDhikrToggle(item, checked) },
            onPreviewClick = { item -> handleAudioPreviewClick(item) },
            onSpeedClick = { item -> showItemSpeedPickerDialog(item) },
            onDeleteCustom = { item -> handleDeleteCustom(item) }
        )

        activeAudioAdapter = audioAdapter
        activeAudioSheetBinding = sheetBinding

        sheetBinding.recyclerAudioLibrary.layoutManager = LinearLayoutManager(this)
        sheetBinding.recyclerAudioLibrary.adapter = audioAdapter
        sheetBinding.recyclerAudioLibrary.addItemDecoration(
            DividerItemDecoration(this, DividerItemDecoration.VERTICAL)
        )
        sheetBinding.tvSheetSelectedCount.text =
            getString(R.string.adhkar_selected_count, dhikrPrefs.selectedDhikrIds.size)

        sheetBinding.btnSheetSelectAll.setOnClickListener {
            val allIds = dhikrPrefs.getAllAvailableItems().map { it.id }.toSet()
            dhikrPrefs.selectedDhikrIds = allIds
            refreshOpenAudioSheet()
            notifyAllTabsChanged()
        }
        sheetBinding.btnSheetImport.setOnClickListener {
            try {
                importAudioLauncher.launch(arrayOf("audio/*"))
            } catch (_: Exception) {
                Toast.makeText(this, R.string.toast_custom_import_failed, Toast.LENGTH_SHORT).show()
            }
        }
        sheetBinding.btnSheetRecord.setOnClickListener {
            if (VoiceDhikrService.isRunning) VoiceDhikrService.stop(this)
            if (VoiceDhikrService.hasMicPermission(this)) {
                showRecordDhikrDialog()
            } else {
                pendingMicAction = PendingMicAction.RECORD_CUSTOM
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        sheetBinding.btnSheetWritten.setOnClickListener {
            showAddWrittenDhikrDialog()
        }

        dialog.setOnDismissListener {
            activeAudioAdapter = null
            activeAudioSheetBinding = null
            DhikrAudioPlayer.stop()
            notifyAllTabsChanged()
        }
        dialog.show()
    }

    private fun refreshOpenAudioSheet() {
        val adp = activeAudioAdapter ?: return
        adp.updateState(
            newItems = dhikrPrefs.getAllAvailableItems(),
            newSelectedIds = dhikrPrefs.selectedDhikrIds,
            newGlobalSpeed = dhikrPrefs.playbackSpeed,
            newSpeedOverrides = dhikrPrefs.getAllSpeedOverrides(),
            newVoiceCounts = dhikrPrefs.getVoiceCountsMap()
        )
        adp.setPlayingId(DhikrAudioPlayer.currentlyPlayingId)
        activeAudioSheetBinding?.tvSheetSelectedCount?.text =
            getString(R.string.adhkar_selected_count, dhikrPrefs.selectedDhikrIds.size)
    }

    private fun handleDhikrToggle(item: DhikrItem, shouldSelect: Boolean) {
        val current = dhikrPrefs.selectedDhikrIds.toMutableSet()
        if (shouldSelect) {
            current.add(item.id)
        } else {
            if (current.size <= 1 && item.id in current) {
                Toast.makeText(this, R.string.toast_keep_one_dhikr, Toast.LENGTH_SHORT).show()
                refreshOpenAudioSheet()
                return
            }
            current.remove(item.id)
        }
        dhikrPrefs.selectedDhikrIds = current
        refreshOpenAudioSheet()
        notifyAllTabsChanged()
    }

    private fun handleAudioPreviewClick(item: DhikrItem) {
        if (DhikrAudioPlayer.currentlyPlayingId == item.id) {
            DhikrAudioPlayer.stop()
            activeAudioAdapter?.setPlayingId(null)
            return
        }
        activeAudioAdapter?.setPlayingId(item.id)
        DhikrAudioPlayer.play(
            context = this,
            item = item,
            volume = dhikrPrefs.volume,
            checkEnvironment = false,
            respectSilentMode = false,
            speed = dhikrPrefs.getEffectiveSpeed(item.id)
        ) {
            activeAudioAdapter?.setPlayingId(DhikrAudioPlayer.currentlyPlayingId)
        }
    }

    private fun handleDeleteCustom(item: DhikrItem) {
        if (DhikrAudioPlayer.currentlyPlayingId == item.id) {
            DhikrAudioPlayer.stop()
        }
        customStore.deleteCustomItem(item.id)
        dhikrPrefs.setCustomSpeedOverride(item.id, null)
        val sel = dhikrPrefs.selectedDhikrIds.toMutableSet().apply { remove(item.id) }
        dhikrPrefs.selectedDhikrIds = sel
        refreshOpenAudioSheet()
        notifyAllTabsChanged()
        Toast.makeText(this, R.string.toast_custom_deleted, Toast.LENGTH_SHORT).show()
    }

    // ==================== PICKERS (INTERVAL / SPEED / CUSTOM DHIKR) ====================

    override fun openIntervalPicker() {
        val presets = listOf(1, 5, 10, 15, 30, 60, 120)
        val labels = (presets.map { DhikrSelector.formatIntervalArabic(it) } + "وقت مخصص…").toTypedArray()
        val cur = dhikrPrefs.intervalMinutes
        val checked = presets.indexOf(cur).let { if (it >= 0) it else presets.size }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.section_interval_title)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                dialog.dismiss()
                if (which < presets.size) {
                    applyNewInterval(presets[which])
                } else {
                    showCustomIntervalDialog()
                }
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun showCustomIntervalDialog() {
        val dialogBinding = DialogCustomIntervalBinding.inflate(layoutInflater)
        dialogBinding.etCustomMinutes.setText(dhikrPrefs.intervalMinutes.toString())

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_custom_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.dialog_save, null)
            .setNegativeButton(R.string.dialog_cancel, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val parsed = dialogBinding.etCustomMinutes.text?.toString()?.trim()?.toIntOrNull()
                if (parsed == null || parsed < DhikrSelector.MIN_INTERVAL_MINUTES || parsed > DhikrSelector.MAX_INTERVAL_MINUTES) {
                    dialogBinding.tilCustomMinutes.error = getString(R.string.error_invalid_minutes)
                    return@setOnClickListener
                }
                applyNewInterval(parsed)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun applyNewInterval(minutes: Int) {
        dhikrPrefs.intervalMinutes = DhikrSelector.clampIntervalMinutes(minutes)
        if (dhikrPrefs.isEnabled) {
            DhikrScheduler.scheduleNext(this)
        }
        notifyAllTabsChanged()
    }

    override fun openGlobalSpeedPicker() {
        val presets = PlaybackSpeed.PRESETS
        val labels = presets.map { PlaybackSpeed.formatLabel(it) }.toTypedArray()
        val snapped = PlaybackSpeed.snapToNearestPreset(dhikrPrefs.playbackSpeed)
        val checked = presets.indexOfFirst { abs(it - snapped) < 0.01f }.coerceAtLeast(0)

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.setting_speed_row)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                dhikrPrefs.playbackSpeed = presets[which]
                refreshOpenAudioSheet()
                notifyAllTabsChanged()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun showItemSpeedPickerDialog(item: DhikrItem) {
        val globalLabel = PlaybackSpeed.formatLabel(dhikrPrefs.playbackSpeed)
        val labels = arrayOf(
            getString(R.string.speed_default_option, globalLabel),
            getString(R.string.speed_100),
            getString(R.string.speed_125),
            getString(R.string.speed_150),
            getString(R.string.speed_175),
            getString(R.string.speed_200)
        )
        val currentOverride = dhikrPrefs.getCustomSpeedOverride(item.id)
        val checked = if (currentOverride == null) {
            0
        } else {
            val snapped = PlaybackSpeed.snapToNearestPreset(currentOverride)
            val idx = PlaybackSpeed.PRESETS.indexOfFirst { abs(it - snapped) < 0.01f }
            if (idx >= 0) idx + 1 else 0
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.dialog_item_speed_title, item.title))
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                if (which == 0) {
                    dhikrPrefs.setCustomSpeedOverride(item.id, null)
                } else {
                    dhikrPrefs.setCustomSpeedOverride(item.id, PlaybackSpeed.PRESETS[which - 1])
                }
                refreshOpenAudioSheet()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun showAddWrittenDhikrDialog() {
        val dialogBinding = DialogNameCustomDhikrBinding.inflate(layoutInflater)
        dialogBinding.tilCustomName.hint = getString(R.string.dialog_written_hint)
        val speedMap = mapOf(
            R.id.chipCustomSpeed100 to 1.0f,
            R.id.chipCustomSpeed125 to 1.25f,
            R.id.chipCustomSpeed150 to 1.5f,
            R.id.chipCustomSpeed175 to 1.75f,
            R.id.chipCustomSpeed200 to 2.0f
        )
        val defSnapped = PlaybackSpeed.snapToNearestPreset(dhikrPrefs.playbackSpeed)
        dialogBinding.chipGroupCustomSpeed.check(
            speedMap.entries.firstOrNull { abs(it.value - defSnapped) < 0.01f }?.key ?: R.id.chipCustomSpeed100
        )

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_written_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.dialog_save, null)
            .setNegativeButton(R.string.dialog_cancel, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val text = dialogBinding.etCustomName.text?.toString()?.trim().orEmpty()
                if (text.isBlank()) {
                    dialogBinding.tilCustomName.error = getString(R.string.error_empty_name)
                    return@setOnClickListener
                }
                val saved = customStore.saveWrittenItem(text)
                val chosen = speedMap[dialogBinding.chipGroupCustomSpeed.checkedChipId]
                if (chosen != null && abs(chosen - dhikrPrefs.playbackSpeed) > 0.01f) {
                    dhikrPrefs.setCustomSpeedOverride(saved.id, chosen)
                }
                dhikrPrefs.selectedDhikrIds = dhikrPrefs.selectedDhikrIds + saved.id
                refreshOpenAudioSheet()
                notifyAllTabsChanged()
                Toast.makeText(this, R.string.toast_custom_added, Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showNameImportedDhikrDialog(uri: Uri) {
        val dialogBinding = DialogNameCustomDhikrBinding.inflate(layoutInflater)
        val guessed = customStore.queryDisplayName(uri)
        if (guessed.isNotBlank()) dialogBinding.etCustomName.setText(guessed)

        val speedMap = mapOf(
            R.id.chipCustomSpeed100 to 1.0f,
            R.id.chipCustomSpeed125 to 1.25f,
            R.id.chipCustomSpeed150 to 1.5f,
            R.id.chipCustomSpeed175 to 1.75f,
            R.id.chipCustomSpeed200 to 2.0f
        )
        val defSnapped = PlaybackSpeed.snapToNearestPreset(dhikrPrefs.playbackSpeed)
        dialogBinding.chipGroupCustomSpeed.check(
            speedMap.entries.firstOrNull { abs(it.value - defSnapped) < 0.01f }?.key ?: R.id.chipCustomSpeed100
        )

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_import_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.dialog_save, null)
            .setNegativeButton(R.string.dialog_cancel, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val title = dialogBinding.etCustomName.text?.toString()?.trim().orEmpty()
                if (title.isBlank()) {
                    dialogBinding.tilCustomName.error = getString(R.string.error_empty_name)
                    return@setOnClickListener
                }
                val saved = customStore.importFromUri(uri, title)
                if (saved != null) {
                    val chosen = speedMap[dialogBinding.chipGroupCustomSpeed.checkedChipId]
                    if (chosen != null && abs(chosen - dhikrPrefs.playbackSpeed) > 0.01f) {
                        dhikrPrefs.setCustomSpeedOverride(saved.id, chosen)
                    }
                    dhikrPrefs.selectedDhikrIds = dhikrPrefs.selectedDhikrIds + saved.id
                    refreshOpenAudioSheet()
                    notifyAllTabsChanged()
                    Toast.makeText(this, R.string.toast_custom_added, Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                } else {
                    Toast.makeText(this, R.string.toast_custom_import_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
        dialog.show()
    }

    private fun showRecordDhikrDialog() {
        val dialogBinding = DialogRecordDhikrBinding.inflate(layoutInflater)
        val handler = Handler(Looper.getMainLooper())
        var recorder: MediaRecorder? = null
        var recordedFile: File? = null
        var isRecording = false
        var elapsedSeconds = 0
        var savedSuccessfully = false

        val recSpeedMap = mapOf(
            R.id.chipRecSpeed100 to 1.0f,
            R.id.chipRecSpeed125 to 1.25f,
            R.id.chipRecSpeed150 to 1.5f,
            R.id.chipRecSpeed175 to 1.75f,
            R.id.chipRecSpeed200 to 2.0f
        )
        val defSnapped = PlaybackSpeed.snapToNearestPreset(dhikrPrefs.playbackSpeed)
        dialogBinding.chipGroupRecordSpeed.check(
            recSpeedMap.entries.firstOrNull { abs(it.value - defSnapped) < 0.01f }?.key ?: R.id.chipRecSpeed100
        )

        fun chosenRecSpeed(): Float =
            recSpeedMap[dialogBinding.chipGroupRecordSpeed.checkedChipId] ?: dhikrPrefs.playbackSpeed

        val ticker = object : Runnable {
            override fun run() {
                if (!isRecording) return
                elapsedSeconds += 1
                dialogBinding.tvRecordStatus.text = getString(R.string.record_status_recording, elapsedSeconds)
                if (elapsedSeconds >= 20) dialogBinding.btnRecordToggle.performClick()
                else handler.postDelayed(this, 1000L)
            }
        }

        fun releaseRecorder() {
            handler.removeCallbacks(ticker)
            recorder?.let { r ->
                try { r.stop() } catch (_: Exception) {}
                try { r.reset() } catch (_: Exception) {}
                try { r.release() } catch (_: Exception) {}
            }
            recorder = null
            isRecording = false
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_record_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.dialog_save, null)
            .setNegativeButton(R.string.dialog_cancel, null)
            .create()

        dialogBinding.btnRecordToggle.setOnClickListener {
            if (!isRecording) {
                DhikrAudioPlayer.stop()
                recordedFile?.delete()
                val target = customStore.createRecordingTargetFile()
                try {
                    val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this)
                    else @Suppress("DEPRECATION") MediaRecorder()
                    mr.setAudioSource(MediaRecorder.AudioSource.MIC)
                    mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    mr.setAudioSamplingRate(44100)
                    mr.setAudioEncodingBitRate(96000)
                    mr.setOutputFile(target.absolutePath)
                    mr.prepare()
                    mr.start()
                    recorder = mr
                    recordedFile = target
                    isRecording = true
                    elapsedSeconds = 0
                    dialogBinding.btnRecordToggle.setText(R.string.btn_stop_record)
                    dialogBinding.btnRecordToggle.setIconResource(R.drawable.ic_stop)
                    dialogBinding.btnRecordPreview.isEnabled = false
                    dialogBinding.tvRecordStatus.text = getString(R.string.record_status_recording, 0)
                    handler.postDelayed(ticker, 1000L)
                } catch (_: Exception) {
                    target.delete()
                    releaseRecorder()
                    Toast.makeText(this, R.string.toast_record_failed, Toast.LENGTH_SHORT).show()
                }
            } else {
                releaseRecorder()
                dialogBinding.btnRecordToggle.setText(R.string.btn_start_record)
                dialogBinding.btnRecordToggle.setIconResource(R.drawable.ic_mic)
                val f = recordedFile
                if (f != null && f.exists() && f.length() > 1200L) {
                    dialogBinding.btnRecordPreview.isEnabled = true
                    dialogBinding.tvRecordStatus.text = getString(R.string.record_status_done, elapsedSeconds.coerceAtLeast(1))
                } else {
                    f?.delete()
                    recordedFile = null
                    dialogBinding.btnRecordPreview.isEnabled = false
                    dialogBinding.tvRecordStatus.setText(R.string.toast_record_too_short)
                }
            }
        }

        dialogBinding.btnRecordPreview.setOnClickListener {
            val f = recordedFile ?: return@setOnClickListener
            if (f.exists()) DhikrAudioPlayer.playFilePreview(this, f.absolutePath, dhikrPrefs.volume, chosenRecSpeed())
        }

        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                if (isRecording) dialogBinding.btnRecordToggle.performClick()
                val title = dialogBinding.etRecordName.text?.toString()?.trim().orEmpty()
                if (title.isBlank()) {
                    dialogBinding.tilRecordName.error = getString(R.string.error_empty_name)
                    return@setOnClickListener
                }
                val f = recordedFile
                if (f == null || !f.exists() || f.length() < 1200L) {
                    Toast.makeText(this, R.string.toast_record_too_short, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val saved = customStore.saveRecordedItem(title, f)
                val chosen = chosenRecSpeed()
                if (abs(chosen - dhikrPrefs.playbackSpeed) > 0.01f) {
                    dhikrPrefs.setCustomSpeedOverride(saved.id, chosen)
                }
                savedSuccessfully = true
                dhikrPrefs.selectedDhikrIds = dhikrPrefs.selectedDhikrIds + saved.id
                refreshOpenAudioSheet()
                notifyAllTabsChanged()
                Toast.makeText(this, R.string.toast_custom_added, Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }

        dialog.setOnDismissListener {
            releaseRecorder()
            DhikrAudioPlayer.stop()
            if (!savedSuccessfully) recordedFile?.delete()
        }
        dialog.show()
    }

    // ==================== FLOATING / VOICE / SYSTEM PERMISSIONS ====================

    override fun requestEnableFloatingCounter() {
        if (FloatingTasbihService.canDrawOverlays(this)) {
            dhikrPrefs.floatingEnabled = true
            FloatingTasbihService.show(this)
            notifyAllTabsChanged()
        } else {
            awaitingOverlayPermission = true
            notifyAllTabsChanged()
            Toast.makeText(this, R.string.floating_permission_toast, Toast.LENGTH_LONG).show()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    )
                } catch (_: Exception) {
                }
            }
        }
    }

    override fun disableFloatingCounter() {
        dhikrPrefs.floatingEnabled = false
        FloatingTasbihService.hide(this)
        notifyAllTabsChanged()
    }

    override fun toggleBackgroundVoiceRecognition() {
        if (VoiceDhikrService.isRunning) {
            VoiceDhikrService.stop(this)
            notifyAllTabsChanged()
        } else if (VoiceDhikrService.hasMicPermission(this)) {
            startBackgroundVoiceService()
        } else {
            pendingMicAction = PendingMicAction.VOICE_RECOGNIZE
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startBackgroundVoiceService() {
        DhikrAudioPlayer.stop()
        VoiceDhikrService.start(this)
        if (dhikrPrefs.voiceSyncFloatingCounter) {
            if (FloatingTasbihService.canDrawOverlays(this)) {
                dhikrPrefs.floatingEnabled = true
                FloatingTasbihService.show(this)
                Toast.makeText(this, R.string.toast_voice_bg_started, Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, R.string.toast_voice_enable_overlay_hint, Toast.LENGTH_LONG).show()
            }
        } else {
            Toast.makeText(this, R.string.toast_voice_bg_started, Toast.LENGTH_LONG).show()
        }
        notifyAllTabsChanged()
    }

    override fun requestEnableDhikrNotification() {
        requestNotificationFor(PendingNotifTarget.DHIKR)
    }

    override fun requestEnablePrayerNotification() {
        requestNotificationFor(PendingNotifTarget.PRAYER)
    }

    private fun requestNotificationFor(target: PendingNotifTarget) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !DhikrNotifier.hasNotificationPermission(this)
        ) {
            pendingNotifTarget = target
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            DhikrNotifier.ensureChannel(this)
            when (target) {
                PendingNotifTarget.DHIKR -> dhikrPrefs.showNotification = true
                PendingNotifTarget.PRAYER -> prayerPrefs.prayerShowNotification = true
                PendingNotifTarget.NONE -> {}
            }
            notifyAllTabsChanged()
        }
    }

    override fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
                )
            } catch (_: Exception) {
            }
        }
    }

    @SuppressLint("BatteryLife")
    override fun requestBatteryExemption() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            )
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        private const val KEY_ACTIVE_TAB = "active_tab_id"
    }
}
