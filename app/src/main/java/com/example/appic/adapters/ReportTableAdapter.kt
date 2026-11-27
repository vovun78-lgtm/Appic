package com.example.appic.adapters

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.appic.utils.statistics.StatisticsResult
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max

class ReportTableAdapter : RecyclerView.Adapter<ReportTableAdapter.VH>() {

    private var result: StatisticsResult? = null
    val header: MutableList<String?> = ArrayList()

    fun setResult(r: StatisticsResult?) {
        this.result = r
        header.clear()
        if (r != null && r.columnLabels != null) header.addAll(r.columnLabels)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val row = LinearLayout(parent.context)
        row.orientation = LinearLayout.HORIZONTAL
        row.layoutParams = RecyclerView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        return VH(row)
    }

    override fun onBindViewHolder(h: VH, position: Int) {
        val row = h.itemView as LinearLayout
        row.removeAllViews()

        val r = result ?: return
        val rows = r.rows ?: return

        if (position >= rows.size) return

        val data = StatisticsRowData(r, position)
        val columns = max(1, r.columnLabels.size)
        val dp = (row.resources.displayMetrics.density * 8).toInt()
        val dpEnd = (row.resources.displayMetrics.density * 4).toInt()

        for (col in 0 until columns) {
            val tv = TextView(row.context)
            val lp = if (col == 0) {
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.5f)
            } else {
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            lp.setMargins(dpEnd, dp, dpEnd, dp)
            tv.layoutParams = lp
            tv.gravity = if (col == 0) Gravity.START else Gravity.END
            tv.maxLines = 3
            tv.textSize = 13f

            if (col == 0) {
                tv.text = data.label
            } else {
                val idx = col - 1
                val v = if (idx < data.values.size) data.values[idx] ?: 0.0 else 0.0
                tv.text = formatNumber(v)
            }
            row.addView(tv)
        }
    }

    override fun getItemCount(): Int {
        val r = result ?: return 0
        return r.rows?.size ?: 0
    }

    private fun formatNumber(v: Double): String {
        if (v == floor(v) && !v.isInfinite()) {
            return v.toLong().toString()
        }
        return String.format(Locale.getDefault(), "%.1f", v)
    }

    class VH(itemView: View) : RecyclerView.ViewHolder(itemView)

    // ✅ ИСПРАВЛЕНИЕ: убран return из init блока, заменён на if/else
    private class StatisticsRowData(r: StatisticsResult, position: Int) {
        val label: String?
        val values: MutableList<Double?>

        init {
            val rows = r.rows
            if (position < 0 || rows == null || position >= rows.size) {
                label = ""
                values = ArrayList()
            } else {
                label = rows[position]?.label
                values = rows[position]?.metrics ?: ArrayList()
            }
        }
    }
}