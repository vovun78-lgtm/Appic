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
import com.example.appic.database.models.Field
import com.example.appic.database.models.FieldTemplate
import com.example.appic.database.models.Group
import com.example.appic.utils.ThemeHelper
import com.google.android.material.card.MaterialCardView
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.Collections

class MachineDetailsAdapter(
    private var items: MutableList<Any?>,
    private var templates: MutableList<FieldTemplate>,
    private val groupClickListener: OnGroupClickListener,
    private val fieldClickListener: OnFieldClickListener,
    private val fieldLongClickListener: OnFieldLongClickListener,
    private val dragStartListener: OnStartDragListener?
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    class SectionDivider

    interface OnGroupClickListener {
        fun onGroupClick(group: Group?)
        fun onGroupLongClick(group: Group?)
    }

    interface OnFieldClickListener {
        fun onFieldClick(field: Field?)
    }

    interface OnFieldLongClickListener {
        fun onFieldLongClick(field: Field?): Boolean
    }

    interface OnStartDragListener {
        fun onStartDrag(viewHolder: RecyclerView.ViewHolder?)
    }

    override fun getItemViewType(position: Int): Int {
        val obj = items[position]
        if (obj is Group) return TYPE_GROUP
        if (obj is SectionDivider) return TYPE_DIVIDER
        return TYPE_FIELD
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_GROUP -> {
                val v = inflater.inflate(R.layout.item_group, parent, false)
                val holder = GroupViewHolder(v)
                holder.tvGroupName?.setTag("primary")
                holder
            }
            TYPE_DIVIDER -> DividerViewHolder(inflater.inflate(R.layout.item_section_divider, parent, false))
            else -> {
                val v = inflater.inflate(R.layout.item_field, parent, false)
                val holder = FieldViewHolder(v)
                holder.tvTitle?.setTag("primary")
                holder.tvText?.setTag("secondary")
                holder
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is GroupViewHolder) {
            val group = items[position] as Group
            holder.tvGroupName?.text = group.name
            ThemeHelper.applyToTextViewPrimary(holder.tvGroupName)
            if (holder.itemView is MaterialCardView) {
                ThemeHelper.applyToMaterialCardView(holder.itemView as MaterialCardView, true)
            }
            holder.cardContent?.let { ThemeHelper.applyCardPadding(it) }
            holder.ivUnread?.visibility = if (group.hasUnread()) View.VISIBLE else View.GONE
            holder.itemView.setOnClickListener {
                groupClickListener.onGroupClick(group)
            }
            holder.itemView.setOnLongClickListener {
                groupClickListener.onGroupLongClick(group)
                true
            }
            holder.dragHandle?.setOnTouchListener { _, event ->
                if (event?.action == MotionEvent.ACTION_DOWN && dragStartListener != null) {
                    dragStartListener.onStartDrag(holder)
                }
                false
            }
        } else if (holder is FieldViewHolder) {
            val field = items[position] as Field
            holder.tvTitle?.text = field.title
            holder.tvText?.text = field.text
            val preview = formatCustomValues(field.customValues)
            if (!preview.isNullOrEmpty()) {
                holder.tvCustomPreview?.visibility = View.VISIBLE
                holder.tvCustomPreview?.text = preview
            } else {
                holder.tvCustomPreview?.visibility = View.GONE
            }
            ThemeHelper.applyToTextViewPrimary(holder.tvTitle)
            ThemeHelper.applyToTextViewSecondary(holder.tvText)
            if (holder.itemView is MaterialCardView) {
                ThemeHelper.applyToMaterialCardView(holder.itemView as MaterialCardView, false)
            }
            holder.cardContent?.let { ThemeHelper.applyCardPadding(it) }
            holder.ivUnread?.visibility = if (field.isRead) View.GONE else View.VISIBLE
            holder.itemView.setOnClickListener {
                fieldClickListener.onFieldClick(field)
            }
            holder.itemView.setOnLongClickListener {
                fieldLongClickListener.onFieldLongClick(field)
            }
            holder.dragHandle.setOnTouchListener { _, event ->
                if (event?.action == MotionEvent.ACTION_DOWN && dragStartListener != null) {
                    dragStartListener.onStartDrag(holder)
                }
                false
            }
        }
    }

    private fun formatCustomValues(json: String?): String? {
        if (json.isNullOrEmpty() || json == "{}") return null
        return try {
            val mapType = object : TypeToken<MutableMap<String?, String?>?>() {}.type
            val values = Gson().fromJson<MutableMap<String?, String?>?>(json, mapType)
            if (values.isNullOrEmpty()) return null
            val sb = StringBuilder()
            var count = 0
            for (template in templates) {
                val key = template.id.toString()
                val value = values[key]
                if (value.isNullOrEmpty() || value == "false") continue
                if (count > 0) sb.append(" · ")
                var displayValue: String? = value
                when (template.type) {
                    "RATING" -> {
                        try {
                            val rating = value.toFloat()
                            val stars = StringBuilder()
                            for (i in 1..5) {
                                stars.append(if (i <= rating) "★" else "☆")
                            }
                            displayValue = stars.toString()
                        } catch (ignored: Exception) {}
                    }
                    "PROGRESS" -> {
                        try {
                            val progress = value.toFloat().toInt()
                            displayValue = "$progress%"
                        } catch (ignored: Exception) {}
                    }
                }
                sb.append(template.name).append(": ").append(displayValue)
                count++
                if (count >= 2) break
            }
            if (sb.isNotEmpty()) sb.toString() else null
        } catch (e: Exception) {
            null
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

    fun updateItems(newItems: MutableList<Any?>) {
        this.items = newItems
        notifyDataSetChanged()
    }

    fun updateTemplates(newTemplates: MutableList<FieldTemplate>) {
        this.templates = newTemplates
        notifyDataSetChanged()
    }

    class GroupViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var tvGroupName: TextView?
        var ivUnread: ImageView?
        var dragHandle: ImageView?
        var cardContent: LinearLayout? = null
        init {
            tvGroupName = itemView.findViewById(R.id.tv_group_name)
            ivUnread = itemView.findViewById(R.id.iv_unread_indicator)
            dragHandle = itemView.findViewById(R.id.iv_drag_handle)
            if (itemView is MaterialCardView) {
                val group = itemView as ViewGroup
                if (group.childCount > 0 && group.getChildAt(0) is LinearLayout) {
                    cardContent = group.getChildAt(0) as LinearLayout?
                }
            }
        }
    }

    class FieldViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var tvTitle: TextView?
        var tvText: TextView?
        var tvCustomPreview: TextView?
        var dragHandle: ImageView
        var ivUnread: ImageView?
        var cardContent: LinearLayout? = null
        init {
            tvTitle = itemView.findViewById(R.id.tv_field_title)
            tvText = itemView.findViewById(R.id.tv_field_text)
            tvCustomPreview = itemView.findViewById(R.id.tv_custom_preview)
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

    class DividerViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)

    companion object {
        const val TYPE_GROUP = 0
        const val TYPE_FIELD = 1
        const val TYPE_DIVIDER = 2
    }
}