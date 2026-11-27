package com.example.appic.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.appic.R
import com.example.appic.database.models.ReportDefinition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MyReportsAdapter(
    private val items: MutableList<ReportDefinition>,
    private val click: OnReportClick?,
    private val longClick: OnReportLongClick?
) : RecyclerView.Adapter<MyReportsAdapter.VH>() {

    interface OnReportClick {
        fun onClick(def: ReportDefinition?)
    }

    interface OnReportLongClick {
        fun onLongClick(def: ReportDefinition?)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_my_report, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(h: VH, position: Int) {
        val d = items[position]
        h.tvName.text = d.name
        val sdf = SimpleDateFormat("dd.MM.yy", Locale.getDefault())
        h.tvMeta.text = "Сохранён " + sdf.format(Date(d.updatedAt))
        h.itemView.setOnClickListener {
            click?.onClick(d)
        }
        h.itemView.setOnLongClickListener {
            longClick?.onLongClick(d)
            true
        }
    }

    override fun getItemCount(): Int = items.size

    class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var tvName: TextView
        var tvMeta: TextView
        init {
            tvName = itemView.findViewById(R.id.tv_my_report_name)
            tvMeta = itemView.findViewById(R.id.tv_my_report_meta)
        }
    }
}