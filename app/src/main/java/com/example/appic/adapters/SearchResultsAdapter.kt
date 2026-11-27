package com.example.appic.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.appic.R
import com.example.appic.utils.TermsHelper
import com.example.appic.utils.ThemeHelper
import com.google.android.material.card.MaterialCardView

class SearchResultsAdapter(
    private var results: MutableList<SearchResult>,
    private val listener: OnItemClickListener
) : RecyclerView.Adapter<SearchResultsAdapter.ViewHolder>() {

    class SearchResult(
        var type: Int,
        var machineId: Int,
        var groupId: Int,
        var fieldId: Int,
        var title: String?,
        var subtitle: String?
    )

    interface OnItemClickListener {
        fun onItemClick(result: SearchResult?)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_search_result, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val result = results[position]
        val ctx = holder.itemView.context
        val typeStr: String? = when (result.type) {
            TYPE_MACHINE -> TermsHelper.getMachineSingle(ctx)
            TYPE_GROUP -> "Группа"
            else -> TermsHelper.getFieldSingle(ctx)
        }
        holder.tvType.text = typeStr
        holder.tvTitle.text = result.title
        if (!result.subtitle.isNullOrEmpty()) {
            holder.tvSubtitle.visibility = View.VISIBLE
            holder.tvSubtitle.text = result.subtitle
        } else {
            holder.tvSubtitle.visibility = View.GONE
        }
        holder.itemView.setOnClickListener {
            listener.onItemClick(result)
        }
        if (holder.itemView is MaterialCardView) {
            ThemeHelper.applyToMaterialCardView(holder.itemView as MaterialCardView, false)
        }
        holder.cardContent?.let { ThemeHelper.applyCardPadding(it) }
    }

    override fun getItemCount(): Int = results.size

    fun updateResults(newResults: MutableList<SearchResult>) {
        this.results = newResults
        notifyDataSetChanged()
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var tvType: TextView
        var tvTitle: TextView
        var tvSubtitle: TextView
        var cardContent: LinearLayout? = null
        init {
            tvType = itemView.findViewById(R.id.tv_type)
            tvTitle = itemView.findViewById(R.id.tv_title)
            tvSubtitle = itemView.findViewById(R.id.tv_subtitle)
            if (itemView is MaterialCardView && itemView is ViewGroup) {
                val group = itemView as ViewGroup
                if (group.childCount > 0 && group.getChildAt(0) is LinearLayout) {
                    cardContent = group.getChildAt(0) as LinearLayout?
                }
            }
        }
    }

    companion object {
        const val TYPE_MACHINE = 1
        const val TYPE_GROUP = 2
        const val TYPE_FIELD = 3
    }
}