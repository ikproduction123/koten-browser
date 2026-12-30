package com.example.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.R
import com.example.browser.BrowserTab
import com.example.browser.UrlHelper
import com.example.databinding.ItemTabCardBinding

class TabsAdapter(
    private val onTabClick: (BrowserTab) -> Unit,
    private val onTabClose: (BrowserTab) -> Unit
) : RecyclerView.Adapter<TabsAdapter.ViewHolder>() {

    private var tabs: List<BrowserTab> = emptyList()
    private var activeTabId: String = ""
    private var isPrivateMode: Boolean = false

    fun submitList(newTabs: List<BrowserTab>, selectedTabId: String, privateMode: Boolean) {
        tabs = newTabs
        activeTabId = selectedTabId
        isPrivateMode = privateMode
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = tabs.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemTabCardBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val tab = tabs[position]
        val ctx = holder.itemView.context
        val isActive = tab.id == activeTabId

        val cardBg = if (isPrivateMode) R.color.koten_private_surface else R.color.koten_surface
        val previewBg = if (isPrivateMode) R.color.koten_private_bg else R.color.koten_surface_elevated
        val strokeColor = when {
            isActive && isPrivateMode -> R.color.koten_private_accent
            isActive -> R.color.koten_accent_orange
            isPrivateMode -> R.color.koten_private_divider
            else -> R.color.koten_divider
        }
        val titleColor = if (isPrivateMode) R.color.koten_private_text_primary else R.color.koten_text_primary
        val subColor = if (isPrivateMode) R.color.koten_private_text_secondary else R.color.koten_text_secondary

        holder.binding.tabCard.setCardBackgroundColor(ContextCompat.getColor(ctx, cardBg))
        holder.binding.tabCard.strokeColor = ContextCompat.getColor(ctx, strokeColor)
        holder.binding.tabCard.strokeWidth = if (isActive) {
            (2.5f * ctx.resources.displayMetrics.density).toInt()
        } else {
            (1f * ctx.resources.displayMetrics.density).toInt()
        }
        holder.binding.tabPreviewBox.setBackgroundColor(ContextCompat.getColor(ctx, previewBg))
        holder.binding.tvTabTitle.setTextColor(ContextCompat.getColor(ctx, titleColor))
        holder.binding.tvTabHost.setTextColor(ContextCompat.getColor(ctx, subColor))
        holder.binding.btnCloseTab.setColorFilter(ContextCompat.getColor(ctx, titleColor))

        val host = UrlHelper.extractDisplayHost(tab.url)
        holder.binding.tvTabTitle.text = if (tab.isHome) {
            if (isPrivateMode) ctx.getString(R.string.private_mode_title) else ctx.getString(R.string.new_tab_title)
        } else {
            tab.title.ifBlank { host }
        }
        holder.binding.tvTabHost.text = if (tab.isHome) {
            if (isPrivateMode) ctx.getString(R.string.private_mode_badge) else ctx.getString(R.string.app_name)
        } else {
            host
        }

        if (tab.favicon != null) {
            holder.binding.ivTabFavicon.clearColorFilter()
            holder.binding.ivTabFavicon.setImageBitmap(tab.favicon)
        } else {
            holder.binding.ivTabFavicon.setImageResource(
                if (isPrivateMode) R.drawable.ic_private_mask else R.drawable.ic_globe
            )
            holder.binding.ivTabFavicon.setColorFilter(ContextCompat.getColor(ctx, subColor))
        }

        if (tab.preview != null && !tab.isHome) {
            holder.binding.ivTabPreview.setImageBitmap(tab.preview)
            holder.binding.ivTabPreview.visibility = View.VISIBLE
            holder.binding.tabPreviewPlaceholder.visibility = View.GONE
        } else {
            holder.binding.ivTabPreview.visibility = View.GONE
            holder.binding.tabPreviewPlaceholder.visibility = View.VISIBLE
            holder.binding.ivPlaceholderLogo.setImageResource(
                if (isPrivateMode) R.drawable.ic_private_mask else R.drawable.img_koten_emblem
            )
        }

        holder.binding.tabCard.setOnClickListener { onTabClick(tab) }
        holder.binding.btnCloseTab.setOnClickListener { onTabClose(tab) }
    }

    class ViewHolder(val binding: ItemTabCardBinding) : RecyclerView.ViewHolder(binding.root)
}
