package com.personal.transformos

import com.personal.transformos.R

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class VoiceSectionAdapter(
    private var items: List<VoiceSection>,
    private val onPlay: (VoiceSection) -> Unit,
    private val onElevenLabs: (VoiceSection) -> Unit,
    private val onRecordOwn: (VoiceSection) -> Unit,
    private val onDelete: (VoiceSection) -> Unit
) : RecyclerView.Adapter<VoiceSectionAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val tvNum: TextView = v.findViewById(R.id.tvVoiceSecNum)
        val tvName: TextView = v.findViewById(R.id.tvVoiceSecName)
        val tvBadge: TextView = v.findViewById(R.id.tvVoiceSecBadge)
        val tvText: TextView = v.findViewById(R.id.tvVoiceSecText)
        val btnPlay: Button = v.findViewById(R.id.btnVoiceSecPlay)
        val btnEleven: Button = v.findViewById(R.id.btnVoiceSecEleven)
        val btnRec: Button = v.findViewById(R.id.btnVoiceSecRec)
        val btnDel: Button = v.findViewById(R.id.btnVoiceSecDel)
    }

    fun update(list: List<VoiceSection>) { items = list; notifyDataSetChanged() }
    override fun onCreateViewHolder(p: ViewGroup, vt: Int): VH =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_voice_section, p, false))
    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val item = items[pos]
        h.tvNum.text = "#${item.sectionNumber}"
        h.tvName.text = item.name
        h.tvBadge.text = when (item.audioSource) {
            "ELEVENLABS" -> "⚡ ElevenLabs MP3"
            "RECORDED" -> "🎙 My Real Voice"
            else -> "🔊 Built-in Voice"
        }
        h.tvText.text = item.text
        h.btnPlay.setOnClickListener { onPlay(item) }
        h.btnEleven.setOnClickListener { onElevenLabs(item) }
        h.btnRec.setOnClickListener { onRecordOwn(item) }
        h.btnDel.setOnClickListener { onDelete(item) }
    }
}
