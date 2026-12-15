package com.spritestudio.ai.ui.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

internal fun sliceAiSheet(file: File, columns: Int, rows: Int, filesDir: File): List<Uri> {
    require(columns in 1..32 && rows in 1..32) { "Rows and columns must be between 1 and 32." }
    val source = BitmapFactory.decodeFile(file.absolutePath) ?: error("Could not read generated PNG.")
    try {
        require(source.width % columns == 0 && source.height % rows == 0) {
            "Image dimensions are not evenly divisible by this grid. Choose different rows or columns."
        }
        val cellWidth = source.width / columns
        val cellHeight = source.height / rows
        val folder = File(filesDir, "ai_sliced_frames").apply { mkdirs() }
        val frames = mutableListOf<Uri>()
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                val bitmap = Bitmap.createBitmap(source, column * cellWidth, row * cellHeight, cellWidth, cellHeight)
                val output = File(folder, "frame_" + System.currentTimeMillis() + "_" + row + "_" + column + ".png")
                FileOutputStream(output).use { stream ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) { "Could not save sliced frame." }
                }
                bitmap.recycle()
                frames.add(Uri.fromFile(output))
            }
        }
        return frames
    } finally {
        source.recycle()
    }
}
