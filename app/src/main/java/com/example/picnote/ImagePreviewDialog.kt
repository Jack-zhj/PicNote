package com.example.picnote

import android.content.Context
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ScrollView
import androidx.appcompat.app.AlertDialog

object ImagePreviewDialog {
    fun show(context: Context, name: String) {
        val bitmap = ImageStorage.loadBitmap(context, name, 1600) ?: return
        val imageView = ImageView(context).apply {
            setImageBitmap(bitmap)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val scrollView = ScrollView(context).apply {
            addView(
                imageView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER_HORIZONTAL
                )
            )
        }
        AlertDialog.Builder(context)
            .setTitle(R.string.preview)
            .setView(scrollView)
            .setPositiveButton(R.string.close, null)
            .show()
    }
}
