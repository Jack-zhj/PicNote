package com.example.picnote

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView

class ImageAdapter(
    private val images: MutableList<String>,
    private val onRemove: (Int) -> Unit,
    private val onPreview: (String) -> Unit,
    private val showRemove: Boolean = true
) : RecyclerView.Adapter<ImageAdapter.ImageViewHolder>() {

    private var appContext: Context? = null

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ImageViewHolder {
        appContext = parent.context.applicationContext
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_image, parent, false)
        return ImageViewHolder(view)
    }

    override fun onBindViewHolder(holder: ImageViewHolder, position: Int) {
        val name = images[position]
        val context = appContext ?: holder.itemView.context
        holder.imageView.setImageBitmap(ImageStorage.loadBitmap(context, name, 400))
        holder.deleteButton.visibility = if (showRemove) View.VISIBLE else View.GONE
        holder.itemView.setOnClickListener { onPreview(name) }
        holder.deleteButton.setOnClickListener { onRemove(position) }
    }

    override fun getItemCount(): Int = images.size

    fun submitList(newImages: List<String>) {
        images.clear()
        images.addAll(newImages)
        notifyDataSetChanged()
    }

    inner class ImageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val imageView: ImageView = itemView.findViewById(R.id.imageView)
        val deleteButton: View = itemView.findViewById(R.id.deleteButton)
    }
}
