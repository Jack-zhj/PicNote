package com.example.picnote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object ImageStorage {
    private const val IMAGE_DIR = "images"
    private const val CAMERA_DIR = "camera"
    private const val MAX_SIDE = 1600

    fun imagesDir(context: Context): File =
        File(context.filesDir, IMAGE_DIR).apply { if (!exists()) mkdirs() }

    fun cameraDir(context: Context): File =
        File(context.filesDir, CAMERA_DIR).apply { if (!exists()) mkdirs() }

    fun fileOf(context: Context, name: String): File = File(imagesDir(context), name)

    fun delete(context: Context, name: String) {
        fileOf(context, name).delete()
    }

    fun deleteAll(context: Context, names: Collection<String>) {
        names.forEach { delete(context, it) }
    }

    fun newImageFile(context: Context): File = File(imagesDir(context), "IMG_${stamp()}.jpg")

    /** 复制图片为新文件，用于从草稿恢复时避免与原便签共用同一文件。 */
    fun duplicate(context: Context, name: String): String? {
        val source = fileOf(context, name)
        if (!source.exists()) return null
        val target = newImageFile(context)
        return try {
            source.copyTo(target, overwrite = true)
            target.name
        } catch (e: Exception) {
            null
        }
    }

    fun newCameraFile(context: Context): File = File(cameraDir(context), "CAM_${stamp()}.jpg")

    fun uriForFile(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /** 从相册返回的 Uri 读取图片，压缩后保存到应用私有目录，返回相对文件名。 */
    fun saveUri(context: Context, uri: Uri): String? {
        return try {
            val temp = File(context.cacheDir, "pick_${stamp()}.tmp")
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { out -> input.copyTo(out) }
            } ?: return null
            saveFile(context, temp, removeSource = true)
        } catch (e: Exception) {
            null
        }
    }

    /** 压缩并保存本地文件（常用于相机拍照结果），返回相对文件名。 */
    fun saveFile(context: Context, source: File, removeSource: Boolean = false): String? {
        if (!source.exists()) return null
        return try {
            val target = newImageFile(context)
            val decoded = BitmapFactory.decodeFile(source.absolutePath) ?: return null
            val rotated = rotate(decoded, readOrientation(source.absolutePath))
            val scaled = scaleDown(rotated, MAX_SIDE)
            FileOutputStream(target).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            if (removeSource) source.delete()
            target.name
        } catch (e: Exception) {
            null
        }
    }

    /** 按显示需求解码图片，避免大图直接占用过多内存。 */
    fun loadBitmap(context: Context, name: String, maxSide: Int): Bitmap? {
        val file = fileOf(context, name)
        if (!file.exists()) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, maxSide)
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
            rotate(decoded, readOrientation(file.absolutePath))
        } catch (e: Exception) {
            null
        }
    }

    private fun readOrientation(path: String): Int = try {
        ExifInterface(path).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    } catch (e: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }

    private fun rotate(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDown(bitmap: Bitmap, maxSide: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxSide) return bitmap
        val ratio = maxSide.toFloat() / largest.toFloat()
        val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    private fun calculateSampleSize(width: Int, height: Int, maxSide: Int): Int {
        var sample = 1
        var largest = maxOf(width, height)
        while (largest / 2 >= maxSide && largest > 0) {
            sample *= 2
            largest /= 2
        }
        return sample
    }

    private fun stamp(): String =
        "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
}
