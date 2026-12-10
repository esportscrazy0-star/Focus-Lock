package com.personal.transformos

import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.recyclerview.widget.RecyclerView

data class ShieldAppRow(val name: String, val pkg: String, val icon: Drawable, var blocked: Boolean)

class AppShieldAdapter(
    private var items: List<ShieldAppRow>,
    private val onToggle: (ShieldAppRow, Boolean) -> Unit
) : RecyclerView.Adapter<AppShieldAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val iv: ImageView = v.findViewById(R.id.ivShieldAppIcon)
        val tvName: TextView = v.findViewById(R.id.tvShieldAppName)
        val tvPkg: TextView = v.findViewById(R.id.tvShieldAppPkg)
        val sw: SwitchCompat = v.findViewById(R.id.swShieldApp)
    }

    fun update(list: List<ShieldAppRow>) { items = list; notifyDataSetChanged() }
    override fun onCreateViewHolder(p: ViewGroup, vt: Int): VH =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_shield_app, p, false))
    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val it = items[pos]
        h.iv.setImageDrawable(it.icon)
        h.tvName.text = it.name
        h.tvPkg.text = if (TransformStore.INSTAGRAM_PKGS.contains(it.pkg)) "${it.pkg} • 45m/60m Smart Cap" else it.pkg
        h.sw.setOnCheckedChangeListener(null)
        h.sw.isChecked = it.blocked
        h.sw.setOnCheckedChangeListener { _, chk -> onToggle(it, chk) }
    }
}
