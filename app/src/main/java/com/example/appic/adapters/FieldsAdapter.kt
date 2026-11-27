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
import com.example.appic.utils.CustomValuesFormatter
import com.example.appic.utils.ThemeHelper
import com.google.android.material.card.MaterialCardView
import java.util.Collections

class FieldsAdapter(
    private val fields: MutableList<Field>,
    private var templates: MutableList<FieldTemplate>?,
    private val clickListener: OnItemClickListener,
    private val longClickListener: OnItemLongClickListener,
    private val dragStartListener: OnStartDragListener?
) : RecyclerView.Adapter<FieldsAdapter.ViewHolder>() {

    interface OnItemClickListener {
        fun onItemClick(field: Field?)
    }

    interface OnItemLongClickListener {
        fun onItemLongClick(field: Field?): Boolean
    }

    interface OnStartDragListener {
        fun onStartDrag(viewHolder: ViewHolder?)
    }

    fun updateTemplates(newTemplates: MutableList<FieldTemplate>?) {
        this.templates = newTemplates
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_field, parent, false)
        val holder = ViewHolder(v)
        holder.tvTitle?.setTag("primary")
        holder.tvText?.setTag("secondary")
        return holder
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val field = fields[position]
        holder.tvTitle?.text = field.title
        holder.tvText?.text = field.text
        val preview = CustomValuesFormatter.format(field.customValues, templates)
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
            clickListener.onItemClick(field)
        }
        holder.itemView.setOnLongClickListener {
            longClickListener.onItemLongClick(field)
        }
        holder.dragHandle.setOnTouchListener { _, event ->
            if (event?.action == MotionEvent.ACTION_DOWN && dragStartListener != null) {
                dragStartListener.onStartDrag(holder)
            }
            false
        }
    }

    override fun getItemCount(): Int = fields.size

    fun onItemMove(fromPosition: Int, toPosition: Int) {
        if (fromPosition < toPosition) {
            for (i in fromPosition until toPosition) {
                Collections.swap(fields, i, i + 1)
            }
        } else {
            for (i in fromPosition downTo toPosition + 1) {
                Collections.swap(fields, i, i - 1)
            }
        }
        notifyItemMoved(fromPosition, toPosition)
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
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
}