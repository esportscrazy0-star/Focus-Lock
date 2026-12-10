package com.personal.transformos

import com.personal.transformos.R

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.recyclerview.widget.RecyclerView

class MediaReminderAdapter(
    private var items: List<MediaReminder>,
    private val onPreview: (MediaReminder) -> Unit,
    private val onToggle: (MediaReminder, Boolean) -> Unit,
    private val onDelete: (MediaReminder) -> Unit
) : RecyclerView.Adapter<MediaReminderAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val tvTitle: TextView = v.findViewById(R.id.tvMRemTitle)
        val tvMeta: TextView = v.findViewById(R.id.tvMRemMeta)
        val sw: SwitchCompat = v.findViewById(R.id.swMRemOn)
        val btnPrev: Button = v.findViewById(R.id.btnMRemPreview)
        val btnDel: Button = v.findViewById(R.id.btnMRemDelete)
    }

    fun update(list: List<MediaReminder>) { items = list; notifyDataSetChanged() }
    override fun onCreateViewHolder(p: ViewGroup, vt: Int): VH =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_media_reminder, p, false))
    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val item = items[pos]
        val icon = when (item.mediaType) { "VIDEO" -> "🎬"; "PHOTO" -> "🖼"; else -> "📝" }
        h.tvTitle.text = "$icon ${item.title}"
        h.tvMeta.text = "⏰ ${item.timeHHMM}  •  ${if (item.repeatDaily) "Daily" else "Once"}  •  ${item.mediaType}"
        h.sw.setOnCheckedChangeListener(null)
        h.sw.isChecked = item.enabled
        h.sw.setOnCheckedChangeListener { _, checked -> onToggle(item, checked) }
        h.btnPrev.setOnClickListener { onPreview(item) }
        h.btnDel.setOnClickListener { onDelete(item) }
    }
}
