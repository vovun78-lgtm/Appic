package com.example.appic.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.appic.R
import com.example.appic.utils.calendar.CalendarEntry

class CalendarRecordAdapter(
    private val items: MutableList<CalendarEntry>,
    private val listener: OnEntryClick
) : RecyclerView.Adapter<CalendarRecordAdapter.VH>() {

    interface OnEntryClick {
        fun onEntryClick(entry: CalendarEntry)
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val time: TextView = view.findViewById(R.id.tv_time)
        val title: TextView = view.findViewById(R.id.tv_title)
        val place: TextView = view.findViewById(R.id.tv_place)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_calendar_record, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val e = items[position]
        holder.title.text = e.title
        holder.place.text = e.place
        holder.time.text = e.timeText ?: ""
        holder.time.visibility = if (e.timeText.isNullOrEmpty()) View.GONE else View.VISIBLE
        holder.itemView.setOnClickListener { listener.onEntryClick(e) }
    }

    fun update(list: MutableList<CalendarEntry>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }
}