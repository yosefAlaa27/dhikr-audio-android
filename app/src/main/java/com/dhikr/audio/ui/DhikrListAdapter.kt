package com.dhikr.audio.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.dhikr.audio.R
import com.dhikr.audio.audio.PlaybackSpeed
import com.dhikr.audio.data.DhikrItem
import com.dhikr.audio.databinding.ItemDhikrBinding

class DhikrListAdapter(
    private var items: List<DhikrItem>,
    private var selectedIds: Set<String>,
    private var globalSpeed: Float,
    private var speedOverrides: Map<String, Float>,
    private var voiceCounts: Map<String, Int>,
    private val onToggleItem: (DhikrItem, Boolean) -> Unit,
    private val onPreviewClick: (DhikrItem) -> Unit,
    private val onSpeedClick: (DhikrItem) -> Unit,
    private val onDeleteCustom: (DhikrItem) -> Unit
) : RecyclerView.Adapter<DhikrListAdapter.DhikrViewHolder>() {

    private var playingId: String? = null

    fun updateState(
        newItems: List<DhikrItem>,
        newSelectedIds: Set<String>,
        newGlobalSpeed: Float,
        newSpeedOverrides: Map<String, Float>,
        newVoiceCounts: Map<String, Int>
    ) {
        items = newItems
        selectedIds = newSelectedIds
        globalSpeed = newGlobalSpeed
        speedOverrides = newSpeedOverrides
        voiceCounts = newVoiceCounts
        notifyDataSetChanged()
    }

    fun updateSelection(newSelectedIds: Set<String>) {
        selectedIds = newSelectedIds
        notifyDataSetChanged()
    }

    fun updateSpeeds(newGlobalSpeed: Float, newSpeedOverrides: Map<String, Float>) {
        globalSpeed = newGlobalSpeed
        speedOverrides = newSpeedOverrides
        notifyDataSetChanged()
    }

    fun updateVoiceCounts(newVoiceCounts: Map<String, Int>) {
        voiceCounts = newVoiceCounts
        notifyDataSetChanged()
    }

    fun setPlayingId(newPlayingId: String?) {
        if (playingId == newPlayingId) return
        playingId = newPlayingId
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DhikrViewHolder {
        val binding = ItemDhikrBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return DhikrViewHolder(binding)
    }

    override fun onBindViewHolder(holder: DhikrViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class DhikrViewHolder(
        private val binding: ItemDhikrBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: DhikrItem) {
            val ctx = binding.root.context
            binding.tvDhikrTitle.text = item.title

            val spokenCount = voiceCounts[item.id] ?: 0
            binding.tvDhikrSubtitle.text = if (spokenCount > 0) {
                item.subtitle + ctx.getString(R.string.voice_item_spoken_suffix, spokenCount)
            } else {
                item.subtitle
            }

            val isChecked = item.id in selectedIds
            binding.checkboxDhikr.setOnCheckedChangeListener(null)
            binding.checkboxDhikr.isChecked = isChecked
            binding.checkboxDhikr.setOnCheckedChangeListener { _, checked ->
                onToggleItem(item, checked)
            }

            binding.root.setOnClickListener {
                onToggleItem(item, !isChecked)
            }

            // Per-item speed badge
            val overrideSpeed = speedOverrides[item.id]
            val effectiveSpeed = overrideSpeed ?: globalSpeed
            binding.tvItemSpeed.text = PlaybackSpeed.formatLabel(effectiveSpeed)
            if (overrideSpeed != null) {
                binding.btnItemSpeedCard.setCardBackgroundColor(
                    ContextCompat.getColor(ctx, R.color.brand_primary_container)
                )
                binding.btnItemSpeedCard.strokeColor =
                    ContextCompat.getColor(ctx, R.color.brand_primary)
                binding.tvItemSpeed.setTextColor(
                    ContextCompat.getColor(ctx, R.color.brand_on_primary_container)
                )
            } else {
                binding.btnItemSpeedCard.setCardBackgroundColor(
                    ContextCompat.getColor(ctx, R.color.app_background)
                )
                binding.btnItemSpeedCard.strokeColor =
                    ContextCompat.getColor(ctx, R.color.card_stroke)
                binding.tvItemSpeed.setTextColor(
                    ContextCompat.getColor(ctx, R.color.text_secondary)
                )
            }
            binding.btnItemSpeedCard.setOnClickListener {
                onSpeedClick(item)
            }

            if (item.isCustom) {
                binding.btnDeleteCustomCard.visibility = View.VISIBLE
                binding.btnDeleteCustomCard.setOnClickListener {
                    onDeleteCustom(item)
                }
            } else {
                binding.btnDeleteCustomCard.visibility = View.GONE
                binding.btnDeleteCustomCard.setOnClickListener(null)
            }

            val isPlaying = playingId == item.id
            if (isPlaying) {
                binding.btnPlayPreviewCard.setCardBackgroundColor(
                    ContextCompat.getColor(ctx, R.color.play_btn_active_bg)
                )
                binding.ivPlayPreview.setImageResource(R.drawable.ic_stop)
                binding.ivPlayPreview.setColorFilter(
                    ContextCompat.getColor(ctx, R.color.play_btn_active_icon)
                )
                binding.ivPlayPreview.contentDescription = ctx.getString(R.string.cd_stop_preview)
            } else {
                binding.btnPlayPreviewCard.setCardBackgroundColor(
                    ContextCompat.getColor(ctx, R.color.play_btn_bg)
                )
                binding.ivPlayPreview.setImageResource(R.drawable.ic_play)
                binding.ivPlayPreview.setColorFilter(
                    ContextCompat.getColor(ctx, R.color.play_btn_icon)
                )
                binding.ivPlayPreview.contentDescription = ctx.getString(R.string.cd_play_preview)
            }

            binding.btnPlayPreviewCard.setOnClickListener {
                onPreviewClick(item)
            }
        }
    }
}
