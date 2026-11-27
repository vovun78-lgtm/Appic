package com.example.appic.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.appic.R
import com.example.appic.utils.statistics.BuiltInReports.BuiltIn

class StatisticsCardAdapter(
    private val items: MutableList<BuiltIn>,
    private val listener: OnCardClick?
) : RecyclerView.Adapter<StatisticsCardAdapter.VH>() {

    interface OnCardClick {
        fun onClick(builtIn: BuiltIn?)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_statistics_card, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(h: VH, position: Int) {
        val b = items[position]
        h.tvTitle.text = b.title
        h.tvDesc.text = b.description
        h.itemView.setOnClickListener {
            listener?.onClick(b)
        }
    }

    override fun getItemCount(): Int = items.size

    class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var tvTitle: TextView
        var tvDesc: TextView
        init {
            tvTitle = itemView.findViewById(R.id.tv_card_title)
            tvDesc = itemView.findViewById(R.id.tv_card_desc)
        }
    }
}