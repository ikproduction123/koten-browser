package com.example.ui

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.R
import com.example.data.ShortcutEntity
import com.example.databinding.ItemShortcutBinding
import java.util.Locale

class ShortcutAdapter(
    private val onShortcutClick: (ShortcutEntity) -> Unit,
    private val onShortcutLongClick: (ShortcutEntity) -> Unit,
    private val onAddClick: () -> Unit
) : RecyclerView.Adapter<ShortcutAdapter.ViewHolder>() {

    private var items: List<ShortcutEntity> = emptyList()
    private var isPrivateMode: Boolean = false

    fun submitList(newItems: List<ShortcutEntity>, privateMode: Boolean) {
        items = newItems
        isPrivateMode = privateMode
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size + 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemShortcutBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val ctx = holder.itemView.context
        val tileBg = holder.binding.shortcutTile.background.mutate() as? GradientDrawable
        if (isPrivateMode) {
            tileBg?.setColor(ContextCompat.getColor(ctx, R.color.koten_private_surface))
            tileBg?.setStroke(1, ContextCompat.getColor(ctx, R.color.koten_private_divider))
            holder.binding.tvShortcutTitle.setTextColor(ContextCompat.getColor(ctx, R.color.koten_private_text_primary))
        } else {
            tileBg?.setColor(ContextCompat.getColor(ctx, R.color.koten_shortcut_bg))
            tileBg?.setStroke(1, ContextCompat.getColor(ctx, R.color.koten_divider))
            holder.binding.tvShortcutTitle.setTextColor(ContextCompat.getColor(ctx, R.color.koten_text_primary))
        }

        if (position == items.size) {
            holder.binding.tvShortcutInitial.visibility = View.GONE
            holder.binding.ivShortcutAdd.visibility = View.VISIBLE
            holder.binding.ivShortcutAdd.setColorFilter(
                ContextCompat.getColor(
                    ctx,
                    if (isPrivateMode) R.color.koten_private_text_primary else R.color.koten_icon_primary
                )
            )
            holder.binding.tvShortcutTitle.setText(R.string.add_shortcut)
            holder.binding.shortcutRoot.contentDescription = ctx.getString(R.string.cd_add_shortcut)
            holder.binding.shortcutRoot.setOnClickListener { onAddClick() }
            holder.binding.shortcutRoot.setOnLongClickListener(null)
            return
        }

        val item = items[position]
        holder.binding.tvShortcutInitial.visibility = View.VISIBLE
        holder.binding.ivShortcutAdd.visibility = View.GONE
        holder.binding.tvShortcutTitle.text = item.title
        holder.binding.shortcutRoot.contentDescription = item.title
        holder.binding.tvShortcutInitial.text = item.title.trim().firstOrNull()
            ?.uppercaseChar()?.toString() ?: "W"

        val badgeColor = try {
            Color.parseColor(item.badgeColorHex)
        } catch (_: Exception) {
            ContextCompat.getColor(ctx, R.color.koten_accent_orange)
        }
        val circleBg = holder.binding.tvShortcutInitial.background.mutate() as? GradientDrawable
        circleBg?.setColor(badgeColor)

        holder.binding.shortcutRoot.setOnClickListener { onShortcutClick(item) }
        holder.binding.shortcutRoot.setOnLongClickListener {
            onShortcutLongClick(item)
            true
        }
    }

    class ViewHolder(val binding: ItemShortcutBinding) : RecyclerView.ViewHolder(binding.root)
}
