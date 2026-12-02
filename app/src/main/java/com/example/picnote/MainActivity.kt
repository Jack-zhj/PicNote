package com.example.picnote

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.picnote.databinding.ActivityMainBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var database: NoteDatabase
    private lateinit var adapter: NoteAdapter
    private val notes = mutableListOf<Note>()

    private var sortByTitle = false
    private var detailMode = false
    private var onlyWithImages = false

    private val editLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) loadNotes()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.title = getString(R.string.my_notes)

        database = NoteDatabase(this)
        adapter = NoteAdapter(
            notes = notes,
            context = this,
            onClick = { note -> openEditor(note.id) },
            onLongClick = { note ->
                confirmDelete(note)
                true
            }
        )

        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = adapter
        binding.fab.setOnClickListener { openEditor(0L) }
        binding.searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                loadNotes(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        loadNotes()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                showFilterPopup()
                true
            }
            R.id.action_search -> {
                toggleSearch()
                true
            }
            R.id.action_sort -> {
                showSortPopup()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun toggleSearch() {
        if (binding.searchLayout.visibility == View.VISIBLE) {
            binding.searchInput.setText("")
            binding.searchLayout.visibility = View.GONE
            loadNotes()
        } else {
            binding.searchLayout.visibility = View.VISIBLE
            binding.searchInput.requestFocus()
        }
    }

    private fun showFilterPopup() {
        val anchor = binding.toolbar.findViewById<View>(android.R.id.home)
            ?: binding.toolbar.getChildAt(0)
            ?: binding.toolbar
        val popup = PopupMenu(this, anchor)
        popup.menuInflater.inflate(R.menu.menu_filter, popup.menu)
        popup.menu.findItem(R.id.filter_all).isChecked = !onlyWithImages
        popup.menu.findItem(R.id.filter_with_images).isChecked = onlyWithImages
        popup.setOnMenuItemClickListener { item ->
            onlyWithImages = item.itemId == R.id.filter_with_images
            loadNotes()
            true
        }
        popup.show()
    }

    private fun showSortPopup() {
        val anchor = binding.toolbar.findViewById<View>(R.id.action_sort) ?: binding.toolbar
        val popup = PopupMenu(this, anchor)
        popup.menuInflater.inflate(R.menu.menu_sort, popup.menu)
        popup.menu.findItem(R.id.sort_view_list).isChecked = !detailMode
        popup.menu.findItem(R.id.sort_view_detail).isChecked = detailMode
        popup.menu.findItem(R.id.sort_by_time).isChecked = !sortByTitle
        popup.menu.findItem(R.id.sort_by_name).isChecked = sortByTitle
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.sort_view_list -> {
                    detailMode = false
                    adapter.setDetailMode(false)
                }
                R.id.sort_view_detail -> {
                    detailMode = true
                    adapter.setDetailMode(true)
                }
                R.id.sort_by_time -> {
                    sortByTitle = false
                    loadNotes()
                }
                R.id.sort_by_name -> {
                    sortByTitle = true
                    loadNotes()
                }
            }
            true
        }
        popup.show()
    }

    private fun openEditor(noteId: Long) {
        val intent = Intent(this, EditNoteActivity::class.java)
            .putExtra(EXTRA_NOTE_ID, noteId)
        editLauncher.launch(intent)
    }

    private fun loadNotes(keyword: String = binding.searchInput.text?.toString().orEmpty()) {
        var list = database.getAll(keyword)
        if (sortByTitle) {
            list = list.sortedBy { it.title.ifBlank { "（无标题）" } }
        }
        if (onlyWithImages) {
            list = list.filter { it.images.isNotEmpty() }
        }
        adapter.submitList(list)
        binding.sectionLabel.text =
            getString(if (onlyWithImages) R.string.filter_with_images else R.string.recent)
        binding.emptyView.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun confirmDelete(note: Note) {
        MaterialAlertDialogBuilder(this)
            .setMessage(R.string.confirm_delete_note)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                val imageNames = database.delete(note.id)
                ImageStorage.deleteAll(this, imageNames)
                loadNotes()
                Toast.makeText(this, R.string.note_deleted, Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    companion object {
        const val EXTRA_NOTE_ID = "extra_note_id"
    }
}
