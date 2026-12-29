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
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: DhikrPrefs
    private lateinit var customStore: CustomDhikrStore
    private lateinit var adapter: DhikrListAdapter

    private var suppressListeners = false
    private var awaitingOverlayPermission = false

    private val presetIntervals = mapOf(
        R.id.chip1m to 1,
        R.id.chip5m to 5,
        R.id.chip10m to 10,
        R.id.chip15m to 15,
        R.id.chip30m to 30,
        R.id.chip60m to 60,
        R.id.chip120m to 120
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
        if (granted) {
            showRecordDhikrDialog()
        } else {
            Toast.makeText(this, R.string.toast_mic_permission_denied, Toast.LENGTH_LONG).show()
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
        updateReliabilityCard()
        adapter.setPlayingId(DhikrAudioPlayer.currentlyPlayingId)
    }

    override fun onStop() {
        super.onStop()
        try {
            unregisterReceiver(liveStateReceiver)
        } catch (_: IllegalArgumentException) {
        }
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

    private fun setupAdhkarList() {
        adapter = DhikrListAdapter(
            items = prefs.getAllAvailableItems(),
            selectedIds = prefs.selectedDhikrIds,
            onToggleItem = { item, checked -> handleDhikrToggle(item, checked) },
            onPreviewClick = { item -> handlePreviewClick(item) },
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

        val volumePercent = (prefs.volume * 100f).roundToInt().coerceIn(10, 100)
        val snappedVolume = ((volumePercent + 2) / 5) * 5
        binding.sliderVolume.value = snappedVolume.coerceIn(10, 100).toFloat()
        binding.tvVolumeValue.text = "${snappedVolume.coerceIn(10, 100)}%"

        when (prefs.selectionMode) {
            SelectionMode.SEQUENTIAL -> binding.chipModeSequential.isChecked = true
            SelectionMode.RANDOM -> binding.chipModeRandom.isChecked = true
        }

        selectIntervalChip(prefs.intervalMinutes)
        updateNotificationUi()
        updateScheduleStatusUi()
        updateFloatingUi()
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
                respectSilentMode = false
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

        // --- Adhkar list & custom audio ---
        binding.btnSelectAll.setOnClickListener {
            val allIds = prefs.getAllAvailableItems().map { it.id }.toSet()
            prefs.selectedDhikrIds = allIds
            adapter.updateSelection(allIds)
            updateSelectedCountUi()
        }

        binding.btnImportAudio.setOnClickListener {
            try {
                importAudioLauncher.launch(arrayOf("audio/*"))
            } catch (_: Exception) {
                Toast.makeText(this, R.string.toast_custom_import_failed, Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnRecordDhikr.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                showRecordDhikrDialog()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }

        binding.btnGrantExactAlarm.setOnClickListener {
            openExactAlarmSettings()
        }

        binding.btnIgnoreBattery.setOnClickListener {
            requestBatteryOptimizationExemption()
        }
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
            respectSilentMode = false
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
        val updatedSelection = prefs.selectedDhikrIds.toMutableSet().apply { remove(item.id) }
        prefs.selectedDhikrIds = updatedSelection
        refreshAdhkarList()
        Toast.makeText(this, R.string.toast_custom_deleted, Toast.LENGTH_SHORT).show()
    }

    private fun refreshAdhkarList() {
        adapter.updateItems(prefs.getAllAvailableItems(), prefs.selectedDhikrIds)
        updateSelectedCountUi()
    }

    private fun showNameImportedDhikrDialog(uri: Uri) {
        val dialogBinding = DialogNameCustomDhikrBinding.inflate(layoutInflater)
        val guessed = customStore.queryDisplayName(uri)
        if (guessed.isNotBlank()) {
            dialogBinding.etCustomName.setText(guessed)
        }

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
                DhikrAudioPlayer.playFilePreview(this, f.absolutePath, prefs.volume)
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
