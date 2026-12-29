package com.dhikr.audio.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.dhikr.audio.R
import com.dhikr.audio.data.DhikrItem
import com.dhikr.audio.databinding.ItemDhikrBinding

class DhikrListAdapter(
    private var items: List<DhikrItem>,
    private var selectedIds: Set<String>,
    private val onToggleItem: (DhikrItem, Boolean) -> Unit,
    private val onPreviewClick: (DhikrItem) -> Unit,
    private val onDeleteCustom: (DhikrItem) -> Unit
) : RecyclerView.Adapter<DhikrListAdapter.DhikrViewHolder>() {

    private var playingId: String? = null

    fun updateItems(newItems: List<DhikrItem>, newSelectedIds: Set<String>) {
        items = newItems
        selectedIds = newSelectedIds
        notifyDataSetChanged()
    }

    fun updateSelection(newSelectedIds: Set<String>) {
        selectedIds = newSelectedIds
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
            binding.tvDhikrSubtitle.text = item.subtitle

            val isChecked = item.id in selectedIds
            binding.checkboxDhikr.setOnCheckedChangeListener(null)
            binding.checkboxDhikr.isChecked = isChecked
            binding.checkboxDhikr.setOnCheckedChangeListener { _, checked ->
                onToggleItem(item, checked)
            }

            binding.root.setOnClickListener {
                onToggleItem(item, !isChecked)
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
