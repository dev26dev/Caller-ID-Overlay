package com.example.calleridoverlay

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.calleridoverlay.databinding.ItemContactBinding

class ContactsAdapter(
    private val onItemClick: (LocalContact) -> Unit,
    private val onCallClick: (LocalContact) -> Unit,
    private val onDeleteClick: (LocalContact) -> Unit
) : RecyclerView.Adapter<ContactsAdapter.ContactViewHolder>() {

    private val items = mutableListOf<LocalContact>()

    fun submitList(newItems: List<LocalContact>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ContactViewHolder {
        val binding = ItemContactBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ContactViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ContactViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ContactViewHolder(
        private val binding: ItemContactBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(contact: LocalContact) {
            binding.contactNameText.text = contact.name
            binding.contactNumberText.text = contact.phoneNumber
            binding.avatarText.text = contact.name.take(1).uppercase()
            
            binding.root.setOnClickListener { onItemClick(contact) }
            binding.callContactButton.setOnClickListener { onCallClick(contact) }
            binding.root.setOnLongClickListener { 
                onDeleteClick(contact)
                true
            }
        }
    }
}
