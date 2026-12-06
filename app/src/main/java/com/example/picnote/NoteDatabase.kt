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
        db.execSQL(CREATE_DRAFTS)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // v1 -> v2：保留原有便签，仅增加软删除字段与草稿表。
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE_NOTES ADD COLUMN deleted_at INTEGER NOT NULL DEFAULT 0")
            db.execSQL(CREATE_DRAFTS)
        }
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        db.execSQL("PRAGMA foreign_keys=ON")
    }

    /** activeOnly=true 查询正常便签；false 查询回收站中的便签。 */
    fun getAll(keyword: String = "", activeOnly: Boolean = true): List<Note> {
        val db = readableDatabase
        val conditions = mutableListOf<String>()
        val args = mutableListOf<String>()

        conditions += if (activeOnly) "deleted_at=0" else "deleted_at>0"
        if (keyword.isNotBlank()) {
            conditions += "(title LIKE ? OR content LIKE ?)"
            args += "%$keyword%"
            args += "%$keyword%"
        }

        val cursor = db.query(
            TABLE_NOTES,
            null,
            conditions.joinToString(" AND "),
            args.toTypedArray(),
            null,
            null,
            if (activeOnly) "updated_at DESC" else "deleted_at DESC"
        )
        val result = mutableListOf<Note>()
        cursor.use { c ->
            while (c.moveToNext()) result += noteFromCursor(db, c)
        }
        return result
    }

    fun getTrash(keyword: String = ""): List<Note> = getAll(keyword, activeOnly = false)

    fun getById(id: Long): Note? {
        val db = readableDatabase
        val cursor = db.query(TABLE_NOTES, null, "id=?", arrayOf(id.toString()), null, null, null)
        cursor.use { c ->
            if (!c.moveToFirst()) return null
            return noteFromCursor(db, c)
        }
    }

    /** 新增或更新便签，并同步替换图片列表。保存后便签会回到正常列表。 */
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
                    put("deleted_at", 0L)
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
                    put("deleted_at", 0L)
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

    /** 移入回收站，保留图片文件以便还原。 */
    fun moveToTrash(id: Long): List<String> {
        val db = writableDatabase
        val names = getImageNames(db, id)
        val values = ContentValues().apply { put("deleted_at", System.currentTimeMillis()) }
        db.update(TABLE_NOTES, values, "id=? AND deleted_at=0", arrayOf(id.toString()))
        return names
    }

    fun restore(id: Long) {
        val values = ContentValues().apply { put("deleted_at", 0L) }
        writableDatabase.update(TABLE_NOTES, values, "id=?", arrayOf(id.toString()))
    }

    /** 永久删除单条便签，返回其图片文件名供调用方清理文件。 */
    fun deletePermanently(id: Long): List<String> {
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

    /** 清理超过保留期的回收站便签，返回需要删除的图片文件名。 */
    fun purgeExpired(retentionMillis: Long): List<String> {
        val db = writableDatabase
        val cutoff = System.currentTimeMillis() - retentionMillis
        val cursor = db.query(
            TABLE_NOTES,
            arrayOf("id"),
            "deleted_at>0 AND deleted_at<=?",
            arrayOf(cutoff.toString()),
            null,
            null,
            null
        )
        val ids = mutableListOf<Long>()
        cursor.use { c ->
            val index = c.getColumnIndexOrThrow("id")
            while (c.moveToNext()) ids += c.getLong(index)
        }
        return deleteByIds(db, ids)
    }

    /** 清空回收站，返回所有需要删除的图片文件名。 */
    fun emptyTrash(): List<String> {
        val db = writableDatabase
        val cursor = db.query(TABLE_NOTES, arrayOf("id"), "deleted_at>0", null, null, null, null)
        val ids = mutableListOf<Long>()
        cursor.use { c ->
            val index = c.getColumnIndexOrThrow("id")
            while (c.moveToNext()) ids += c.getLong(index)
        }
        return deleteByIds(db, ids)
    }

    private fun deleteByIds(db: SQLiteDatabase, ids: List<Long>): List<String> {
        if (ids.isEmpty()) return emptyList()
        val names = mutableListOf<String>()
        ids.forEach { names += getImageNames(db, it) }
        val placeholders = ids.joinToString(",") { "?" }
        val args = ids.map { it.toString() }.toTypedArray()
        db.beginTransaction()
        try {
            db.delete(TABLE_NOTES, "id IN ($placeholders)", args)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return names.distinct()
    }

    fun saveDraft(draft: Draft) {
        val values = ContentValues().apply {
            put("id", 1L)
            put("source_note_id", draft.noteId)
            put("title", draft.title)
            put("content", draft.content)
            put("images", draft.images.joinToString("\n"))
            put("owned_images", draft.ownedImages.joinToString("\n"))
            put("updated_at", draft.updatedAt)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_DRAFTS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getDraft(): Draft? {
        val cursor = writableDatabase.query(
            TABLE_DRAFTS,
            null,
            "id=1",
            null,
            null,
            null,
            null
        )
        cursor.use { c ->
            if (!c.moveToFirst()) return null
            return Draft(
                noteId = c.getLong(c.getColumnIndexOrThrow("source_note_id")),
                title = c.getString(c.getColumnIndexOrThrow("title")),
                content = c.getString(c.getColumnIndexOrThrow("content")),
                images = c.getString(c.getColumnIndexOrThrow("images")).toNameList(),
                ownedImages = c.getString(c.getColumnIndexOrThrow("owned_images")).toNameList(),
                updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"))
            )
        }
    }

    fun clearDraft() {
        writableDatabase.delete(TABLE_DRAFTS, "id=1", null)
    }

    private fun noteFromCursor(db: SQLiteDatabase, c: Cursor): Note {
        val deletedIndex = c.getColumnIndex("deleted_at")
        return Note(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            title = c.getString(c.getColumnIndexOrThrow("title")),
            content = c.getString(c.getColumnIndexOrThrow("content")),
            createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
            updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at")),
            images = getImageNames(db, c.getLong(c.getColumnIndexOrThrow("id"))),
            deletedAt = if (deletedIndex >= 0) c.getLong(deletedIndex) else 0L
        )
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

    private fun String.toNameList(): List<String> =
        split('\n').map { it.trim() }.filter { it.isNotEmpty() }

    companion object {
        private const val DB_NAME = "picnote.db"
        private const val DB_VERSION = 2

        const val TRASH_RETENTION_DAYS = 30
        fun trashRetentionMillis(): Long = TRASH_RETENTION_DAYS * 24L * 60 * 60 * 1000

        private const val TABLE_NOTES = "notes"
        private const val TABLE_IMAGES = "note_images"
        private const val TABLE_DRAFTS = "drafts"

        private val CREATE_NOTES = """
            CREATE TABLE IF NOT EXISTS $TABLE_NOTES (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL DEFAULT '',
                content TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                deleted_at INTEGER NOT NULL DEFAULT 0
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

        private val CREATE_DRAFTS = """
            CREATE TABLE IF NOT EXISTS $TABLE_DRAFTS (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                source_note_id INTEGER NOT NULL DEFAULT 0,
                title TEXT NOT NULL DEFAULT '',
                content TEXT NOT NULL DEFAULT '',
                images TEXT NOT NULL DEFAULT '',
                owned_images TEXT NOT NULL DEFAULT '',
                updated_at INTEGER NOT NULL
            )
        """.trimIndent()
    }
}
