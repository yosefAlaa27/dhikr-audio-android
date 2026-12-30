package com.dhikr.audio.ui.fragments

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.dhikr.audio.R
import com.dhikr.audio.audio.DhikrAudioPlayer
import com.dhikr.audio.audio.PlaybackSpeed
import com.dhikr.audio.data.DhikrItem
import com.dhikr.audio.data.DhikrPrefs
import com.dhikr.audio.data.DhikrSelector
import com.dhikr.audio.data.SelectionMode
import com.dhikr.audio.databinding.FragmentSettingsBinding
import com.dhikr.audio.overlay.FloatingTasbihMath
import com.dhikr.audio.overlay.FloatingTasbihService
import com.dhikr.audio.prayer.AsrMadhab
import com.dhikr.audio.prayer.CalculationMethod
import com.dhikr.audio.prayer.PrayerAlarmScheduler
import com.dhikr.audio.prayer.PrayerAlertSound
import com.dhikr.audio.prayer.PrayerPrefs
import com.dhikr.audio.prayer.PrayerTimesCalculator
import com.dhikr.audio.scheduler.DhikrScheduler
import com.dhikr.audio.ui.MainHost
import com.dhikr.audio.ui.RefreshableTab
import com.dhikr.audio.voice.VoiceDhikrService
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale
import kotlin.math.roundToInt

class SettingsFragment : Fragment(), RefreshableTab {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var dhikrPrefs: DhikrPrefs
    private lateinit var prayerPrefs: PrayerPrefs
    private var suppressListeners = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        dhikrPrefs = DhikrPrefs(requireContext())
        prayerPrefs = PrayerPrefs(requireContext())

        val host = activity as? MainHost

        // Group 1: Prayer, Adhan & Qibla
        binding.rowLocation.setOnClickListener { host?.requestGpsLocationUpdate() }
        binding.rowQibla.setOnClickListener { host?.openQiblaCompass() }
        binding.rowClockFormat.setOnClickListener { showClockFormatPicker() }
        binding.rowCalcMethod.setOnClickListener { showCalcMethodPicker() }
        binding.rowAsrMadhab.setOnClickListener { showMadhabPicker() }
        binding.rowPrayerOffsets.setOnClickListener { host?.openPrayerOffsetsEditor() }
        binding.rowPrayerSound.setOnClickListener { showPrayerSoundPicker() }

        binding.btnPreviewPrayerSound.setOnClickListener {
            previewCurrentPrayerSound()
        }

        binding.switchPrayerAlerts.setOnCheckedChangeListener { _, isChecked ->
            if (suppressListeners) return@setOnCheckedChangeListener
            prayerPrefs.prayerAlertsEnabled = isChecked
            PrayerAlarmScheduler.scheduleNextPrayer(requireContext())
            host?.notifyAllTabsChanged()
        }

        binding.switchPrayerNotif.setOnCheckedChangeListener { _, isChecked ->
            if (suppressListeners) return@setOnCheckedChangeListener
            if (isChecked) {
                host?.requestEnablePrayerNotification()
            } else {
                prayerPrefs.prayerShowNotification = false
                refreshUi()
            }
        }

        // Group 2: Audio Dhikr
        binding.rowInterval.setOnClickListener { host?.openIntervalPicker() }
        binding.rowSpeed.setOnClickListener { host?.openGlobalSpeedPicker() }
        binding.rowOrderMode.setOnClickListener { showOrderModePicker() }

        binding.switchSetDhikrNotif.setOnCheckedChangeListener { _, isChecked ->
            if (suppressListeners) return@setOnCheckedChangeListener
            if (isChecked) {
                host?.requestEnableDhikrNotification()
            } else {
                dhikrPrefs.showNotification = false
                refreshUi()
            }
        }

        binding.switchSetSilent.setOnCheckedChangeListener { _, isChecked ->
            if (suppressListeners) return@setOnCheckedChangeListener
            dhikrPrefs.respectSilentMode = isChecked
        }

        binding.sliderSetVolume.addOnChangeListener { _, value, fromUser ->
            val pct = value.roundToInt().coerceIn(10, 100)
            binding.tvSetVolumeVal.text = "$pct%"
            if (fromUser) {
                dhikrPrefs.volume = pct / 100f
            }
        }

        // Group 3: Floating Counter & Voice Sync
        binding.switchSetFloating.setOnCheckedChangeListener { _, isChecked ->
            if (suppressListeners) return@setOnCheckedChangeListener
            if (isChecked) {
                host?.requestEnableFloatingCounter()
            } else {
                host?.disableFloatingCounter()
            }
        }

        binding.switchSetVoiceSync.setOnCheckedChangeListener { _, isChecked ->
            if (suppressListeners) return@setOnCheckedChangeListener
            dhikrPrefs.voiceSyncFloatingCounter = isChecked
            if (isChecked && VoiceDhikrService.isRunning && FloatingTasbihService.canDrawOverlays(requireContext())) {
                dhikrPrefs.floatingEnabled = true
                FloatingTasbihService.show(requireContext())
            }
        }

