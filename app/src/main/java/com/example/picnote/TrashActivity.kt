package com.example.picnote

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.picnote.databinding.ActivityTrashBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class TrashActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTrashBinding
    private lateinit var database: NoteDatabase
    private lateinit var adapter: NoteAdapter
    private val notes = mutableListOf<Note>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTrashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = getString(R.string.trash)

        binding.sectionLabel.text =
            getString(R.string.trash_hint, NoteDatabase.TRASH_RETENTION_DAYS)

        database = NoteDatabase(this)
        adapter = NoteAdapter(
            notes = notes,
            context = this,
            onClick = { note -> confirmRestore(note) },
            onLongClick = { note ->
                confirmPermanentDelete(note)
                true
            }
        )
        adapter.setUseDeletedDate(true)
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        purgeExpired()
        loadNotes()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_trash, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }
            R.id.action_empty_trash -> {
                confirmEmptyTrash()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun purgeExpired() {
        val images = database.purgeExpired(NoteDatabase.trashRetentionMillis())
        ImageStorage.deleteAll(this, images)
    }

    private fun loadNotes() {
        val list = database.getTrash()
        adapter.submitList(list)
        binding.emptyView.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun confirmRestore(note: Note) {
        MaterialAlertDialogBuilder(this)
            .setMessage(R.string.confirm_restore)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.restore) { _, _ ->
                database.restore(note.id)
                setResult(RESULT_OK)
                loadNotes()
                Toast.makeText(this, R.string.note_restored, Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun confirmPermanentDelete(note: Note) {
        MaterialAlertDialogBuilder(this)
            .setMessage(R.string.confirm_permanent_delete)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                val images = database.deletePermanently(note.id)
                ImageStorage.deleteAll(this, images)
                setResult(RESULT_OK)
                loadNotes()
                Toast.makeText(this, R.string.note_permanently_deleted, Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun confirmEmptyTrash() {
        MaterialAlertDialogBuilder(this)
            .setMessage(R.string.confirm_empty_trash)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.empty_trash) { _, _ ->
                val images = database.emptyTrash()
                ImageStorage.deleteAll(this, images)
                setResult(RESULT_OK)
                loadNotes()
                Toast.makeText(this, R.string.trash_cleared, Toast.LENGTH_SHORT).show()
            }
            .show()
    }
}
