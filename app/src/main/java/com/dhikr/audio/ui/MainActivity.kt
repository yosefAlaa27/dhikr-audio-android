package com.dhikr.audio.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import com.dhikr.audio.R
import com.dhikr.audio.audio.DhikrAudioPlayer
import com.dhikr.audio.audio.PlaybackSpeed
import com.dhikr.audio.data.CustomDhikrStore
import com.dhikr.audio.data.DhikrItem
import com.dhikr.audio.data.DhikrPrefs
import com.dhikr.audio.data.DhikrSelector
import com.dhikr.audio.data.SelectionMode
import com.dhikr.audio.databinding.ActivityMainBinding
import com.dhikr.audio.databinding.DialogCustomIntervalBinding
import com.dhikr.audio.databinding.DialogNameCustomDhikrBinding
import com.dhikr.audio.databinding.DialogRecordDhikrBinding
import com.dhikr.audio.notification.DhikrNotifier
import com.dhikr.audio.overlay.FloatingTasbihMath
import com.dhikr.audio.overlay.FloatingTasbihService
import com.dhikr.audio.scheduler.DhikrScheduler
import com.dhikr.audio.voice.DhikrVoiceMatcher
import com.dhikr.audio.voice.VoiceDhikrRecognizer
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private enum class PendingMicAction { NONE, RECORD_CUSTOM, VOICE_RECOGNIZE }

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: DhikrPrefs
    private lateinit var customStore: CustomDhikrStore
    private lateinit var adapter: DhikrListAdapter
    private lateinit var voiceRecognizer: VoiceDhikrRecognizer

    private var suppressListeners = false
    private var awaitingOverlayPermission = false
    private var pendingMicAction = PendingMicAction.NONE

    private val presetIntervals = mapOf(
        R.id.chip1m to 1,
        R.id.chip5m to 5,
        R.id.chip10m to 10,
        R.id.chip15m to 15,
        R.id.chip30m to 30,
        R.id.chip60m to 60,
        R.id.chip120m to 120
    )

    private val globalSpeedChips = mapOf(
        R.id.chipSpeed100 to 1.0f,
        R.id.chipSpeed125 to 1.25f,
        R.id.chipSpeed150 to 1.5f,
        R.id.chipSpeed175 to 1.75f,
        R.id.chipSpeed200 to 2.0f
    )

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            prefs.showNotification = true
            DhikrNotifier.ensureChannel(this)
            updateNotificationUi()
        } else {
            prefs.showNotification = false
            updateNotificationUi()
            Toast.makeText(
                this,
                R.string.toast_notification_permission_denied,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingMicAction
        pendingMicAction = PendingMicAction.NONE
        if (granted) {
            when (action) {
                PendingMicAction.RECORD_CUSTOM -> showRecordDhikrDialog()
                PendingMicAction.VOICE_RECOGNIZE -> startVoiceRecognition()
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

    private val importAudioLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            showNameImportedDhikrDialog(uri)
        }
    }

    private val liveStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                DhikrScheduler.ACTION_SCHEDULE_UPDATED -> updateScheduleStatusUi()
                FloatingTasbihService.ACTION_FLOATING_STATE_CHANGED -> updateFloatingUi()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = DhikrPrefs(this)
        customStore = CustomDhikrStore(this)

        applyEdgeToEdgeInsets()
        setupVoiceRecognizer()
        setupAdhkarList()
        bindUiFromPrefs()
        setupListeners()
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter().apply {
            addAction(DhikrScheduler.ACTION_SCHEDULE_UPDATED)
            addAction(FloatingTasbihService.ACTION_FLOATING_STATE_CHANGED)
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
        if (prefs.isEnabled && prefs.nextTriggerAtMillis <= System.currentTimeMillis()) {
            DhikrScheduler.scheduleNext(this)
        }

        if (awaitingOverlayPermission) {
            awaitingOverlayPermission = false
            if (FloatingTasbihService.canDrawOverlays(this)) {
                prefs.floatingEnabled = true
                FloatingTasbihService.show(this)
            } else {
                prefs.floatingEnabled = false
            }
        } else if (prefs.floatingEnabled && !FloatingTasbihService.canDrawOverlays(this)) {
            prefs.floatingEnabled = false
        }

        updateScheduleStatusUi()
        updateFloatingUi()
        updateVoiceSummaryUi()
        updateReliabilityCard()
        adapter.setPlayingId(DhikrAudioPlayer.currentlyPlayingId)
    }

    override fun onPause() {
        super.onPause()
        if (voiceRecognizer.isListening) {
            voiceRecognizer.stop()
        }
    }

    override fun onStop() {
        super.onStop()
        try {
            unregisterReceiver(liveStateReceiver)
        } catch (_: IllegalArgumentException) {
        }
    }

    override fun onDestroy() {
        voiceRecognizer.stop()
        super.onDestroy()
    }

    private fun applyEdgeToEdgeInsets() {
        val baseHorizontal = resources.displayMetrics.density * 16
        val baseTop = resources.displayMetrics.density * 16
        val baseBottom = resources.displayMetrics.density * 28
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootScroll) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.contentContainer.setPadding(
                baseHorizontal.roundToInt(),
                baseTop.roundToInt() + bars.top,
                baseHorizontal.roundToInt(),
                baseBottom.roundToInt() + bars.bottom
            )
            insets
        }
    }

    private fun setupVoiceRecognizer() {
        voiceRecognizer = VoiceDhikrRecognizer(
            context = this,
            onListeningChanged = { listening ->
                if (listening) {
                    binding.btnVoiceListenToggle.setText(R.string.btn_voice_stop)
                    binding.btnVoiceListenToggle.setIconResource(R.drawable.ic_stop)
                    binding.btnVoiceListenToggle.setBackgroundColor(
                        ContextCompat.getColor(this, R.color.danger_icon)
                    )
                    binding.tvVoiceLiveStatus.setText(R.string.voice_status_listening)
                } else {
                    binding.btnVoiceListenToggle.setText(R.string.btn_voice_start)
                    binding.btnVoiceListenToggle.setIconResource(R.drawable.ic_mic)
                    binding.btnVoiceListenToggle.setBackgroundColor(
                        ContextCompat.getColor(this, R.color.brand_primary)
                    )
                    binding.tvVoiceLiveStatus.setText(R.string.voice_status_idle)
                }
            },
            onPartialTranscript = { partial ->
                binding.tvVoiceLiveStatus.text = getString(R.string.voice_heard_prefix, partial)
            },
            onFinalHypotheses = { hypotheses ->
                val topHeard = hypotheses.firstOrNull().orEmpty()
                if (topHeard.isNotBlank()) {
                    binding.tvVoiceLiveStatus.text = getString(R.string.voice_heard_prefix, topHeard)
                }
                val matches = DhikrVoiceMatcher.matchHypotheses(
                    hypotheses = hypotheses,
                    availableItems = prefs.getAllAvailableItems()
                )
                if (matches.isNotEmpty()) {
                    var totalAdded = 0
                    for (match in matches) {
                        prefs.incrementVoiceCount(match.dhikrId, match.count)
                        totalAdded += match.count
                    }

                    val primary = matches.first()
                    val displayTitle = if (matches.size == 1) {
                        primary.title
                    } else {
                        matches.joinToString(" • ") { it.title }
                    }
                    binding.tvVoiceLastMatched.visibility = View.VISIBLE
                    binding.tvVoiceLastMatched.text =
                        getString(R.string.voice_matched_prefix, displayTitle, totalAdded)
                    binding.root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

                    if (prefs.voiceSyncFloatingCounter) {
                        var current = prefs.floatingCount
                        repeat(totalAdded) {
                            current = FloatingTasbihMath.increment(current)
                        }
                        prefs.floatingCount = current
                        updateFloatingUi()
                        FloatingTasbihService.updateIfRunning(this)
                    }

                    val counts = prefs.getVoiceCountsMap()
                    adapter.updateVoiceCounts(counts)
                    updateVoiceSummaryUi()
                }
            },
            onErrorMessage = { message ->
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
        )
    }

    private fun setupAdhkarList() {
        adapter = DhikrListAdapter(
            items = prefs.getAllAvailableItems(),
            selectedIds = prefs.selectedDhikrIds,
            globalSpeed = prefs.playbackSpeed,
            speedOverrides = prefs.getAllSpeedOverrides(),
            voiceCounts = prefs.getVoiceCountsMap(),
            onToggleItem = { item, checked -> handleDhikrToggle(item, checked) },
            onPreviewClick = { item -> handlePreviewClick(item) },
            onSpeedClick = { item -> showItemSpeedPickerDialog(item) },
            onDeleteCustom = { item -> handleDeleteCustom(item) }
        )
        binding.recyclerAdhkar.layoutManager = LinearLayoutManager(this)
        binding.recyclerAdhkar.adapter = adapter
        binding.recyclerAdhkar.addItemDecoration(
            DividerItemDecoration(this, DividerItemDecoration.VERTICAL)
        )
    }

    private fun bindUiFromPrefs() {
        suppressListeners = true

        binding.switchMasterEnable.isChecked = prefs.isEnabled
        binding.switchRespectSilent.isChecked = prefs.respectSilentMode
        binding.switchVoiceSyncFloating.isChecked = prefs.voiceSyncFloatingCounter

        val volumePercent = (prefs.volume * 100f).roundToInt().coerceIn(10, 100)
        val snappedVolume = ((volumePercent + 2) / 5) * 5
        binding.sliderVolume.value = snappedVolume.coerceIn(10, 100).toFloat()
        binding.tvVolumeValue.text = "${snappedVolume.coerceIn(10, 100)}%"

        selectGlobalSpeedChip(prefs.playbackSpeed)

        when (prefs.selectionMode) {
            SelectionMode.SEQUENTIAL -> binding.chipModeSequential.isChecked = true
            SelectionMode.RANDOM -> binding.chipModeRandom.isChecked = true
        }

        selectIntervalChip(prefs.intervalMinutes)
        updateNotificationUi()
        updateScheduleStatusUi()
        updateFloatingUi()
        updateVoiceSummaryUi()
        updateSelectedCountUi()

        suppressListeners = false
    }

    private fun setupListeners() {
        binding.switchMasterEnable.setOnCheckedChangeListener { _, isChecked ->
            if (suppressListeners) return@setOnCheckedChangeListener
            prefs.isEnabled = isChecked
            if (isChecked) {
                DhikrScheduler.scheduleNext(this)
                val intervalLabel = DhikrSelector.formatIntervalArabic(prefs.intervalMinutes)
                Toast.makeText(
                    this,
                    getString(R.string.toast_enabled, intervalLabel),
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                DhikrScheduler.cancel(this)
                Toast.makeText(this, R.string.toast_disabled, Toast.LENGTH_SHORT).show()
            }
            updateScheduleStatusUi()
        }

        binding.btnTestNow.setOnClickListener {
            if (voiceRecognizer.isListening) {
                voiceRecognizer.stop()
            }
            val item = prefs.pickAndAdvanceNextItem()
            if (prefs.showNotification) {
                DhikrNotifier.showDhikrNotification(this, item)
            }
            adapter.setPlayingId(item.id)
            DhikrAudioPlayer.play(
                context = this,
                item = item,
                volume = prefs.volume,
                checkEnvironment = false,
                respectSilentMode = false,
                speed = prefs.getEffectiveSpeed(item.id)
            ) {
                adapter.setPlayingId(DhikrAudioPlayer.currentlyPlayingId)
            }
            Toast.makeText(
                this,
                "${getString(R.string.toast_test_played)}: ${item.title}",
                Toast.LENGTH_SHORT
            ).show()
        }

        binding.chipGroupInterval.setOnCheckedStateChangeListener { _, checkedIds ->
            if (suppressListeners || checkedIds.isEmpty()) return@setOnCheckedStateChangeListener
            val checkedId = checkedIds.first()
            val preset = presetIntervals[checkedId]
            if (preset != null) {
                applyNewInterval(preset)
            } else if (checkedId == R.id.chipCustom) {
                showCustomIntervalDialog()
            }
        }

        binding.chipCustom.setOnClickListener {
            if (!suppressListeners) {
                showCustomIntervalDialog()
            }
        }

        binding.switchShowNotification.setOnCheckedChangeListener { _, isChecked ->
            if (suppressListeners) return@setOnCheckedChangeListener
            if (isChecked) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !DhikrNotifier.hasNotificationPermission(this)
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    prefs.showNotification = true
                    DhikrNotifier.ensureChannel(this)
                    updateNotificationUi()
                }
            } else {
                prefs.showNotification = false
                updateNotificationUi()
            }
        }

        binding.switchRespectSilent.setOnCheckedChangeListener { _, isChecked ->
            if (suppressListeners) return@setOnCheckedChangeListener
            prefs.respectSilentMode = isChecked
        }

        binding.sliderVolume.addOnChangeListener { _, value, fromUser ->
            val pct = value.roundToInt().coerceIn(10, 100)
            binding.tvVolumeValue.text = "$pct%"
            if (fromUser) {
                prefs.volume = pct / 100f
            }
        }

        binding.chipGroupSpeed.setOnCheckedStateChangeListener { _, checkedIds ->
            if (suppressListeners || checkedIds.isEmpty()) return@setOnCheckedStateChangeListener
            val chosen = globalSpeedChips[checkedIds.first()] ?: PlaybackSpeed.DEFAULT_SPEED
            prefs.playbackSpeed = chosen
            binding.tvSpeedValue.text = PlaybackSpeed.formatLabel(chosen)
            adapter.updateSpeeds(chosen, prefs.getAllSpeedOverrides())
        }

        binding.chipGroupMode.setOnCheckedStateChangeListener { _, checkedIds ->
            if (suppressListeners || checkedIds.isEmpty()) return@setOnCheckedStateChangeListener
            prefs.selectionMode = when (checkedIds.first()) {
                R.id.chipModeRandom -> SelectionMode.RANDOM
                else -> SelectionMode.SEQUENTIAL
            }
        }

        // --- Floating Transparent Mini Tasbih Counter listeners ---
        binding.switchFloatingCounter.setOnCheckedChangeListener { _, isChecked ->
            if (suppressListeners) return@setOnCheckedChangeListener
            if (isChecked) {
                if (FloatingTasbihService.canDrawOverlays(this)) {
                    prefs.floatingEnabled = true
                    FloatingTasbihService.show(this)
                    updateFloatingUi()
                } else {
                    suppressListeners = true
                    binding.switchFloatingCounter.isChecked = false
                    suppressListeners = false
                    awaitingOverlayPermission = true
                    openOverlayPermissionSettings()
                }
            } else {
                prefs.floatingEnabled = false
                FloatingTasbihService.hide(this)
                updateFloatingUi()
            }
        }

        binding.sliderFloatingDiameter.addOnChangeListener { _, value, fromUser ->
            val dp = value.roundToInt().coerceIn(
                FloatingTasbihMath.MIN_DIAMETER_DP,
                FloatingTasbihMath.MAX_DIAMETER_DP
            )
            binding.tvFloatingDiameterValue.text = String.format(Locale.US, "%d dp", dp)
            if (fromUser) {
                prefs.floatingDiameterDp = dp
                FloatingTasbihService.updateIfRunning(this)
            }
        }

        binding.sliderFloatingOpacity.addOnChangeListener { _, value, fromUser ->
            val pct = value.roundToInt().coerceIn(
                FloatingTasbihMath.MIN_OPACITY_PERCENT,
                FloatingTasbihMath.MAX_OPACITY_PERCENT
            )
            binding.tvFloatingOpacityValue.text = String.format(Locale.US, "%d%%", pct)
            if (fromUser) {
                prefs.floatingOpacityPercent = pct
                FloatingTasbihService.updateIfRunning(this)
            }
        }

        binding.btnResetFloatingCount.setOnClickListener {
            prefs.floatingCount = 0
            updateFloatingUi()
            FloatingTasbihService.updateIfRunning(this)
            Toast.makeText(this, R.string.floating_count_reset_toast, Toast.LENGTH_SHORT).show()
        }

        // --- Voice Dhikr Recognition listeners ---
        binding.btnVoiceListenToggle.setOnClickListener {
            if (voiceRecognizer.isListening) {
                voiceRecognizer.stop()
            } else {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    startVoiceRecognition()
                } else {
                    pendingMicAction = PendingMicAction.VOICE_RECOGNIZE
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }

        binding.switchVoiceSyncFloating.setOnCheckedChangeListener { _, isChecked ->
            if (suppressListeners) return@setOnCheckedChangeListener
            prefs.voiceSyncFloatingCounter = isChecked
        }

        binding.btnResetVoiceCounts.setOnClickListener {
            prefs.resetVoiceCounts()
            binding.tvVoiceLastMatched.visibility = View.GONE
            adapter.updateVoiceCounts(emptyMap())
            updateVoiceSummaryUi()
            Toast.makeText(this, R.string.voice_reset_toast, Toast.LENGTH_SHORT).show()
        }

        // --- Adhkar list & custom audio ---
        binding.btnSelectAll.setOnClickListener {
            val allIds = prefs.getAllAvailableItems().map { it.id }.toSet()
            prefs.selectedDhikrIds = allIds
            adapter.updateSelection(allIds)
            updateSelectedCountUi()
        }

        binding.btnImportAudio.setOnClickListener {
            if (voiceRecognizer.isListening) {
                voiceRecognizer.stop()
            }
            try {
                importAudioLauncher.launch(arrayOf("audio/*"))
            } catch (_: Exception) {
                Toast.makeText(this, R.string.toast_custom_import_failed, Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnRecordDhikr.setOnClickListener {
            if (voiceRecognizer.isListening) {
                voiceRecognizer.stop()
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                showRecordDhikrDialog()
            } else {
                pendingMicAction = PendingMicAction.RECORD_CUSTOM
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }

        binding.btnAddWritten.setOnClickListener {
            if (voiceRecognizer.isListening) {
                voiceRecognizer.stop()
            }
            showAddWrittenDhikrDialog()
        }

        binding.btnGrantExactAlarm.setOnClickListener {
            openExactAlarmSettings()
        }

        binding.btnIgnoreBattery.setOnClickListener {
            requestBatteryOptimizationExemption()
        }
    }

    private fun startVoiceRecognition() {
        DhikrAudioPlayer.stop()
        adapter.setPlayingId(null)
        voiceRecognizer.start()
    }

    private fun selectGlobalSpeedChip(speed: Float) {
        val snapped = PlaybackSpeed.snapToNearestPreset(speed)
        val chipId = globalSpeedChips.entries.firstOrNull { abs(it.value - snapped) < 0.01f }?.key
            ?: R.id.chipSpeed100
        binding.chipGroupSpeed.check(chipId)
        binding.tvSpeedValue.text = PlaybackSpeed.formatLabel(snapped)
    }

    private fun showItemSpeedPickerDialog(item: DhikrItem) {
        val globalLabel = PlaybackSpeed.formatLabel(prefs.playbackSpeed)
        val labels = arrayOf(
            getString(R.string.speed_default_option, globalLabel),
            getString(R.string.speed_100),
            getString(R.string.speed_125),
            getString(R.string.speed_150),
            getString(R.string.speed_175),
            getString(R.string.speed_200)
        )
        val currentOverride = prefs.getCustomSpeedOverride(item.id)
        val checkedIndex = if (currentOverride == null) {
            0
        } else {
            val snapped = PlaybackSpeed.snapToNearestPreset(currentOverride)
            val presetIdx = PlaybackSpeed.PRESETS.indexOfFirst { abs(it - snapped) < 0.01f }
            if (presetIdx >= 0) presetIdx + 1 else 0
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.dialog_item_speed_title, item.title))
            .setSingleChoiceItems(labels, checkedIndex) { dialog, which ->
                if (which == 0) {
                    prefs.setCustomSpeedOverride(item.id, null)
                    Toast.makeText(
                        this,
                        getString(R.string.toast_speed_updated, globalLabel),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    val chosen = PlaybackSpeed.PRESETS[which - 1]
                    prefs.setCustomSpeedOverride(item.id, chosen)
                    Toast.makeText(
                        this,
                        getString(R.string.toast_speed_updated, PlaybackSpeed.formatLabel(chosen)),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                adapter.updateSpeeds(prefs.playbackSpeed, prefs.getAllSpeedOverrides())
                dialog.dismiss()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun handleDhikrToggle(item: DhikrItem, shouldSelect: Boolean) {
        val current = prefs.selectedDhikrIds.toMutableSet()
        if (shouldSelect) {
            current.add(item.id)
        } else {
            if (current.size <= 1 && item.id in current) {
                Toast.makeText(this, R.string.toast_keep_one_dhikr, Toast.LENGTH_SHORT).show()
                adapter.updateSelection(current)
                return
            }
            current.remove(item.id)
        }
        prefs.selectedDhikrIds = current
        adapter.updateSelection(current)
        updateSelectedCountUi()
    }

    private fun handlePreviewClick(item: DhikrItem) {
        if (voiceRecognizer.isListening) {
            voiceRecognizer.stop()
        }
        if (DhikrAudioPlayer.currentlyPlayingId == item.id) {
            DhikrAudioPlayer.stop()
            adapter.setPlayingId(null)
            return
        }
        adapter.setPlayingId(item.id)
        DhikrAudioPlayer.play(
            context = this,
            item = item,
            volume = prefs.volume,
            checkEnvironment = false,
            respectSilentMode = false,
            speed = prefs.getEffectiveSpeed(item.id)
        ) {
            adapter.setPlayingId(DhikrAudioPlayer.currentlyPlayingId)
        }
    }

    private fun handleDeleteCustom(item: DhikrItem) {
        if (DhikrAudioPlayer.currentlyPlayingId == item.id) {
            DhikrAudioPlayer.stop()
            adapter.setPlayingId(null)
        }
        customStore.deleteCustomItem(item.id)
        prefs.setCustomSpeedOverride(item.id, null)
        val updatedSelection = prefs.selectedDhikrIds.toMutableSet().apply { remove(item.id) }
        prefs.selectedDhikrIds = updatedSelection
        refreshAdhkarList()
        Toast.makeText(this, R.string.toast_custom_deleted, Toast.LENGTH_SHORT).show()
    }

    private fun refreshAdhkarList() {
        adapter.updateState(
            newItems = prefs.getAllAvailableItems(),
            newSelectedIds = prefs.selectedDhikrIds,
            newGlobalSpeed = prefs.playbackSpeed,
            newSpeedOverrides = prefs.getAllSpeedOverrides(),
            newVoiceCounts = prefs.getVoiceCountsMap()
        )
        updateSelectedCountUi()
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
        val defaultSnapped = PlaybackSpeed.snapToNearestPreset(prefs.playbackSpeed)
        val initialChip = speedMap.entries.firstOrNull { abs(it.value - defaultSnapped) < 0.01f }?.key
            ?: R.id.chipCustomSpeed100
        dialogBinding.chipGroupCustomSpeed.check(initialChip)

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
                val chosenSpeed = speedMap[dialogBinding.chipGroupCustomSpeed.checkedChipId]
                if (chosenSpeed != null && abs(chosenSpeed - prefs.playbackSpeed) > 0.01f) {
                    prefs.setCustomSpeedOverride(saved.id, chosenSpeed)
                }
                val sel = prefs.selectedDhikrIds.toMutableSet().apply { add(saved.id) }
                prefs.selectedDhikrIds = sel
                refreshAdhkarList()
                Toast.makeText(this, R.string.toast_custom_added, Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showNameImportedDhikrDialog(uri: Uri) {
        val dialogBinding = DialogNameCustomDhikrBinding.inflate(layoutInflater)
        val guessed = customStore.queryDisplayName(uri)
        if (guessed.isNotBlank()) {
            dialogBinding.etCustomName.setText(guessed)
        }

        val speedMap = mapOf(
            R.id.chipCustomSpeed100 to 1.0f,
            R.id.chipCustomSpeed125 to 1.25f,
            R.id.chipCustomSpeed150 to 1.5f,
            R.id.chipCustomSpeed175 to 1.75f,
            R.id.chipCustomSpeed200 to 2.0f
        )
        val defaultSnapped = PlaybackSpeed.snapToNearestPreset(prefs.playbackSpeed)
        val initialChip = speedMap.entries.firstOrNull { abs(it.value - defaultSnapped) < 0.01f }?.key
            ?: R.id.chipCustomSpeed100
        dialogBinding.chipGroupCustomSpeed.check(initialChip)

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
                    val chosenSpeed = speedMap[dialogBinding.chipGroupCustomSpeed.checkedChipId]
                    if (chosenSpeed != null && abs(chosenSpeed - prefs.playbackSpeed) > 0.01f) {
                        prefs.setCustomSpeedOverride(saved.id, chosenSpeed)
                    }
                    val sel = prefs.selectedDhikrIds.toMutableSet().apply { add(saved.id) }
                    prefs.selectedDhikrIds = sel
                    refreshAdhkarList()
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
        val defaultSnapped = PlaybackSpeed.snapToNearestPreset(prefs.playbackSpeed)
        val initialChip = recSpeedMap.entries.firstOrNull { abs(it.value - defaultSnapped) < 0.01f }?.key
            ?: R.id.chipRecSpeed100
        dialogBinding.chipGroupRecordSpeed.check(initialChip)

        fun selectedRecordSpeed(): Float =
            recSpeedMap[dialogBinding.chipGroupRecordSpeed.checkedChipId] ?: prefs.playbackSpeed

        val ticker = object : Runnable {
            override fun run() {
                if (!isRecording) return
                elapsedSeconds += 1
                dialogBinding.tvRecordStatus.text = getString(R.string.record_status_recording, elapsedSeconds)
                if (elapsedSeconds >= 20) {
                    dialogBinding.btnRecordToggle.performClick()
                } else {
                    handler.postDelayed(this, 1000L)
                }
            }
        }

        fun releaseRecorder() {
            handler.removeCallbacks(ticker)
            recorder?.let { r ->
                try {
                    r.stop()
                } catch (_: Exception) {
                }
                try {
                    r.reset()
                } catch (_: Exception) {
                }
                try {
                    r.release()
                } catch (_: Exception) {
                }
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
                    val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        MediaRecorder(this)
                    } else {
                        @Suppress("DEPRECATION")
                        MediaRecorder()
                    }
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
            if (f.exists()) {
                DhikrAudioPlayer.playFilePreview(this, f.absolutePath, prefs.volume, selectedRecordSpeed())
            }
        }

        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                if (isRecording) {
                    dialogBinding.btnRecordToggle.performClick()
                }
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
                val chosenSpeed = selectedRecordSpeed()
                if (abs(chosenSpeed - prefs.playbackSpeed) > 0.01f) {
                    prefs.setCustomSpeedOverride(saved.id, chosenSpeed)
                }
                savedSuccessfully = true
                val sel = prefs.selectedDhikrIds.toMutableSet().apply { add(saved.id) }
                prefs.selectedDhikrIds = sel
                refreshAdhkarList()
                Toast.makeText(this, R.string.toast_custom_added, Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }

        dialog.setOnDismissListener {
            releaseRecorder()
            DhikrAudioPlayer.stop()
            if (!savedSuccessfully) {
                recordedFile?.delete()
            }
        }

        dialog.show()
    }

    private fun applyNewInterval(minutes: Int) {
        val clamped = DhikrSelector.clampIntervalMinutes(minutes)
        prefs.intervalMinutes = clamped
        binding.tvSelectedIntervalBadge.text = DhikrSelector.formatIntervalArabic(clamped)
        if (prefs.isEnabled) {
            DhikrScheduler.scheduleNext(this)
        }
        updateScheduleStatusUi()
    }

    private fun selectIntervalChip(minutes: Int) {
        val matchedChipId = presetIntervals.entries.firstOrNull { it.value == minutes }?.key
            ?: R.id.chipCustom
        binding.chipGroupInterval.check(matchedChipId)
        binding.tvSelectedIntervalBadge.text = DhikrSelector.formatIntervalArabic(minutes)
    }

    private fun showCustomIntervalDialog() {
        val dialogBinding = DialogCustomIntervalBinding.inflate(layoutInflater)
        dialogBinding.etCustomMinutes.setText(prefs.intervalMinutes.toString())

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_custom_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.dialog_save, null)
            .setNegativeButton(R.string.dialog_cancel) { _, _ ->
                suppressListeners = true
                selectIntervalChip(prefs.intervalMinutes)
                suppressListeners = false
            }
            .create()

        dialog.setOnCancelListener {
            suppressListeners = true
            selectIntervalChip(prefs.intervalMinutes)
            suppressListeners = false
        }

        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val parsed = dialogBinding.etCustomMinutes.text?.toString()?.trim()?.toIntOrNull()
                if (parsed == null || parsed < DhikrSelector.MIN_INTERVAL_MINUTES || parsed > DhikrSelector.MAX_INTERVAL_MINUTES) {
                    dialogBinding.tilCustomMinutes.error = getString(R.string.error_invalid_minutes)
                    return@setOnClickListener
                }
                dialogBinding.tilCustomMinutes.error = null
                applyNewInterval(parsed)
                suppressListeners = true
                selectIntervalChip(parsed)
                suppressListeners = false
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun updateNotificationUi() {
        suppressListeners = true
        val show = prefs.showNotification
        binding.switchShowNotification.isChecked = show
        binding.tvNotificationDesc.setText(
            if (show) R.string.setting_notification_on_desc else R.string.setting_notification_off_desc
        )
        suppressListeners = false
    }

    private fun updateFloatingUi() {
        suppressListeners = true
        val enabled = prefs.floatingEnabled && FloatingTasbihService.canDrawOverlays(this)
        binding.switchFloatingCounter.isChecked = enabled

        val countStr = FloatingTasbihMath.formatEnglishCount(prefs.floatingCount)
        binding.tvFloatingCountBadge.text = "$countStr / ${FloatingTasbihMath.MAX_COUNT}"

        val dp = prefs.floatingDiameterDp
        val snappedDp = ((dp / 2) * 2).coerceIn(
            FloatingTasbihMath.MIN_DIAMETER_DP,
            FloatingTasbihMath.MAX_DIAMETER_DP
        )
        binding.sliderFloatingDiameter.value = snappedDp.toFloat()
        binding.tvFloatingDiameterValue.text = String.format(Locale.US, "%d dp", snappedDp)

        val opacity = prefs.floatingOpacityPercent
        val snappedOpacity = (((opacity + 2) / 5) * 5).coerceIn(
            FloatingTasbihMath.MIN_OPACITY_PERCENT,
            FloatingTasbihMath.MAX_OPACITY_PERCENT
        )
        binding.sliderFloatingOpacity.value = snappedOpacity.toFloat()
        binding.tvFloatingOpacityValue.text = String.format(Locale.US, "%d%%", snappedOpacity)
        suppressListeners = false
    }

    private fun updateVoiceSummaryUi() {
        val counts = prefs.getVoiceCountsMap()
        val total = counts.values.sum()
        binding.tvVoiceTotalBadge.text = getString(R.string.voice_total_badge, total)

        if (counts.isEmpty()) {
            binding.tvVoiceSummary.visibility = View.GONE
            return
        }

        val itemsById = prefs.getAllAvailableItems().associateBy { it.id }
        val topSummary = counts.entries
            .sortedByDescending { it.value }
            .take(4)
            .mapNotNull { (id, cnt) ->
                val title = itemsById[id]?.title ?: return@mapNotNull null
                val shortTitle = if (title.length > 26) title.take(26) + "…" else title
                "$shortTitle ($cnt)"
            }
            .joinToString(" • ")

        if (topSummary.isNotBlank()) {
            binding.tvVoiceSummary.visibility = View.VISIBLE
            binding.tvVoiceSummary.text = topSummary
        } else {
            binding.tvVoiceSummary.visibility = View.GONE
        }
    }

    private fun updateScheduleStatusUi() {
        val intervalLabel = DhikrSelector.formatIntervalArabic(prefs.intervalMinutes)
        binding.tvSelectedIntervalBadge.text = intervalLabel

        if (!prefs.isEnabled) {
            binding.tvScheduleStatus.setText(R.string.status_disabled)
            return
        }

        val nextMillis = prefs.nextTriggerAtMillis
        if (nextMillis > System.currentTimeMillis()) {
            val formattedTime = SimpleDateFormat("hh:mm a", Locale("ar")).format(Date(nextMillis))
            binding.tvScheduleStatus.text =
                getString(R.string.status_enabled_next, formattedTime, intervalLabel)
        } else {
            binding.tvScheduleStatus.text = getString(R.string.status_enabled_ready, intervalLabel)
        }
    }

    private fun updateSelectedCountUi() {
        val count = prefs.selectedDhikrIds.size
        binding.tvSelectedCount.text = getString(R.string.adhkar_selected_count, count)
    }

    private fun updateReliabilityCard() {
        val needsExactAlarm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !DhikrScheduler.canScheduleExactAlarms(this)
        val needsBatteryExemption = !isIgnoringBatteryOptimizations()

        binding.btnGrantExactAlarm.visibility = if (needsExactAlarm) View.VISIBLE else View.GONE
        binding.btnIgnoreBattery.visibility = if (needsBatteryExemption) View.VISIBLE else View.GONE
        binding.cardReliability.visibility =
            if (needsExactAlarm || needsBatteryExemption) View.VISIBLE else View.GONE
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    private fun openOverlayPermissionSettings() {
        Toast.makeText(this, R.string.floating_permission_toast, Toast.LENGTH_LONG).show()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            } catch (_: Exception) {
                try {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:$packageName")
                    })
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } catch (_: Exception) {
                try {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:$packageName")
                    })
                } catch (_: Exception) {
                }
            }
        }
    }

    @SuppressLint("BatteryLife")
    private fun requestBatteryOptimizationExemption() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) {
            }
        }
    }
}
