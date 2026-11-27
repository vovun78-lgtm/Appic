package com.example.appic.adapters

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.appic.R
import com.example.appic.utils.calendar.CalendarDay

class CalendarDayAdapter(
    private val items: MutableList<CalendarDay>,
    private val listener: OnDayClick
) : RecyclerView.Adapter<CalendarDayAdapter.VH>() {

    interface OnDayClick {
        fun onDayClick(day: CalendarDay)
    }

    var selectedKey: Int = 0

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val number: TextView = view.findViewById(R.id.tv_day_number)
        val dots: TextView = view.findViewById(R.id.tv_dots)
        val root: View = view
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_calendar_day, parent, false)
        val lp = RecyclerView.LayoutParams(
            RecyclerView.LayoutParams.MATCH_PARENT,
            RecyclerView.LayoutParams.WRAP_CONTENT
        )
        v.layoutParams = lp
        return VH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val day = items[position]
        val ctx = holder.itemView.context
        val primary = resolveColor(ctx, androidx.appcompat.R.attr.colorPrimary, Color.parseColor("#3F6FB5"))
        val onPrimary = resolveColor(ctx, com.google.android.material.R.attr.colorOnPrimary, Color.WHITE)
        val textPrimary = resolveColor(ctx, R.attr.textPrimaryColor, Color.parseColor("#1A1A1A"))
        val textSecondary = resolveColor(ctx, R.attr.textSecondaryColor, Color.parseColor("#888888"))

        holder.number.text = day.dayNumber.toString()

        val selected = day.dayKey == selectedKey
        val bg = GradientDrawable()
        bg.shape = GradientDrawable.OVAL
        when {
            selected -> {
                bg.setColor(primary)
                holder.number.setTextColor(onPrimary)
            }
            day.isToday -> {
                bg.setColor(Color.TRANSPARENT)
                bg.setStroke(
                    (2 * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(2),
                    primary
                )
                holder.number.setTextColor(primary)
            }
            else -> {
                bg.setColor(Color.TRANSPARENT)
                holder.number.setTextColor(if (day.inMonth) textPrimary else textSecondary)
            }
        }
        holder.number.background = bg

        holder.dots.text = when {
            day.count <= 0 -> ""
            day.count == 1 -> "●"
            day.count == 2 -> "●●"
            else -> "●●●"
        }
        holder.dots.setTextColor(if (day.inMonth) primary else textSecondary)

        holder.root.setOnClickListener { listener.onDayClick(day) }
    }

    fun update(list: MutableList<CalendarDay>, selected: Int) {
        items.clear()
        items.addAll(list)
        selectedKey = selected
        notifyDataSetChanged()
    }

    private fun resolveColor(ctx: android.content.Context, attr: Int, fallback: Int): Int {
        val tv = TypedValue()
        return if (ctx.theme.resolveAttribute(attr, tv, true)) {
            if (tv.resourceId != 0) {
                try { androidx.core.content.ContextCompat.getColor(ctx, tv.resourceId) }
                catch (e: Exception) { tv.data }
            } else tv.data
        } else fallback
    }
}