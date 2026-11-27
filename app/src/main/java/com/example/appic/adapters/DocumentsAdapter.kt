package com.example.appic.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.appic.R
import com.example.appic.database.models.Media
import java.io.File
import java.util.Locale

class DocumentsAdapter(
    private var documents: MutableList<Media>,
    private val listener: OnDocumentClickListener?
) : RecyclerView.Adapter<DocumentsAdapter.ViewHolder>() {

    interface OnDocumentClickListener {
        fun onDocumentClick(document: Media?)
        fun onDeleteClick(document: Media?)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_document_row, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val document = documents[position]
        val file = File(document.path ?: "")
        holder.tvName.text = file.name
        holder.ivIcon.setImageResource(getDocumentIcon(file))
        holder.itemView.setOnClickListener {
            listener?.onDocumentClick(document)
        }
        holder.btnDelete.setOnClickListener {
            listener?.onDeleteClick(document)
        }
    }

    override fun getItemCount(): Int = documents.size

    fun updateData(newDocuments: MutableList<Media>) {
        this.documents = newDocuments
        notifyDataSetChanged()
    }

    private fun getDocumentIcon(file: File?): Int {
        if (file == null) return R.drawable.ic_generic_file
        val name = file.name.lowercase(Locale.getDefault())
        if (name.endsWith(".pdf")) return R.drawable.ic_pdf
        if (name.endsWith(".doc") || name.endsWith(".docx")) return R.drawable.ic_word
        if (name.endsWith(".txt")) return R.drawable.ic_txt
        return R.drawable.ic_generic_file
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var tvName: TextView
        var ivIcon: ImageView
        var btnDelete: ImageView
        init {
            tvName = itemView.findViewById(R.id.document_name)
            ivIcon = itemView.findViewById(R.id.document_icon)
            btnDelete = itemView.findViewById(R.id.delete_button)
        }
    }
}