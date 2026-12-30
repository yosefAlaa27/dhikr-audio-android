package com.dhikr.audio.ui.fragments

import android.content.DialogInterface
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.dhikr.audio.R
import com.dhikr.audio.data.DhikrPrefs
import com.dhikr.audio.databinding.DialogEditTasbihBinding
import com.dhikr.audio.databinding.FragmentTasbihBinding
import com.dhikr.audio.overlay.FloatingTasbihMath
import com.dhikr.audio.overlay.FloatingTasbihService
import com.dhikr.audio.prayer.PrayerPrefs
import com.dhikr.audio.ui.MainHost
import com.dhikr.audio.ui.RefreshableTab
import com.dhikr.audio.voice.VoiceDhikrService
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class TasbihFragment : Fragment(), RefreshableTab {

    private var _binding: FragmentTasbihBinding? = null
    private val binding get() = _binding!!

    private lateinit var dhikrPrefs: DhikrPrefs
    private lateinit var prayerPrefs: PrayerPrefs
    private var suppressListeners = false

    private val phraseChips = mapOf(
        R.id.chipPhraseSubhan to "سبحان الله",
        R.id.chipPhraseHamd to "الحمد لله",
        R.id.chipPhraseAkbar to "الله أكبر",
        R.id.chipPhraseAstaghfir to "أستغفر الله",
        R.id.chipPhraseTahlil to "لا إله إلا الله",
        R.id.chipPhraseSalawat to "اللهم صل على محمد"
    )

    private val targetChips = mapOf(
        R.id.chipTarget33 to 33,
        R.id.chipTarget100 to 100,
        R.id.chipTarget9999 to 9999
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTasbihBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        dhikrPrefs = DhikrPrefs(requireContext())
        prayerPrefs = PrayerPrefs(requireContext())

        val host = activity as? MainHost

        binding.tasbihRingView.setOnClickListener { v ->
            val current = prayerPrefs.inAppTasbihCount
            val next = FloatingTasbihMath.increment(current)
            prayerPrefs.inAppTasbihCount = next
            val target = prayerPrefs.inAppTasbihTarget

            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            v.animate().cancel()
            v.animate().scaleX(0.93f).scaleY(0.93f).setDuration(55L).withEndAction {
                v.animate().scaleX(1f).scaleY(1f).setDuration(85L).start()
            }.start()

            binding.tasbihRingView.setProgress(next, target)
            if (target < 9999 && next > 0 && next % target == 0) {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.tasbih_cycle_done, target),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        binding.chipGroupTasbihPhrase.setOnCheckedStateChangeListener { _, checkedIds ->
            if (suppressListeners || checkedIds.isEmpty()) return@setOnCheckedStateChangeListener
            val phrase = phraseChips[checkedIds.first()] ?: return@setOnCheckedStateChangeListener
            prayerPrefs.inAppTasbihPhrase = phrase
            binding.tvActiveTasbihPhrase.text = phrase
        }

        binding.chipGroupTasbihTarget.setOnCheckedStateChangeListener { _, checkedIds ->
            if (suppressListeners || checkedIds.isEmpty()) return@setOnCheckedStateChangeListener
            val target = targetChips[checkedIds.first()] ?: return@setOnCheckedStateChangeListener
            prayerPrefs.inAppTasbihTarget = target
            binding.tasbihRingView.setProgress(prayerPrefs.inAppTasbihCount, target)
        }

        binding.btnTasbihReset.setOnClickListener {
            prayerPrefs.inAppTasbihCount = 0
            binding.tasbihRingView.setProgress(0, prayerPrefs.inAppTasbihTarget)
        }

        binding.btnTasbihEdit.setOnClickListener {
            showEditTasbihDialog()
        }

        binding.btnVoiceListenToggle.setOnClickListener {
            host?.toggleBackgroundVoiceRecognition()
        }

        binding.switchTasbihFloating.setOnCheckedChangeListener { _, isChecked ->
            if (suppressListeners) return@setOnCheckedChangeListener
            if (isChecked) {
                host?.requestEnableFloatingCounter()
            } else {
                host?.disableFloatingCounter()
            }
        }

        binding.btnResetVoiceCounts.setOnClickListener {
            dhikrPrefs.resetVoiceCounts()
            VoiceDhikrService.clearLiveMessages()
            refreshUi()
            Toast.makeText(requireContext(), R.string.voice_reset_toast, Toast.LENGTH_SHORT).show()
        }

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

    private fun showEditTasbihDialog() {
        val ctx = requireContext()
        val dialogBinding = DialogEditTasbihBinding.inflate(layoutInflater)
        dialogBinding.etEditTasbihCount.setText(prayerPrefs.inAppTasbihCount.toString())
        dialogBinding.etEditTasbihTarget.setText(prayerPrefs.inAppTasbihTarget.toString())

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.dialog_edit_tasbih_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.dialog_save, null)
            .setNegativeButton(R.string.dialog_cancel, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val c = dialogBinding.etEditTasbihCount.text?.toString()?.trim()?.toIntOrNull()
                val t = dialogBinding.etEditTasbihTarget.text?.toString()?.trim()?.toIntOrNull()
                if (c != null) prayerPrefs.inAppTasbihCount = c.coerceIn(0, 9999)
                if (t != null && t >= 1) prayerPrefs.inAppTasbihTarget = t.coerceIn(1, 9999)
                refreshUi()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    override fun refreshUi() {
        if (_binding == null || !isAdded) return
        val ctx = requireContext()

        suppressListeners = true
        val phrase = prayerPrefs.inAppTasbihPhrase
        binding.tvActiveTasbihPhrase.text = phrase
        val matchedPhraseChip = phraseChips.entries.firstOrNull { it.value == phrase }?.key
            ?: R.id.chipPhraseSubhan
        binding.chipGroupTasbihPhrase.check(matchedPhraseChip)

        val target = prayerPrefs.inAppTasbihTarget
        val matchedTargetChip = targetChips.entries.firstOrNull { it.value == target }?.key
        if (matchedTargetChip != null) {
            binding.chipGroupTasbihTarget.check(matchedTargetChip)
        }
        binding.tasbihRingView.setProgress(prayerPrefs.inAppTasbihCount, target)

        // Floating switch & count
        val floatingActive = dhikrPrefs.floatingEnabled && FloatingTasbihService.canDrawOverlays(ctx)
        binding.switchTasbihFloating.isChecked = floatingActive
        binding.tvTasbihFloatingCount.text =
            "${FloatingTasbihMath.formatEnglishCount(dhikrPrefs.floatingCount)} / ${FloatingTasbihMath.MAX_COUNT}"
        suppressListeners = false

        // Voice background state
        val listening = VoiceDhikrService.isRunning
        if (listening) {
            binding.btnVoiceListenToggle.setText(R.string.btn_voice_stop)
            binding.btnVoiceListenToggle.setIconResource(R.drawable.ic_stop)
            binding.btnVoiceListenToggle.setBackgroundColor(
                ContextCompat.getColor(ctx, R.color.danger_icon)
            )
            val heard = VoiceDhikrService.lastHeardText
            binding.tvVoiceLiveStatus.text = if (heard.isNotBlank()) {
                getString(R.string.voice_heard_prefix, heard)
            } else {
                getString(R.string.voice_status_listening)
            }
        } else {
            binding.btnVoiceListenToggle.setText(R.string.btn_voice_start)
            binding.btnVoiceListenToggle.setIconResource(R.drawable.ic_mic)
            binding.btnVoiceListenToggle.setBackgroundColor(
                ContextCompat.getColor(ctx, R.color.brand_primary)
            )
            binding.tvVoiceLiveStatus.setText(R.string.voice_status_idle)
        }

        val matched = VoiceDhikrService.lastMatchedSummary
        if (matched.isNotBlank()) {
            binding.tvVoiceLastMatched.visibility = View.VISIBLE
            binding.tvVoiceLastMatched.text = matched
        } else {
            binding.tvVoiceLastMatched.visibility = View.GONE
        }

        val counts = dhikrPrefs.getVoiceCountsMap()
        binding.tvVoiceTotalBadge.text = getString(R.string.voice_total_badge, counts.values.sum())
        if (counts.isEmpty()) {
            binding.tvVoiceSummary.visibility = View.GONE
        } else {
            val byId = dhikrPrefs.getAllAvailableItems().associateBy { it.id }
            val top = counts.entries.sortedByDescending { it.value }.take(4).mapNotNull { (id, cnt) ->
                val title = byId[id]?.title ?: return@mapNotNull null
                val shortTitle = if (title.length > 24) title.take(24) + "…" else title
                "$shortTitle ($cnt)"
            }.joinToString(" • ")
            binding.tvVoiceSummary.visibility = if (top.isNotBlank()) View.VISIBLE else View.GONE
            binding.tvVoiceSummary.text = top
        }
    }
}
