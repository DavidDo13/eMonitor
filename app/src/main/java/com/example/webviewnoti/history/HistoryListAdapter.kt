package com.example.webviewnoti.history

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.webviewnoti.databinding.ItemHistoryBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistoryListAdapter : RecyclerView.Adapter<HistoryListAdapter.VH>() {

    private val data = mutableListOf<MessageEntity>()
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    inner class VH(val binding: ItemHistoryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun getItemCount(): Int = data.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val m = data[position]
        holder.binding.txtTitle.text = m.title
        holder.binding.txtBody.text = m.message
        holder.binding.txtMeta.text =
            "${fmt.format(Date(m.createdAt))} • ${m.type} • ${m.topic ?: ""}"
    }

    fun submitList(list: List<MessageEntity>) {
        data.clear()
        data.addAll(list)
        notifyDataSetChanged()
    }
}
