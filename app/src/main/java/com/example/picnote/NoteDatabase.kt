package com.example.picnote

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class NoteDatabase(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(CREATE_NOTES)
        db.execSQL(CREATE_IMAGES)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_IMAGES")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_NOTES")
        onCreate(db)
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        db.execSQL("PRAGMA foreign_keys=ON")
    }

    fun getAll(keyword: String = ""): List<Note> {
        val db = readableDatabase
        val cursor: Cursor = if (keyword.isBlank()) {
            db.query(TABLE_NOTES, null, null, null, null, null, "updated_at DESC")
        } else {
            db.query(
                TABLE_NOTES,
                null,
                "title LIKE ? OR content LIKE ?",
                arrayOf("%$keyword%", "%$keyword%"),
                null,
                null,
                "updated_at DESC"
            )
        }
        val result = mutableListOf<Note>()
        cursor.use { c ->
            val idIndex = c.getColumnIndexOrThrow("id")
            val titleIndex = c.getColumnIndexOrThrow("title")
            val contentIndex = c.getColumnIndexOrThrow("content")
            val createdIndex = c.getColumnIndexOrThrow("created_at")
            val updatedIndex = c.getColumnIndexOrThrow("updated_at")
            while (c.moveToNext()) {
                result += Note(
                    id = c.getLong(idIndex),
                    title = c.getString(titleIndex),
                    content = c.getString(contentIndex),
                    createdAt = c.getLong(createdIndex),
                    updatedAt = c.getLong(updatedIndex)
                )
            }
        }
        return result.map { it.copy(images = getImageNames(db, it.id)) }
    }

    fun getById(id: Long): Note? {
        val db = readableDatabase
        val cursor = db.query(TABLE_NOTES, null, "id=?", arrayOf(id.toString()), null, null, null)
        cursor.use { c ->
            if (!c.moveToFirst()) return null
            return Note(
                id = c.getLong(c.getColumnIndexOrThrow("id")),
                title = c.getString(c.getColumnIndexOrThrow("title")),
                content = c.getString(c.getColumnIndexOrThrow("content")),
                createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
                updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at")),
                images = getImageNames(db, id)
            )
        }
    }

    /** 新增或更新便签，并同步替换图片列表。 */
    fun save(note: Note): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val id: Long
            if (note.id == 0L) {
                val values = ContentValues().apply {
                    put("title", note.title)
                    put("content", note.content)
                    put("created_at", note.createdAt)
                    put("updated_at", note.updatedAt)
                }
                val newId = db.insert(TABLE_NOTES, null, values)
                if (newId == -1L) throw IllegalStateException("插入便签失败")
                id = newId
            } else {
                id = note.id
                val values = ContentValues().apply {
                    put("title", note.title)
                    put("content", note.content)
                    put("updated_at", note.updatedAt)
                }
                db.update(TABLE_NOTES, values, "id=?", arrayOf(id.toString()))
            }

            db.delete(TABLE_IMAGES, "note_id=?", arrayOf(id.toString()))
            note.images.forEach { name ->
                val values = ContentValues().apply {
                    put("note_id", id)
                    put("path", name)
                    put("created_at", System.currentTimeMillis())
                }
                db.insert(TABLE_IMAGES, null, values)
            }
            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }

    /** 删除便签并返回其图片文件名，方便调用方清理文件。 */
    fun delete(id: Long): List<String> {
        val db = writableDatabase
        val names = getImageNames(db, id)
        db.beginTransaction()
        try {
            db.delete(TABLE_IMAGES, "note_id=?", arrayOf(id.toString()))
            db.delete(TABLE_NOTES, "id=?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return names
    }

    private fun getImageNames(db: SQLiteDatabase, noteId: Long): List<String> {
        val cursor = db.query(
            TABLE_IMAGES,
            arrayOf("path"),
            "note_id=?",
            arrayOf(noteId.toString()),
            null,
            null,
            "id ASC"
        )
        val names = mutableListOf<String>()
        cursor.use { c ->
            val index = c.getColumnIndexOrThrow("path")
            while (c.moveToNext()) names += c.getString(index)
        }
        return names
    }

    companion object {
        private const val DB_NAME = "picnote.db"
        private const val DB_VERSION = 1

        private const val TABLE_NOTES = "notes"
        private const val TABLE_IMAGES = "note_images"

        private val CREATE_NOTES = """
            CREATE TABLE IF NOT EXISTS $TABLE_NOTES (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL DEFAULT '',
                content TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
        """.trimIndent()

        private val CREATE_IMAGES = """
            CREATE TABLE IF NOT EXISTS $TABLE_IMAGES (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                note_id INTEGER NOT NULL,
                path TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                FOREIGN KEY(note_id) REFERENCES $TABLE_NOTES(id) ON DELETE CASCADE
            )
        """.trimIndent()
    }
}