        binding.sliderSetDiameter.addOnChangeListener { _, value, fromUser ->
            val dp = value.roundToInt().coerceIn(
                FloatingTasbihMath.MIN_DIAMETER_DP,
                FloatingTasbihMath.MAX_DIAMETER_DP
            )
            binding.tvSetDiameterVal.text = String.format(Locale.US, "%d dp", dp)
            if (fromUser) {
                dhikrPrefs.floatingDiameterDp = dp
                FloatingTasbihService.updateIfRunning(requireContext())
            }
        }

        binding.sliderSetOpacity.addOnChangeListener { _, value, fromUser ->
            val pct = value.roundToInt().coerceIn(
                FloatingTasbihMath.MIN_OPACITY_PERCENT,
                FloatingTasbihMath.MAX_OPACITY_PERCENT
            )
            binding.tvSetOpacityVal.text = String.format(Locale.US, "%d%%", pct)
            if (fromUser) {
                dhikrPrefs.floatingOpacityPercent = pct
                FloatingTasbihService.updateIfRunning(requireContext())
            }
        }

        binding.btnSetResetFloating.setOnClickListener {
            dhikrPrefs.floatingCount = 0
            FloatingTasbihService.updateIfRunning(requireContext())
            refreshUi()
            Toast.makeText(requireContext(), R.string.floating_count_reset_toast, Toast.LENGTH_SHORT).show()
        }

        // Group 4: System Reliability
        binding.btnSetExactAlarm.setOnClickListener { host?.openExactAlarmSettings() }
        binding.btnSetIgnoreBattery.setOnClickListener { host?.requestBatteryExemption() }

