package com.dhikr.audio.ui.fragments

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.dhikr.audio.R
import com.dhikr.audio.databinding.FragmentPrayerBinding
import com.dhikr.audio.databinding.ItemPrayerRowBinding
import com.dhikr.audio.prayer.HijriDateHelper
import com.dhikr.audio.prayer.NextPrayerInfo
import com.dhikr.audio.prayer.PrayerAlarmScheduler
import com.dhikr.audio.prayer.PrayerPrefs
import com.dhikr.audio.prayer.PrayerTimesCalculator
import com.dhikr.audio.prayer.PrayerType
import com.dhikr.audio.ui.MainHost
import com.dhikr.audio.ui.RefreshableTab
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

class PrayerFragment : Fragment(), RefreshableTab {

    private var _binding: FragmentPrayerBinding? = null
    private val binding get() = _binding!!

    private lateinit var prayerPrefs: PrayerPrefs
    private val handler = Handler(Looper.getMainLooper())
    private var currentNextPrayer: NextPrayerInfo? = null

    private val countdownTicker = object : Runnable {
        override fun run() {
            if (_binding == null) return
            val next = currentNextPrayer
            if (next != null) {
                val remaining = next.triggerAtMillis - System.currentTimeMillis()
                if (remaining <= 0L) {
                    refreshUi()
                } else {
                    binding.tvNextPrayerCountdown.text = getString(
                        R.string.prayer_remaining_prefix,
                        PrayerTimesCalculator.formatCountdownEnglish(remaining)
                    )
                }
            }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPrayerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prayerPrefs = PrayerPrefs(requireContext())

        val host = activity as? MainHost
        binding.btnLocationPill.setOnClickListener {
            host?.requestGpsLocationUpdate()
        }
        binding.btnAdjustOffsets.setOnClickListener {
            host?.openPrayerOffsetsEditor()
        }
        binding.cardQiblaQuick.setOnClickListener {
            host?.openQiblaCompass()
        }

        refreshUi()
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
        handler.removeCallbacks(countdownTicker)
        handler.post(countdownTicker)
    }

    override fun onPause() {
        handler.removeCallbacks(countdownTicker)
        super.onPause()
    }

    override fun onDestroyView() {
        handler.removeCallbacks(countdownTicker)
        _binding = null
        super.onDestroyView()
    }

    override fun refreshUi() {
        if (_binding == null || !isAdded) return
        val ctx = requireContext()
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        val tz = TimeZone.getDefault()
        val use24h = prayerPrefs.use24HourClock

        binding.tvHijriDate.text = HijriDateHelper.formatArabicHijri(cal)
        binding.tvGregorianDate.text =
            SimpleDateFormat("EEEE d MMMM yyyy", Locale("ar")).format(cal.time)
        binding.tvLocationName.text = prayerPrefs.locationName

        val offsets = prayerPrefs.getAllOffsetsMap()
        val schedule = PrayerTimesCalculator.calculateDay(
            year = cal.get(Calendar.YEAR),
            month1Based = cal.get(Calendar.MONTH) + 1,
            dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
            latitude = prayerPrefs.latitude,
            longitude = prayerPrefs.longitude,
            timeZone = tz,
            method = prayerPrefs.calculationMethod,
            madhab = prayerPrefs.asrMadhab,
            offsetsMinutes = offsets
        )

        val next = PrayerTimesCalculator.findNextPrayer(
            nowMillis = now,
            latitude = prayerPrefs.latitude,
            longitude = prayerPrefs.longitude,
            timeZone = tz,
            method = prayerPrefs.calculationMethod,
            madhab = prayerPrefs.asrMadhab,
            offsetsMinutes = offsets,
            enabledFilter = { it.isObligatory }
        )
        currentNextPrayer = next

        binding.tvNextPrayerName.text = next.type.arabicName
        binding.tvNextPrayerTime.text =
            PrayerTimesCalculator.formatTimeEnglish(next.triggerAtMillis, use24h, tz)
        binding.tvNextPrayerCountdown.text = getString(
            R.string.prayer_remaining_prefix,
            PrayerTimesCalculator.formatCountdownEnglish(next.triggerAtMillis - now)
        )

        // Render today's 6 prayer rows cleanly
        binding.prayerRowsContainer.removeAllViews()
        val inflater = LayoutInflater.from(ctx)
        for (type in PrayerType.entries) {
            val rowBinding = ItemPrayerRowBinding.inflate(inflater, binding.prayerRowsContainer, false)
            val isNext = (type == next.type)
            val enabled = prayerPrefs.isPrayerEnabled(type)
            val offset = offsets[type] ?: 0

            rowBinding.tvPrayerRowName.text = type.arabicName
            rowBinding.tvPrayerRowTime.text =
                PrayerTimesCalculator.formatTimeEnglish(schedule.timeFor(type), use24h, tz)

            if (offset != 0) {
                rowBinding.tvPrayerRowOffset.visibility = View.VISIBLE
                rowBinding.tvPrayerRowOffset.text =
                    if (offset > 0) "+${offset}د" else "${offset}د"
            } else {
                rowBinding.tvPrayerRowOffset.visibility = View.GONE
            }

            if (isNext) {
                rowBinding.prayerRowRoot.setBackgroundResource(R.drawable.bg_interval_badge)
                rowBinding.tvPrayerRowName.setTextColor(
                    ContextCompat.getColor(ctx, R.color.brand_on_primary_container)
                )
                rowBinding.tvPrayerRowTime.setTextColor(
                    ContextCompat.getColor(ctx, R.color.brand_primary)
                )
            } else {
                rowBinding.prayerRowRoot.background = null
                rowBinding.tvPrayerRowName.setTextColor(
                    ContextCompat.getColor(ctx, R.color.text_primary)
                )
                rowBinding.tvPrayerRowTime.setTextColor(
                    ContextCompat.getColor(ctx, R.color.text_primary)
                )
            }

            rowBinding.ivPrayerRowBell.alpha = if (enabled) 1.0f else 0.28f
            rowBinding.ivPrayerRowBell.setColorFilter(
                ContextCompat.getColor(ctx, if (enabled) R.color.brand_primary else R.color.text_secondary)
            )

            rowBinding.prayerRowRoot.setOnClickListener {
                val newVal = !prayerPrefs.isPrayerEnabled(type)
                prayerPrefs.setPrayerEnabled(type, newVal)
                PrayerAlarmScheduler.scheduleNextPrayer(ctx)
                val statusMsg = if (newVal) "تم تفعيل تنبيه ${type.arabicName}" else "تم إيقاف تنبيه ${type.arabicName}"
                Toast.makeText(ctx, statusMsg, Toast.LENGTH_SHORT).show()
                refreshUi()
            }

            binding.prayerRowsContainer.addView(rowBinding.root)
        }

        // Nawafil times
        val duhaStart = PrayerTimesCalculator.formatTimeEnglish(schedule.duhaStartMillis, use24h, tz)
        val duhaEnd = PrayerTimesCalculator.formatTimeEnglish(schedule.duhaEndMillis, use24h, tz)
        binding.tvNawafilDuha.text = "$duhaStart – $duhaEnd"
        binding.tvNawafilMidnight.text =
            PrayerTimesCalculator.formatTimeEnglish(schedule.midnightMillis, use24h, tz)
        binding.tvNawafilLastThird.text =
            PrayerTimesCalculator.formatTimeEnglish(schedule.lastThirdStartMillis, use24h, tz)

        // Qibla quick summary
        val qibla = PrayerTimesCalculator.calculateQibla(prayerPrefs.latitude, prayerPrefs.longitude)
        binding.tvQiblaQuickDesc.text = getString(
            R.string.qibla_card_desc,
            qibla.bearingDegrees.roundToInt(),
            qibla.distanceKm.roundToInt()
        )
    }
}
