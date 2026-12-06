package com.example.picnote

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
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

    private val handler = Handler(Looper.getMainLooper())
    private val draftSaveRunnable = Runnable { saveDraft() }
    private var skipDraftSave = false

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
                    scheduleDraftSave()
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
                    scheduleDraftSave()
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
        val loadDraft = intent.getBooleanExtra(MainActivity.EXTRA_LOAD_DRAFT, false)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title =
            getString(if (noteId == 0L) R.string.new_note else R.string.edit_note)

        imageAdapter = ImageAdapter(
            images = images,
            onRemove = { position ->
                val name = images[position]
                images.removeAt(position)
                if (createdHere.remove(name)) ImageStorage.delete(this, name)
                imageAdapter.notifyItemRemoved(position)
                scheduleDraftSave()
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

        if (loadDraft) {
            applyDraft()
        } else if (noteId != 0L) {
            loadNote(noteId)
        }
        setupDraftWatcher()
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

    override fun onPause() {
        handler.removeCallbacks(draftSaveRunnable)
        if (!skipDraftSave) saveDraft()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(draftSaveRunnable)
        super.onDestroy()
    }

    private fun setupDraftWatcher() {
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                scheduleDraftSave()
            }
            override fun afterTextChanged(s: Editable?) {}
        }
        binding.titleEdit.addTextChangedListener(watcher)
        binding.contentEdit.addTextChangedListener(watcher)
    }

    private fun scheduleDraftSave() {
        handler.removeCallbacks(draftSaveRunnable)
        handler.postDelayed(draftSaveRunnable, 800)
    }

    private fun saveDraft() {
        if (skipDraftSave) return
        try {
            val title = binding.titleEdit.text?.toString().orEmpty()
            val content = binding.contentEdit.text?.toString().orEmpty()
            if (title.isBlank() && content.isBlank() && images.isEmpty()) {
                database.clearDraft()
                return
            }
            database.saveDraft(
                Draft(
                    noteId = noteId,
                    title = title,
                    content = content,
                    images = images.toList(),
                    ownedImages = createdHere.toList(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        } catch (e: Exception) {
            // 草稿保存失败不应中断编辑。
        }
    }

    private fun applyDraft() {
        val draft = database.getDraft() ?: return
        binding.titleEdit.setText(draft.title)
        binding.contentEdit.setText(draft.content)

        // 从草稿恢复时复制图片，避免草稿图片与原便签共用同一个文件。
        val restored = mutableListOf<String>()
        draft.images.forEach { name ->
            ImageStorage.duplicate(this, name)?.let { restored += it }
        }
        // 只有全部图片都复制成功时才清理草稿原有图片，避免复制失败导致丢图。
        if (restored.size == draft.images.size) {
            ImageStorage.deleteAll(this, draft.ownedImages)
        }

        images.clear()
        images.addAll(restored)
        createdHere.clear()
        createdHere.addAll(restored)
        originalImages = emptyList()
        imageAdapter.notifyDataSetChanged()

        noteId = 0L
        createdAt = System.currentTimeMillis()
        supportActionBar?.title = getString(R.string.new_note)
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

            database.clearDraft()
            skipDraftSave = true
            handler.removeCallbacks(draftSaveRunnable)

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
                // 图片保留在回收站中，支持还原；仅清理尚未入库的临时图片。
                database.moveToTrash(noteId)
                ImageStorage.deleteAll(this, createdHere)
                database.clearDraft()
                skipDraftSave = true
                handler.removeCallbacks(draftSaveRunnable)
                setResult(RESULT_OK)
                Toast.makeText(this, R.string.note_deleted, Toast.LENGTH_SHORT).show()
                finish()
            }
            .show()
    }
}
