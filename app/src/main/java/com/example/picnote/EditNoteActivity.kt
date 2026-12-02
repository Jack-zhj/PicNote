package com.example.picnote

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.picnote.databinding.ActivityEditBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File

class EditNoteActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEditBinding
    private lateinit var database: NoteDatabase
    private lateinit var imageAdapter: ImageAdapter

    private var noteId: Long = 0L
    private var createdAt: Long = System.currentTimeMillis()
    private var originalImages: List<String> = emptyList()
    private val images = mutableListOf<String>()
    private val createdHere = mutableSetOf<String>()

    private var pendingCameraFile: File? = null

    private val requestCameraPermission: ActivityResultLauncher<String> =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                takePhoto()
            } else {
                Toast.makeText(this, R.string.permission_camera_denied, Toast.LENGTH_SHORT).show()
            }
        }

    private val takePictureLauncher: ActivityResultLauncher<android.net.Uri> =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            val file = pendingCameraFile
            pendingCameraFile = null
            if (success && file != null && file.exists()) {
                val name = ImageStorage.saveFile(this, file)
                file.delete()
                if (name != null) {
                    createdHere += name
                    images += name
                    imageAdapter.notifyItemInserted(images.size - 1)
                } else {
                    Toast.makeText(
                        this,
                        getString(R.string.save_failed, "图片处理失败"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

    private val pickImagesLauncher: ActivityResultLauncher<String> =
        registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            if (uris.isNotEmpty()) {
                var added = 0
                uris.forEach { uri ->
                    ImageStorage.saveUri(this, uri)?.let { name ->
                        createdHere += name
                        images += name
                        added++
                    }
                }
                if (added > 0) {
                    imageAdapter.notifyItemRangeInserted(images.size - added, added)
                }
                Toast.makeText(
                    this,
                    getString(R.string.image_added, added),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEditBinding.inflate(layoutInflater)
        setContentView(binding.root)

        database = NoteDatabase(this)
        noteId = intent.getLongExtra(MainActivity.EXTRA_NOTE_ID, 0L)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title =
            getString(if (noteId == 0L) R.string.new_note else R.string.edit_note)

        imageAdapter = ImageAdapter(
            images = images,
            onRemove = { position ->
                images.removeAt(position)
                imageAdapter.notifyItemRemoved(position)
            },
            onPreview = { name -> ImagePreviewDialog.show(this, name) }
        )
        binding.imageRecycler.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.imageRecycler.adapter = imageAdapter

        binding.galleryButton.setOnClickListener { pickImagesLauncher.launch("image/*") }
        binding.cameraButton.setOnClickListener {
            requestCameraPermission.launch(Manifest.permission.CAMERA)
        }

        if (noteId != 0L) loadNote(noteId)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_edit, menu)
        menu.findItem(R.id.action_delete)?.isVisible = noteId != 0L
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }
            R.id.action_save -> {
                saveNote()
                true
            }
            R.id.action_delete -> {
                confirmDelete()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun loadNote(id: Long) {
        val note = database.getById(id)
        if (note == null) {
            Toast.makeText(
                this,
                getString(R.string.save_failed, "便签不存在"),
                Toast.LENGTH_SHORT
            ).show()
            finish()
            return
        }
        binding.titleEdit.setText(note.title)
        binding.contentEdit.setText(note.content)
        createdAt = note.createdAt
        originalImages = note.images
        images.clear()
        images.addAll(note.images)
        imageAdapter.notifyDataSetChanged()
    }

    private fun takePhoto() {
        val file = ImageStorage.newCameraFile(this)
        pendingCameraFile = file
        takePictureLauncher.launch(ImageStorage.uriForFile(this, file))
    }

    private fun saveNote() {
        val title = binding.titleEdit.text?.toString()?.trim().orEmpty()
        val content = binding.contentEdit.text?.toString()?.trim().orEmpty()
        val note = Note(
            id = noteId,
            title = title,
            content = content,
            createdAt = createdAt,
            updatedAt = System.currentTimeMillis(),
            images = images.toList()
        )
        try {
            val savedId = database.save(note)
            noteId = savedId

            val obsolete = (originalImages + createdHere)
                .distinct()
                .filterNot { images.contains(it) }
            ImageStorage.deleteAll(this, obsolete)

            setResult(RESULT_OK)
            Toast.makeText(this, R.string.note_saved, Toast.LENGTH_SHORT).show()
            finish()
        } catch (e: Exception) {
            Toast.makeText(
                this,
                getString(R.string.save_failed, e.message.orEmpty()),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun confirmDelete() {
        MaterialAlertDialogBuilder(this)
            .setMessage(R.string.confirm_delete_note)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                val storedImages = database.delete(noteId)
                ImageStorage.deleteAll(this, storedImages + createdHere)
                setResult(RESULT_OK)
                Toast.makeText(this, R.string.note_deleted, Toast.LENGTH_SHORT).show()
                finish()
            }
            .show()
    }
}
