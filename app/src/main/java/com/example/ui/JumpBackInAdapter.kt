package com.example.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.R
import com.example.browser.BrowserTab
import com.example.browser.UrlHelper
import com.example.databinding.ItemJumpBackInBinding

class JumpBackInAdapter(
    private val onTabClick: (BrowserTab) -> Unit
) : RecyclerView.Adapter<JumpBackInAdapter.ViewHolder>() {

    private var tabs: List<BrowserTab> = emptyList()
    private var isPrivateMode: Boolean = false

    fun submitList(newTabs: List<BrowserTab>, privateMode: Boolean) {
        tabs = newTabs
        isPrivateMode = privateMode
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = tabs.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemJumpBackInBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val tab = tabs[position]
        val ctx = holder.itemView.context

        holder.binding.jumpCard.setCardBackgroundColor(
            ContextCompat.getColor(ctx, if (isPrivateMode) R.color.koten_private_surface else R.color.koten_surface)
        )
        holder.binding.jumpCard.strokeColor = ContextCompat.getColor(
            ctx, if (isPrivateMode) R.color.koten_private_divider else R.color.koten_divider
        )
        holder.binding.tvJumpTitle.setTextColor(
            ContextCompat.getColor(ctx, if (isPrivateMode) R.color.koten_private_text_primary else R.color.koten_text_primary)
        )
        holder.binding.tvJumpHost.setTextColor(
            ContextCompat.getColor(ctx, if (isPrivateMode) R.color.koten_private_text_secondary else R.color.koten_text_secondary)
        )

        val host = UrlHelper.extractDisplayHost(tab.url)
        holder.binding.tvJumpTitle.text = tab.title.ifBlank { host.ifBlank { ctx.getString(R.string.new_tab_title) } }
        holder.binding.tvJumpHost.text = host

        if (tab.favicon != null) {
            holder.binding.ivJumpFavicon.setImageBitmap(tab.favicon)
            holder.binding.ivJumpFavicon.visibility = View.VISIBLE
            holder.binding.tvJumpInitial.visibility = View.GONE
        } else {
            holder.binding.ivJumpFavicon.visibility = View.GONE
            holder.binding.tvJumpInitial.visibility = View.VISIBLE
            holder.binding.tvJumpInitial.text = host.firstOrNull()?.uppercaseChar()?.toString() ?: "K"
        }

        holder.binding.jumpCard.setOnClickListener { onTabClick(tab) }
    }

    class ViewHolder(val binding: ItemJumpBackInBinding) : RecyclerView.ViewHolder(binding.root)
}