        refreshUi()
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private fun showClockFormatPicker() {
        val options = arrayOf(getString(R.string.clock_12h), getString(R.string.clock_24h))
        val checked = if (prayerPrefs.use24HourClock) 1 else 0
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.setting_clock_row)
            .setSingleChoiceItems(options, checked) { dialog, which ->
                prayerPrefs.use24HourClock = (which == 1)
                (activity as? MainHost)?.notifyAllTabsChanged()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun showCalcMethodPicker() {
        val methods = CalculationMethod.entries
        val labels = methods.map { it.arabicName }.toTypedArray()
        val checked = methods.indexOf(prayerPrefs.calculationMethod).coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.setting_method_row)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                prayerPrefs.calculationMethod = methods[which]
                PrayerAlarmScheduler.scheduleNextPrayer(requireContext())
                (activity as? MainHost)?.notifyAllTabsChanged()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun showMadhabPicker() {
        val madhabs = AsrMadhab.entries
        val labels = madhabs.map { it.arabicName }.toTypedArray()
        val checked = madhabs.indexOf(prayerPrefs.asrMadhab).coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.setting_madhab_row)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                prayerPrefs.asrMadhab = madhabs[which]
                PrayerAlarmScheduler.scheduleNextPrayer(requireContext())
                (activity as? MainHost)?.notifyAllTabsChanged()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun showPrayerSoundPicker() {
        val sounds = PrayerAlertSound.entries
        val labels = sounds.map { it.arabicName }.toTypedArray()
        val checked = sounds.indexOf(prayerPrefs.prayerAlertSound).coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.setting_prayer_sound_row)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                prayerPrefs.prayerAlertSound = sounds[which]
                PrayerAlarmScheduler.scheduleNextPrayer(requireContext())
                refreshUi()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun previewCurrentPrayerSound() {
        val previewId = "__prayer_sound_preview__"
        if (DhikrAudioPlayer.currentlyPlayingId == previewId) {
            DhikrAudioPlayer.stop()
            binding.btnPreviewPrayerSound.setText(R.string.btn_test_now)
            return
        }
        val resId = when (prayerPrefs.prayerAlertSound) {
            PrayerAlertSound.SOFT_DING -> R.raw.prayer_soft_ding
            PrayerAlertSound.TAKBIR -> R.raw.dhikr_allahu_akbar
            PrayerAlertSound.ADHAN -> R.raw.prayer_adhan
            PrayerAlertSound.SILENT -> {
                Toast.makeText(requireContext(), "التنبيه الصوتي مضبوط على صامت", Toast.LENGTH_SHORT).show()
                return
            }
        }
        binding.btnPreviewPrayerSound.setText(R.string.btn_stop_record)
        DhikrAudioPlayer.play(
            context = requireContext(),
            item = DhikrItem(previewId, prayerPrefs.prayerAlertSound.arabicName, "", rawResId = resId),
            volume = dhikrPrefs.volume,
            checkEnvironment = false,
            respectSilentMode = false,
            speed = 1.0f,
            maxDurationMs = 190_000L
        ) {
            if (_binding != null) {
                binding.btnPreviewPrayerSound.setText(R.string.btn_test_now)
            }
        }
    }

    private fun showOrderModePicker() {
        val modes = listOf(SelectionMode.SEQUENTIAL, SelectionMode.RANDOM)
        val labels = arrayOf(getString(R.string.mode_sequential), getString(R.string.mode_random))
        val checked = modes.indexOf(dhikrPrefs.selectionMode).coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.setting_mode_row)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                dhikrPrefs.selectionMode = modes[which]
                refreshUi()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    override fun refreshUi() {
        if (_binding == null || !isAdded) return
        val ctx = requireContext()

        suppressListeners = true

        // Group 1
        binding.tvSetLocationVal.text = prayerPrefs.locationName
        val qibla = PrayerTimesCalculator.calculateQibla(prayerPrefs.latitude, prayerPrefs.longitude)
        binding.tvSetQiblaVal.text = String.format(
            Locale.US,
            "%d° • %d كم",
            qibla.bearingDegrees.roundToInt(),
            qibla.distanceKm.roundToInt()
        )
        binding.tvSetClockVal.setText(
            if (prayerPrefs.use24HourClock) R.string.clock_24h else R.string.clock_12h
        )
        binding.tvSetMethodVal.text = prayerPrefs.calculationMethod.arabicName
        binding.tvSetMadhabVal.text = prayerPrefs.asrMadhab.arabicName
        val hasOffsets = prayerPrefs.getAllOffsetsMap().values.any { it != 0 }
        binding.tvSetOffsetsVal.setText(if (hasOffsets) R.string.offsets_active else R.string.offsets_none)
        binding.switchPrayerAlerts.isChecked = prayerPrefs.prayerAlertsEnabled
        binding.tvSetPrayerSoundVal.text = prayerPrefs.prayerAlertSound.arabicName
        binding.switchPrayerNotif.isChecked = prayerPrefs.prayerShowNotification
        binding.tvPrayerNotifDesc.setText(
            if (prayerPrefs.prayerShowNotification) R.string.setting_prayer_notif_on else R.string.setting_prayer_notif_off
        )

        // Group 2
        binding.tvSetIntervalVal.text = DhikrSelector.formatIntervalArabic(dhikrPrefs.intervalMinutes)
        binding.tvSetSpeedVal.text = PlaybackSpeed.formatLabel(dhikrPrefs.playbackSpeed)
        binding.tvSetModeVal.setText(
            if (dhikrPrefs.selectionMode == SelectionMode.RANDOM) R.string.mode_random else R.string.mode_sequential
        )
        binding.switchSetDhikrNotif.isChecked = dhikrPrefs.showNotification
        binding.tvSetDhikrNotifDesc.setText(
            if (dhikrPrefs.showNotification) R.string.setting_notification_on_desc else R.string.setting_notification_off_desc
        )
        binding.switchSetSilent.isChecked = dhikrPrefs.respectSilentMode
        val volPct = ((dhikrPrefs.volume * 100f).roundToInt().coerceIn(10, 100) + 2) / 5 * 5
        binding.sliderSetVolume.value = volPct.coerceIn(10, 100).toFloat()
        binding.tvSetVolumeVal.text = "${volPct.coerceIn(10, 100)}%"

        // Group 3
        val floatingActive = dhikrPrefs.floatingEnabled && FloatingTasbihService.canDrawOverlays(ctx)
        binding.switchSetFloating.isChecked = floatingActive
        binding.tvSetFloatingCount.text =
            "العدد: ${FloatingTasbihMath.formatEnglishCount(dhikrPrefs.floatingCount)} / ${FloatingTasbihMath.MAX_COUNT}"
        binding.switchSetVoiceSync.isChecked = dhikrPrefs.voiceSyncFloatingCounter
        val dp = ((dhikrPrefs.floatingDiameterDp / 2) * 2).coerceIn(
            FloatingTasbihMath.MIN_DIAMETER_DP,
            FloatingTasbihMath.MAX_DIAMETER_DP
        )
        binding.sliderSetDiameter.value = dp.toFloat()
        binding.tvSetDiameterVal.text = String.format(Locale.US, "%d dp", dp)
        val op = (((dhikrPrefs.floatingOpacityPercent + 2) / 5) * 5).coerceIn(
            FloatingTasbihMath.MIN_OPACITY_PERCENT,
            FloatingTasbihMath.MAX_OPACITY_PERCENT
        )
        binding.sliderSetOpacity.value = op.toFloat()
        binding.tvSetOpacityVal.text = String.format(Locale.US, "%d%%", op)

        // Group 4: Background Reliability
        val needsExact = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !DhikrScheduler.canScheduleExactAlarms(ctx)
        val needsBattery = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(ctx.packageName) == false
        } else {
            false
        }
        binding.btnSetExactAlarm.visibility = if (needsExact) View.VISIBLE else View.GONE
        binding.btnSetIgnoreBattery.visibility = if (needsBattery) View.VISIBLE else View.GONE
        binding.layoutSystemButtons.visibility = if (needsExact || needsBattery) View.VISIBLE else View.GONE
        binding.tvSystemReadyStatus.visibility = if (!needsExact && !needsBattery) View.VISIBLE else View.GONE

        suppressListeners = false
    }
}
