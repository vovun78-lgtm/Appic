package com.example.appic.adapters

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import com.example.appic.R
import com.example.appic.database.models.Media
import java.io.File

class FieldMediaAdapter(
    private var mediaList: MutableList<Media>,
    private val listener: OnMediaClickListener?
) : RecyclerView.Adapter<FieldMediaAdapter.ViewHolder>() {

    interface OnMediaClickListener {
        fun onMediaClick(media: Media?, position: Int)
        fun onDeleteClick(media: Media?, position: Int)
    }

    private fun getPreviewSizeDp(ctx: Context): Int {
        return try {
            val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)
            val raw: String = prefs.getString(KEY_PREVIEW_SIZE, DEFAULT_SIZE_DP.toString()) ?: return DEFAULT_SIZE_DP
            raw.toInt()
        } catch (e: Exception) {
            DEFAULT_SIZE_DP
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_media_grid, parent, false)
        val sizeDp = getPreviewSizeDp(parent.context)
        val density = parent.context.resources.displayMetrics.density
        val size = (density * sizeDp).toInt()
        val margin = (density * 4).toInt()
        val lp = FrameLayout.LayoutParams(size, size)
        lp.setMargins(margin, margin, margin, margin)
        view.layoutParams = lp
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val media = mediaList[position]
        val isVideo = media.type == "video"
        val file = File(media.path ?: "")
        holder.videoIcon.visibility = if (isVideo) View.VISIBLE else View.GONE
        if (file.exists()) {
            val glideRequest = Glide.with(holder.imageView.context)
            if (isVideo) {
                glideRequest.asBitmap()
                    .load(file)
                    .apply(
                        RequestOptions()
                            .centerCrop()
                            .placeholder(android.R.drawable.ic_menu_camera)
                            .error(android.R.drawable.ic_media_play)
                    )
                    .into(holder.imageView)
            } else {
                glideRequest
                    .load(file)
                    .apply(
                        RequestOptions()
                            .centerCrop()
                            .placeholder(R.drawable.ic_launcher)
                            .error(android.R.drawable.ic_menu_report_image)
                    )
                    .into(holder.imageView)
            }
        } else {
            holder.imageView.setImageResource(android.R.drawable.ic_menu_report_image)
            holder.videoIcon.visibility = View.GONE
        }
        holder.imageView.setOnClickListener {
            listener?.onMediaClick(media, position)
        }
        holder.deleteButton.setOnClickListener {
            listener?.onDeleteClick(media, position)
        }
        holder.dragHandle.visibility = View.GONE
    }

    override fun onViewRecycled(holder: ViewHolder) {
        super.onViewRecycled(holder)
        Glide.with(holder.imageView.context).clear(holder.imageView)
    }

    override fun getItemCount(): Int = mediaList.size

    fun updateData(newList: MutableList<Media>) {
        this.mediaList = newList
        notifyDataSetChanged()
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var imageView: ImageView
        var deleteButton: ImageView
        var videoIcon: ImageView
        var dragHandle: ImageView
        init {
            imageView = itemView.findViewById(R.id.iv_thumbnail)
            deleteButton = itemView.findViewById(R.id.iv_delete)
            videoIcon = itemView.findViewById(R.id.iv_video_icon)
            dragHandle = itemView.findViewById(R.id.iv_drag_handle)
        }
    }

    companion object {
        private const val KEY_PREVIEW_SIZE = "media_preview_size"
        private const val DEFAULT_SIZE_DP = 100
    }
}