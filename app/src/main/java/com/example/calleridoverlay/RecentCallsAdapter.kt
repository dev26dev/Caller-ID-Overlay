package com.example.calleridoverlay

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.calleridoverlay.databinding.ItemRecentCallBinding

class RecentCallsAdapter(
    private val onItemClick: (RecentCallItem) -> Unit,
    private val onCallClick: (RecentCallItem) -> Unit
) : RecyclerView.Adapter<RecentCallsAdapter.RecentCallViewHolder>() {

    private val items = mutableListOf<RecentCallItem>()

    fun submitList(newItems: List<RecentCallItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecentCallViewHolder {
        val binding = ItemRecentCallBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return RecentCallViewHolder(binding)
    }

    override fun onBindViewHolder(holder: RecentCallViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class RecentCallViewHolder(
        private val binding: ItemRecentCallBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: RecentCallItem) {
            binding.recentNameText.text = item.displayName
            binding.recentMetaText.text = item.metaLine
            binding.root.setOnClickListener { onItemClick(item) }
            binding.callRecentButton.setOnClickListener { onCallClick(item) }
        }
    }
}
