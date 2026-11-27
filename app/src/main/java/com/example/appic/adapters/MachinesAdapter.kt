package com.example.appic.adapters

import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.appic.R
import com.example.appic.database.models.Machine
import com.example.appic.utils.ThemeHelper
import com.google.android.material.card.MaterialCardView
import java.util.Collections

class MachinesAdapter(
    private val machines: MutableList<Machine>,
    private val clickListener: OnItemClickListener,
    private val longClickListener: OnItemLongClickListener?,
    private val dragStartListener: OnStartDragListener?
) : RecyclerView.Adapter<MachinesAdapter.ViewHolder>() {

    interface OnItemClickListener {
        fun onItemClick(machine: Machine?)
    }

    interface OnItemLongClickListener {
        fun onItemLongClick(machine: Machine?, position: Int)
    }

    interface OnStartDragListener {
        fun onStartDrag(viewHolder: ViewHolder?)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_machine, parent, false)
        val holder = ViewHolder(v)
        holder.tvName?.setTag("primary")
        return holder
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val machine = machines[position]
        holder.tvName?.text = machine.name
        ThemeHelper.applyToTextViewPrimary(holder.tvName)
        if (holder.itemView is MaterialCardView) {
            ThemeHelper.applyToMaterialCardView(holder.itemView as MaterialCardView, false)
        }
        holder.cardContent?.let { ThemeHelper.applyCardPadding(it) }
        holder.ivUnread?.visibility = if (machine.hasUnread()) View.VISIBLE else View.GONE
        holder.itemView.setOnClickListener {
            clickListener.onItemClick(machine)
        }
        holder.itemView.setOnLongClickListener {
            if (longClickListener != null) {
                longClickListener.onItemLongClick(machine, position)
                true
            } else {
                false
            }
        }
        holder.dragHandle.setOnTouchListener { _, event ->
            if (event?.action == MotionEvent.ACTION_DOWN && dragStartListener != null) {
                dragStartListener.onStartDrag(holder)
            }
            false
        }
    }

    override fun getItemCount(): Int = machines.size

    fun onItemMove(fromPosition: Int, toPosition: Int) {
        if (fromPosition < toPosition) {
            for (i in fromPosition until toPosition) {
                Collections.swap(machines, i, i + 1)
            }
        } else {
            for (i in fromPosition downTo toPosition + 1) {
                Collections.swap(machines, i, i - 1)
            }
        }
        notifyItemMoved(fromPosition, toPosition)
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var tvName: TextView?
        var dragHandle: ImageView
        var ivUnread: ImageView?
        var cardContent: LinearLayout? = null
        init {
            tvName = itemView.findViewById(R.id.tv_machine_name)
            dragHandle = itemView.findViewById(R.id.iv_drag_handle)
            ivUnread = itemView.findViewById(R.id.iv_unread_indicator)
            if (itemView is MaterialCardView) {
                val group = itemView as ViewGroup
                if (group.childCount > 0 && group.getChildAt(0) is LinearLayout) {
                    cardContent = group.getChildAt(0) as LinearLayout?
                }
            }
        }
    }
}