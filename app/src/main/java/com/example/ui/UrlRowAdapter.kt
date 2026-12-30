package com.example.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.R
import com.example.databinding.ItemUrlRowBinding

data class UrlRowItem(
    val id: Long = 0,
    val title: String,
    val subtitle: String,
    val url: String,
    val iconRes: Int? = null,
    val showDelete: Boolean = false
)

class UrlRowAdapter(
    private val onItemClick: (UrlRowItem) -> Unit,
    private val onDeleteClick: ((UrlRowItem) -> Unit)? = null
) : RecyclerView.Adapter<UrlRowAdapter.ViewHolder>() {

    private var items: List<UrlRowItem> = emptyList()
    private var isPrivateMode: Boolean = false

    fun submitList(newItems: List<UrlRowItem>, privateMode: Boolean = false) {
        items = newItems
        isPrivateMode = privateMode
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemUrlRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val ctx = holder.itemView.context

        holder.binding.tvRowTitle.text = item.title
        holder.binding.tvRowSubtitle.text = item.subtitle

        if (isPrivateMode) {
            holder.binding.tvRowTitle.setTextColor(ContextCompat.getColor(ctx, R.color.koten_private_text_primary))
            holder.binding.tvRowSubtitle.setTextColor(ContextCompat.getColor(ctx, R.color.koten_private_text_secondary))
            holder.binding.rowBadgeContainer.setBackgroundResource(R.drawable.bg_address_bar_private)
        } else {
            holder.binding.tvRowTitle.setTextColor(ContextCompat.getColor(ctx, R.color.koten_text_primary))
            holder.binding.tvRowSubtitle.setTextColor(ContextCompat.getColor(ctx, R.color.koten_text_secondary))
            holder.binding.rowBadgeContainer.setBackgroundResource(R.drawable.bg_address_bar)
        }

        if (item.iconRes != null) {
            holder.binding.ivRowIcon.setImageResource(item.iconRes)
            holder.binding.ivRowIcon.setColorFilter(
                ContextCompat.getColor(
                    ctx,
                    if (isPrivateMode) R.color.koten_private_accent else R.color.koten_accent_orange
                )
            )
            holder.binding.ivRowIcon.visibility = View.VISIBLE
            holder.binding.tvRowInitial.visibility = View.GONE
        } else {
            holder.binding.ivRowIcon.visibility = View.GONE
            holder.binding.tvRowInitial.visibility = View.VISIBLE
            holder.binding.tvRowInitial.text = item.title.trim().firstOrNull()
                ?.uppercaseChar()?.toString() ?: "W"
        }

        holder.binding.btnRowAction.visibility = if (item.showDelete && onDeleteClick != null) View.VISIBLE else View.GONE
        holder.binding.btnRowAction.setOnClickListener { onDeleteClick?.invoke(item) }
        holder.binding.urlRowRoot.setOnClickListener { onItemClick(item) }
    }

    class ViewHolder(val binding: ItemUrlRowBinding) : RecyclerView.ViewHolder(binding.root)
}
