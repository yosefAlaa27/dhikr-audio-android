package com.dhikr.audio.ui

import android.content.Context
import android.view.Gravity
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.dhikr.audio.R
import com.dhikr.audio.databinding.DialogPrayerOffsetsBinding
import com.dhikr.audio.prayer.PrayerAlarmScheduler
import com.dhikr.audio.prayer.PrayerPrefs
import com.dhikr.audio.prayer.PrayerTimesCalculator
import com.dhikr.audio.prayer.PrayerType
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale

/**
 * Clean dialog for adjusting each prayer time independently by -30..+30 minutes
 * when local mosque timings differ slightly from GPS astronomical calculation.
 */
object PrayerOffsetsDialog {

    fun show(context: Context, onSaved: () -> Unit) {
        val prefs = PrayerPrefs(context)
        val binding = DialogPrayerOffsetsBinding.inflate(LayoutInflater.from(context))
        val working = PrayerType.entries.associateWith { prefs.getPrayerOffsetMinutes(it) }.toMutableMap()
        val valueViews = HashMap<PrayerType, TextView>()

        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        fun formatOffset(m: Int): String = when {
            m > 0 -> String.format(Locale.US, "+%d د", m)
            m < 0 -> String.format(Locale.US, "%d د", m)
            else -> "0 د"
        }

        for (type in PrayerType.entries) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(6), 0, dp(6))
            }

            val nameTv = TextView(context).apply {
                text = type.arabicName
                textSize = 15f
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val minusBtn = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "-"
                minWidth = 0
                minimumWidth = 0
                setPadding(dp(12), 0, dp(12), 0)
                layoutParams = LinearLayout.LayoutParams(dp(42), dp(36))
            }

            val valTv = TextView(context).apply {
                text = formatOffset(working[type] ?: 0)
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(context, R.color.brand_primary))
                layoutParams = LinearLayout.LayoutParams(dp(64), LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            valueViews[type] = valTv

            val plusBtn = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "+"
                minWidth = 0
                minimumWidth = 0
                setPadding(dp(12), 0, dp(12), 0)
                layoutParams = LinearLayout.LayoutParams(dp(42), dp(36))
            }

            minusBtn.setOnClickListener {
                val updated = PrayerTimesCalculator.clampOffsetMinutes((working[type] ?: 0) - 1)
                working[type] = updated
                valTv.text = formatOffset(updated)
            }
            plusBtn.setOnClickListener {
                val updated = PrayerTimesCalculator.clampOffsetMinutes((working[type] ?: 0) + 1)
                working[type] = updated
                valTv.text = formatOffset(updated)
            }

            row.addView(nameTv)
            row.addView(minusBtn)
            row.addView(valTv)
            row.addView(plusBtn)
            binding.offsetsRowsContainer.addView(row)
        }

        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.dialog_offsets_title)
            .setView(binding.root)
            .setNeutralButton(R.string.btn_reset_offsets) { _, _ ->
                for (type in PrayerType.entries) {
                    prefs.setPrayerOffsetMinutes(type, 0)
                }
                PrayerAlarmScheduler.scheduleNextPrayer(context)
                onSaved()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .setPositiveButton(R.string.dialog_save) { _, _ ->
                for ((type, mins) in working) {
                    prefs.setPrayerOffsetMinutes(type, mins)
                }
                PrayerAlarmScheduler.scheduleNextPrayer(context)
                onSaved()
            }
            .show()
    }
}
