package com.dhikr.audio.ui

import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.dhikr.audio.R
import com.dhikr.audio.data.HisnDhikrEntry
import com.dhikr.audio.databinding.ItemHisnDhikrBinding
import java.util.Locale

class HisnDhikrAdapter(
    private val entries: List<HisnDhikrEntry>,
    private val onPlayAudio: (HisnDhikrEntry) -> Unit
) : RecyclerView.Adapter<HisnDhikrAdapter.Holder>() {

    private val progressMap = HashMap<String, Int>()
    private var playingId: String? = null

    fun setPlayingId(id: String?) {
        if (playingId == id) return
        playingId = id
        notifyDataSetChanged()
    }

    fun resetAllCounts() {
        progressMap.clear()
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemHisnDhikrBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(entries[position])
    }

    override fun getItemCount(): Int = entries.size

    inner class Holder(private val binding: ItemHisnDhikrBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(entry: HisnDhikrEntry) {
            val ctx = binding.root.context
            val done = progressMap[entry.id] ?: 0
            val completed = done >= entry.repeatCount

            binding.tvHisnText.text = entry.text
            binding.tvHisnSource.text = entry.source

            if (completed) {
                binding.tvHisnCounterPill.text = ctx.getString(R.string.hisn_done_label)
                binding.tvHisnCounterPill.setTextColor(ContextCompat.getColor(ctx, R.color.brand_on_primary))
                binding.tvHisnCounterPill.backgroundTintList =
                    ContextCompat.getColorStateList(ctx, R.color.brand_primary)
                binding.cardHisnItem.strokeColor = ContextCompat.getColor(ctx, R.color.brand_primary)
            } else {
                binding.tvHisnCounterPill.text =
                    String.format(Locale.US, "%d / %d", done, entry.repeatCount)
                binding.tvHisnCounterPill.setTextColor(
                    ContextCompat.getColor(ctx, R.color.brand_on_primary_container)
                )
                binding.tvHisnCounterPill.backgroundTintList = null
                binding.cardHisnItem.strokeColor = ContextCompat.getColor(ctx, R.color.card_stroke)
            }

            binding.cardHisnItem.setOnClickListener { view ->
                val cur = progressMap[entry.id] ?: 0
                if (cur < entry.repeatCount) {
                    progressMap[entry.id] = cur + 1
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    view.animate().scaleX(0.98f).scaleY(0.98f).setDuration(55L).withEndAction {
                        view.animate().scaleX(1f).scaleY(1f).setDuration(80L).start()
                    }.start()
                    val pos = bindingAdapterPosition
                    if (pos != RecyclerView.NO_POSITION) {
                        notifyItemChanged(pos)
                    }
                }
            }

            if (entry.audioResId != null) {
                binding.btnHisnPlay.visibility = View.VISIBLE
                val isPlaying = playingId == entry.id
                if (isPlaying) {
                    binding.btnHisnPlay.setCardBackgroundColor(
                        ContextCompat.getColor(ctx, R.color.play_btn_active_bg)
                    )
                    binding.ivHisnPlay.setImageResource(R.drawable.ic_stop)
                    binding.ivHisnPlay.setColorFilter(
                        ContextCompat.getColor(ctx, R.color.play_btn_active_icon)
                    )
                } else {
                    binding.btnHisnPlay.setCardBackgroundColor(
                        ContextCompat.getColor(ctx, R.color.play_btn_bg)
                    )
                    binding.ivHisnPlay.setImageResource(R.drawable.ic_play)
                    binding.ivHisnPlay.setColorFilter(
                        ContextCompat.getColor(ctx, R.color.play_btn_icon)
                    )
                }
                binding.btnHisnPlay.setOnClickListener {
                    onPlayAudio(entry)
                }
            } else {
                binding.btnHisnPlay.visibility = View.GONE
                binding.btnHisnPlay.setOnClickListener(null)
            }
        }
    }
}
