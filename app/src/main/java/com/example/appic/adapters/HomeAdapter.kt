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
import com.example.appic.database.models.MachineGroup
import com.example.appic.utils.ThemeHelper
import com.google.android.material.card.MaterialCardView
import java.util.Collections

class HomeAdapter(
    private val items: MutableList<Any?>,
    private val groupClick: OnGroupClick?,
    private val groupLongClick: OnGroupLongClick?,
    private val machineClick: OnMachineClick?,
    private val machineLongClick: OnMachineLongClick?,
    private val dragStartListener: OnStartDragListener?
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    class UngroupedHeader

    interface OnGroupClick {
        fun onGroupClick(group: MachineGroup?)
    }

    interface OnGroupLongClick {
        fun onGroupLongClick(group: MachineGroup?)
    }

    interface OnMachineClick {
        fun onMachineClick(machine: Machine?)
    }

    interface OnMachineLongClick {
        fun onMachineLongClick(machine: Machine?)
    }

    interface OnStartDragListener {
        fun onStartDrag(viewHolder: RecyclerView.ViewHolder?)
    }

    override fun getItemViewType(position: Int): Int {
        val obj = items[position]
        if (obj is MachineGroup) return TYPE_MACHINE_GROUP
        if (obj is UngroupedHeader) return TYPE_HEADER
        return TYPE_MACHINE
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_MACHINE_GROUP -> GroupViewHolder(inflater.inflate(R.layout.item_machine_group, parent, false))
            TYPE_HEADER -> DividerViewHolder(inflater.inflate(R.layout.item_section_divider, parent, false))
            else -> MachineViewHolder(inflater.inflate(R.layout.item_machine, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val obj = items[position]
        if (holder is GroupViewHolder && obj is MachineGroup) {
            holder.tvName.text = obj.name
            ThemeHelper.applyToTextViewPrimary(holder.tvName)
            if (holder.itemView is MaterialCardView) {
                ThemeHelper.applyToMaterialCardView(holder.itemView as MaterialCardView, true)
            }
            holder.cardContent?.let { ThemeHelper.applyCardPadding(it) }
            holder.itemView.setOnClickListener {
                groupClick?.onGroupClick(obj)
            }
            holder.itemView.setOnLongClickListener {
                groupLongClick?.onGroupLongClick(obj)
                true
            }
            holder.dragHandle?.setOnTouchListener { _, event ->
                if (event?.action == MotionEvent.ACTION_DOWN && dragStartListener != null) {
                    dragStartListener.onStartDrag(holder)
                }
                false
            }
        } else if (holder is MachineViewHolder && obj is Machine) {
            holder.tvName.text = obj.name
            ThemeHelper.applyToTextViewPrimary(holder.tvName)
            if (holder.itemView is MaterialCardView) {
                ThemeHelper.applyToMaterialCardView(holder.itemView as MaterialCardView, false)
            }
            holder.cardContent?.let { ThemeHelper.applyCardPadding(it) }
            holder.ivUnread?.visibility = if (obj.hasUnread()) View.VISIBLE else View.GONE
            holder.itemView.setOnClickListener {
                machineClick?.onMachineClick(obj)
            }
            holder.itemView.setOnLongClickListener {
                machineLongClick?.onMachineLongClick(obj)
                true
            }
            holder.dragHandle?.setOnTouchListener { _, event ->
                if (event?.action == MotionEvent.ACTION_DOWN && dragStartListener != null) {
                    dragStartListener.onStartDrag(holder)
                }
                false
            }
        }
    }

    override fun getItemCount(): Int = items.size

    fun onItemMove(fromPosition: Int, toPosition: Int) {
        if (fromPosition < toPosition) {
            for (i in fromPosition until toPosition) {
                Collections.swap(items, i, i + 1)
            }
        } else {
            for (i in fromPosition downTo toPosition + 1) {
                Collections.swap(items, i, i - 1)
            }
        }
        notifyItemMoved(fromPosition, toPosition)
    }

    class GroupViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var tvName: TextView
        var dragHandle: ImageView?
        var cardContent: LinearLayout? = null
        init {
            tvName = itemView.findViewById(R.id.tv_group_name)
            dragHandle = itemView.findViewById(R.id.iv_drag_handle)
            if (itemView is MaterialCardView) {
                val vg = itemView as ViewGroup
                if (vg.childCount > 0 && vg.getChildAt(0) is LinearLayout) {
                    cardContent = vg.getChildAt(0) as LinearLayout?
                }
            }
        }
    }

    class DividerViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)

    class MachineViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var tvName: TextView
        var dragHandle: ImageView?
        var ivUnread: ImageView?
        var cardContent: LinearLayout? = null
        init {
            tvName = itemView.findViewById(R.id.tv_machine_name)
            dragHandle = itemView.findViewById(R.id.iv_drag_handle)
            ivUnread = itemView.findViewById(R.id.iv_unread_indicator)
            if (itemView is MaterialCardView) {
                val vg = itemView as ViewGroup
                if (vg.childCount > 0 && vg.getChildAt(0) is LinearLayout) {
                    cardContent = vg.getChildAt(0) as LinearLayout?
                }
            }
        }
    }

    companion object {
        const val TYPE_MACHINE_GROUP = 0
        const val TYPE_HEADER = 1
        const val TYPE_MACHINE = 2
    }
}