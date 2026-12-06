package com.example.picnote

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NoteAdapter(
    private val notes: MutableList<Note>,
    private val context: Context,
    private val onClick: (Note) -> Unit,
    private val onLongClick: (Note) -> Boolean
) : RecyclerView.Adapter<NoteAdapter.NoteViewHolder>() {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    private var detailMode = false
    private var useDeletedDate = false

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NoteViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_note, parent, false)
        return NoteViewHolder(view)
    }

    override fun onBindViewHolder(holder: NoteViewHolder, position: Int) {
        val note = notes[position]

        holder.title.text = note.title.ifBlank { "（无标题）" }
        holder.title.maxLines = if (detailMode) 2 else 1

        if (detailMode && note.content.isNotBlank()) {
            holder.content.text = note.content
            holder.content.visibility = View.VISIBLE
        } else {
            holder.content.visibility = View.GONE
        }

        holder.date.text = if (useDeletedDate && note.deletedAt > 0) {
            context.getString(
                R.string.deleted_at,
                dateFormat.format(Date(note.deletedAt))
            )
        } else {
            dateFormat.format(Date(note.updatedAt))
        }

        if (note.images.isEmpty()) {
            holder.thumb.visibility = View.GONE
            holder.thumb.setImageBitmap(null)
        } else {
            holder.thumb.visibility = View.VISIBLE
            holder.thumb.setImageBitmap(ImageStorage.loadBitmap(context, note.images.first(), 160))
        }

        holder.itemView.setOnClickListener { onClick(note) }
        holder.itemView.setOnLongClickListener { onLongClick(note) }
    }

    override fun getItemCount(): Int = notes.size

    fun setDetailMode(enabled: Boolean) {
        if (detailMode != enabled) {
            detailMode = enabled
            notifyDataSetChanged()
        }
    }

    fun setUseDeletedDate(enabled: Boolean) {
        if (useDeletedDate != enabled) {
            useDeletedDate = enabled
            notifyDataSetChanged()
        }
    }

    fun submitList(newNotes: List<Note>) {
        notes.clear()
        notes.addAll(newNotes)
        notifyDataSetChanged()
    }

    inner class NoteViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val title: TextView = itemView.findViewById(R.id.noteTitle)
        val content: TextView = itemView.findViewById(R.id.noteContent)
        val date: TextView = itemView.findViewById(R.id.noteDate)
        val thumb: ImageView = itemView.findViewById(R.id.noteThumb)
    }
}
