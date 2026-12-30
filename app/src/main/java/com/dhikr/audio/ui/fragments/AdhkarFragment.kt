package com.dhikr.audio.ui.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.dhikr.audio.R
import com.dhikr.audio.audio.DhikrAudioPlayer
import com.dhikr.audio.data.AdhkarCategory
import com.dhikr.audio.data.DhikrPrefs
import com.dhikr.audio.data.DhikrSelector
import com.dhikr.audio.databinding.FragmentAdhkarBinding
import com.dhikr.audio.notification.DhikrNotifier
import com.dhikr.audio.prayer.PrayerPrefs
import com.dhikr.audio.prayer.PrayerTimesCalculator
import com.dhikr.audio.scheduler.DhikrScheduler
import com.dhikr.audio.ui.MainHost
import com.dhikr.audio.ui.RefreshableTab

class AdhkarFragment : Fragment(), RefreshableTab {

    private var _binding: FragmentAdhkarBinding? = null
    private val binding get() = _binding!!

    private lateinit var dhikrPrefs: DhikrPrefs
    private lateinit var prayerPrefs: PrayerPrefs
    private var suppressSwitch = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAdhkarBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        dhikrPrefs = DhikrPrefs(requireContext())
        prayerPrefs = PrayerPrefs(requireContext())

        val host = activity as? MainHost

        binding.switchAdhkarMaster.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitch) return@setOnCheckedChangeListener
            val ctx = requireContext()
            dhikrPrefs.isEnabled = isChecked
            if (isChecked) {
                DhikrScheduler.scheduleNext(ctx)
                val label = DhikrSelector.formatIntervalArabic(dhikrPrefs.intervalMinutes)
                Toast.makeText(ctx, getString(R.string.toast_enabled, label), Toast.LENGTH_SHORT).show()
            } else {
                DhikrScheduler.cancel(ctx)
                Toast.makeText(ctx, R.string.toast_disabled, Toast.LENGTH_SHORT).show()
            }
            refreshUi()
        }

        binding.btnAdhkarTestNow.setOnClickListener {
            val ctx = requireContext()
            val item = dhikrPrefs.pickAndAdvanceNextItem()
            if (dhikrPrefs.showNotification) {
                DhikrNotifier.showDhikrNotification(ctx, item)
            }
            DhikrAudioPlayer.play(
                context = ctx,
                item = item,
                volume = dhikrPrefs.volume,
                checkEnvironment = false,
                respectSilentMode = false,
                speed = dhikrPrefs.getEffectiveSpeed(item.id)
            )
            Toast.makeText(ctx, "${getString(R.string.toast_test_played)}: ${item.title}", Toast.LENGTH_SHORT).show()
        }

        binding.btnAdhkarQuickInterval.setOnClickListener {
            host?.openIntervalPicker()
        }

        fun bindBoxClick(v: View, action: () -> Unit) {
            v.setOnClickListener {
                it.animate().scaleX(0.96f).scaleY(0.96f).setDuration(60L).withEndAction {
                    it.animate().scaleX(1f).scaleY(1f).setDuration(80L).start()
                    action()
                }.start()
            }
        }

        bindBoxClick(binding.cardBoxMorning) { host?.openHisnAdhkarBox(AdhkarCategory.MORNING) }
        bindBoxClick(binding.cardBoxEvening) { host?.openHisnAdhkarBox(AdhkarCategory.EVENING) }
        bindBoxClick(binding.cardBoxAfterPrayer) { host?.openHisnAdhkarBox(AdhkarCategory.AFTER_PRAYER) }
        bindBoxClick(binding.cardBoxSleep) { host?.openHisnAdhkarBox(AdhkarCategory.SLEEP) }
        bindBoxClick(binding.cardBoxDuas) { host?.openHisnAdhkarBox(AdhkarCategory.DUAS) }
        bindBoxClick(binding.cardBoxAudioLibrary) { host?.openAudioLibrarySheet() }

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

    override fun refreshUi() {
        if (_binding == null || !isAdded) return
        suppressSwitch = true
        binding.switchAdhkarMaster.isChecked = dhikrPrefs.isEnabled
        suppressSwitch = false

        val intervalLabel = DhikrSelector.formatIntervalArabic(dhikrPrefs.intervalMinutes)
        binding.btnAdhkarQuickInterval.text = intervalLabel

        if (!dhikrPrefs.isEnabled) {
            binding.tvAdhkarScheduleStatus.setText(R.string.status_disabled)
        } else {
            val next = dhikrPrefs.nextTriggerAtMillis
            if (next > System.currentTimeMillis()) {
                val timeStr = PrayerTimesCalculator.formatTimeEnglish(next, prayerPrefs.use24HourClock)
                binding.tvAdhkarScheduleStatus.text =
                    getString(R.string.status_enabled_next, timeStr, intervalLabel)
            } else {
                binding.tvAdhkarScheduleStatus.text =
                    getString(R.string.status_enabled_ready, intervalLabel)
            }
        }

        val total = dhikrPrefs.getAllAvailableItems().size
        val selected = dhikrPrefs.selectedDhikrIds.size
        binding.tvBoxAudioCount.text = getString(R.string.box_audio_count, selected, total)
    }
}
