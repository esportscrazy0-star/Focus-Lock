package com.personal.transformos

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class RoutineAdapter(
    private var items: List<RoutineTask>,
    private val onToggle: (RoutineTask, Boolean) -> Unit,
    private val onEdit: (RoutineTask) -> Unit,
    private val onDelete: (RoutineTask) -> Unit
) : RecyclerView.Adapter<RoutineAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val cb: CheckBox = v.findViewById(R.id.cbRoutineDone)
        val boxText: LinearLayout = v.findViewById(R.id.boxRoutineText)
        val title: TextView = v.findViewById(R.id.tvRoutineTitle)
        val pillar: TextView = v.findViewById(R.id.tvRoutinePillar)
        val details: TextView = v.findViewById(R.id.tvRoutineDetails)
        val btnEdit: TextView = v.findViewById(R.id.btnRoutineEdit)
        val btnDel: TextView = v.findViewById(R.id.btnRoutineDel)
    }

    fun update(list: List<RoutineTask>) { items = list; notifyDataSetChanged() }
    override fun onCreateViewHolder(p: ViewGroup, vt: Int): VH =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_routine_row, p, false))
    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val item = items[pos]
        h.title.text = item.title
        h.pillar.text = if (item.timeSlot.isNotBlank()) "⏰ ${item.timeSlot}  •  ${item.pillar}" else item.pillar
        if (item.details.isNotBlank()) {
            h.details.visibility = View.VISIBLE
            h.details.text = item.details
        } else {
            h.details.visibility = View.GONE
        }
        h.title.paintFlags = if (item.done) (h.title.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG) else (h.title.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv())
        h.title.alpha = if (item.done) 0.55f else 1.0f

        h.cb.setOnCheckedChangeListener(null)
        h.cb.isChecked = item.done
        h.cb.setOnCheckedChangeListener { _, checked -> onToggle(item, checked) }
        h.boxText.setOnClickListener { onEdit(item) }
        h.btnEdit.setOnClickListener { onEdit(item) }
        h.btnDel.setOnClickListener { onDelete(item) }
    }
}
