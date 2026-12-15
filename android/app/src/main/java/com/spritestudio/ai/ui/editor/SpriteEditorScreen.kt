package com.spritestudio.ai.ui.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.Matrix
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.spritestudio.ai.data.local.EditorSessionDao
import com.spritestudio.ai.data.local.EditorSessionEntity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SpriteEditorScreen(projectId: String, sessionDao: EditorSessionDao, initialFrames: List<Uri> = emptyList(), onInitialFramesConsumed: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val frames = remember(projectId) { mutableStateListOf<Uri>() }
    var restoring by remember(projectId) { mutableStateOf(true) }
    var selected by remember { mutableIntStateOf(0) }
    var fps by remember { mutableIntStateOf(8) }
    var columns by remember { mutableIntStateOf(4) }
    var playing by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { uri ->
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: SecurityException) { }
        }
        frames.addAll(uris)
        if (frames.isNotEmpty() && selected >= frames.size) selected = frames.lastIndex
        message = if (uris.isNotEmpty()) "Imported ${uris.size} frame(s)." else message
    }
    LaunchedEffect(projectId) {
        restoring = true
        frames.clear()
        selected = 0
        fps = 8
        columns = 4
        val saved = withContext(Dispatchers.IO) { sessionDao.get(projectId) }
        if (saved != null) {
            val storedUris = org.json.JSONArray(saved.frameUris)
            for (index in 0 until storedUris.length()) {
                runCatching { Uri.parse(storedUris.getString(index)) }.getOrNull()?.let(frames::add)
            }
            fps = saved.fps.coerceIn(1, 24)
            columns = saved.columns.coerceIn(1, 12)
            selected = saved.selectedFrame.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
            message = if (frames.isNotEmpty()) "Restored ${frames.size} saved frame(s)." else ""
        }
        if (initialFrames.isNotEmpty()) {
            frames.addAll(initialFrames)
            selected = 0
            playing = false
            message = "Imported " + initialFrames.size + " AI-generated frame(s)."
            onInitialFramesConsumed()
        }
        restoring = false
    }
    LaunchedEffect(projectId, frames.toList(), fps, columns, selected, restoring) {
        if (!restoring) {
            kotlinx.coroutines.delay(300)
            val json = org.json.JSONArray()
            frames.forEach { json.put(it.toString()) }
            withContext(Dispatchers.IO) {
                sessionDao.upsert(EditorSessionEntity(projectId, json.toString(), fps, columns, selected))
            }
        }
    }
    LaunchedEffect(playing, fps, frames.size) {
        while (playing && frames.isNotEmpty()) {
            kotlinx.coroutines.delay(1000L / fps.coerceAtLeast(1))
            selected = (selected + 1) % frames.size
        }
    }
    fun editSelectedFrame(operation: String) {
        if (frames.isEmpty() || selected !in frames.indices || playing) return
        val index = selected
        val source = frames[index]
        scope.launch {
            message = "Editing frame ${index + 1}…"
            val result = withContext(Dispatchers.IO) { transformAndSaveFrame(context, source, operation) }
            if (result != null && index < frames.size) {
                frames[index] = result
                message = "Frame ${index + 1} updated."
            } else {
                message = "Could not edit this frame."
            }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("SPRITE EDITOR", color = Color(0xFF9BA6FF), fontSize = 12.sp)
        Text("Frame workspace", color = Color.White, style = MaterialTheme.typography.headlineMedium)
        Text("Import frames, preview motion and export a sprite sheet PNG.", color = Color(0xFFB7B9C5))
        Card(Modifier.fillMaxWidth().height(250.dp), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF20232D))) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (frames.isEmpty()) Text("Your frame preview will appear here", color = Color(0xFFB7B9C5))
                else AsyncImage(model = frames[selected.coerceIn(0, frames.lastIndex)], contentDescription = "Animation frame preview", modifier = Modifier.fillMaxSize().padding(12.dp), contentScale = ContentScale.Fit)
                if (frames.isNotEmpty()) Text("${selected + 1} / ${frames.size}", color = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { picker.launch(arrayOf("image/*")) }, modifier = Modifier.weight(1f)) { Text("＋ Import frames") }
            OutlinedButton(onClick = { playing = !playing }, enabled = frames.isNotEmpty(), modifier = Modifier.weight(1f)) { Text(if (playing) "Pause" else "▶ Preview") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("PLAYBACK SPEED", color = Color(0xFF9BA6FF), fontSize = 12.sp)
            Text("${fps} FPS", color = Color.White)
        }
        Slider(value = fps.toFloat(), onValueChange = { fps = it.toInt().coerceIn(1, 24) }, valueRange = 1f..24f, steps = 22)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("SHEET COLUMNS", color = Color(0xFF9BA6FF), fontSize = 12.sp)
            Text(columns.toString(), color = Color.White)
        }
        Slider(value = columns.toFloat(), onValueChange = { columns = it.toInt().coerceIn(1, 12) }, valueRange = 1f..12f, steps = 10)
        Button(onClick = {
            playing = false
            exporting = true
            message = "Building sprite sheet…"
            scope.launch {
                val result = withContext(Dispatchers.IO) { exportSpriteSheet(context, frames.toList(), columns) }
                exporting = false
                message = result
            }
        }, enabled = frames.isNotEmpty() && !exporting, modifier = Modifier.fillMaxWidth()) {
            if (exporting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Text("Export sprite sheet PNG")
        }
        if (message.isNotBlank()) Text(message, color = Color(0xFFB7C5FF), fontSize = 12.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("FRAMES · " + frames.size, color = Color(0xFF9BA6FF), fontSize = 12.sp)
            Text("Tap a frame to select", color = Color(0xFFB7B9C5), fontSize = 11.sp)
        }
        if (frames.isEmpty()) Text("Import PNG, JPG or WebP images to start.", color = Color(0xFFB7B9C5))
        else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                frames.forEachIndexed { index, uri ->
                    Card(Modifier.width(82.dp).clickable { selected = index; playing = false }, colors = CardDefaults.cardColors(containerColor = if (selected == index) Color(0xFF343B5B) else Color(0xFF222532)), border = if (selected == index) BorderStroke(2.dp, Color(0xFF9BA6FF)) else null) {
                        Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            AsyncImage(model = uri, contentDescription = "Frame ${index + 1}", modifier = Modifier.size(66.dp), contentScale = ContentScale.Fit)
                            Text((index + 1).toString(), color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { editSelectedFrame("rotate") }, enabled = !playing, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Rotate 90°") }
                OutlinedButton(onClick = { editSelectedFrame("flip_h") }, enabled = !playing, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Flip H") }
                OutlinedButton(onClick = { editSelectedFrame("flip_v") }, enabled = !playing, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Flip V") }
                OutlinedButton(onClick = { editSelectedFrame("crop_square") }, enabled = !playing, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Crop 1:1") }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { if (selected > 0) { val item = frames.removeAt(selected); frames.add(selected - 1, item); selected-- } }, enabled = selected > 0 && !playing, modifier = Modifier.weight(1f)) { Text("Move left") }
                OutlinedButton(onClick = { if (selected < frames.lastIndex) { val item = frames.removeAt(selected); frames.add(selected + 1, item); selected++ } }, enabled = selected < frames.lastIndex && !playing, modifier = Modifier.weight(1f)) { Text("Move right") }
                OutlinedButton(onClick = { frames.removeAt(selected); selected = selected.coerceAtMost(frames.lastIndex); if (frames.isEmpty()) playing = false }, enabled = !playing, modifier = Modifier.weight(1f)) { Text("Remove") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { frames.add(selected + 1, frames[selected]); selected += 1; message = "Frame duplicated." },
                    enabled = !playing && selected in frames.indices,
                    modifier = Modifier.weight(1f)
                ) { Text("Duplicate") }
                OutlinedButton(
                    onClick = { frames.reverse(); selected = (frames.lastIndex - selected).coerceAtLeast(0); playing = false; message = "Frame order reversed." },
                    enabled = !playing && frames.size > 1,
                    modifier = Modifier.weight(1f)
                ) { Text("Reverse") }
            }
            Text(
                "Duplicate creates another timeline entry. Reverse flips playback order without changing the source images.",
                color = Color(0xFF858A9B),
                fontSize = 11.sp
            )
        }
        Text("PNG is saved to your Pictures/SpriteStudio folder.", color = Color(0xFF858A9B), fontSize = 11.sp)
    }
}

private fun transformAndSaveFrame(context: android.content.Context, uri: Uri, operation: String): Uri? {
    val source = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
    var output: Bitmap? = null
    try {
        output = when (operation) {
            "rotate" -> Bitmap.createBitmap(source, 0, 0, source.width, source.height, Matrix().apply { postRotate(90f) }, false)
            "flip_h" -> Bitmap.createBitmap(source, 0, 0, source.width, source.height, Matrix().apply { postScale(-1f, 1f) }, false)
            "flip_v" -> Bitmap.createBitmap(source, 0, 0, source.width, source.height, Matrix().apply { postScale(1f, -1f) }, false)
            "crop_square" -> {
                val side = minOf(source.width, source.height)
                val x = (source.width - side) / 2
                val y = (source.height - side) / 2
                Bitmap.createBitmap(source, x, y, side, side)
            }
            else -> return null
        }
        val directory = File(context.filesDir, "edited_frames").apply { mkdirs() }
        val destination = File(directory, "frame_${UUID.randomUUID()}.png")
        FileOutputStream(destination).use { stream ->
            if (!output.compress(Bitmap.CompressFormat.PNG, 100, stream)) return null
        }
        return Uri.fromFile(destination)
    } catch (_: Exception) {
        return null
    } finally {
        if (output != null && output !== source && !output.isRecycled) output.recycle()
        if (!source.isRecycled) source.recycle()
    }
}

private fun exportSpriteSheet(context: android.content.Context, uris: List<Uri>, columns: Int): String {
    if (uris.isEmpty()) return "Add at least one frame."
    val decoded = mutableListOf<Bitmap>()
    try {
        uris.forEach { uri ->
            val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                ?: return "Could not read one of the selected images."
            decoded.add(bitmap)
        }
        val cellWidth = 64
        val cellHeight = 64
        val rows = (decoded.size + columns - 1) / columns
        val sheet = Bitmap.createBitmap(columns * cellWidth, rows * cellHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        decoded.forEachIndexed { index, bitmap ->
            val scale = minOf(cellWidth.toFloat() / bitmap.width, cellHeight.toFloat() / bitmap.height)
            val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
            val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
            val left = (index % columns) * cellWidth + (cellWidth - width) / 2
            val top = (index / columns) * cellHeight + (cellHeight - height) / 2
            val destination = Rect(left, top, left + width, top + height)
            val paint = android.graphics.Paint().apply { isFilterBitmap = false }
            canvas.drawBitmap(bitmap, null, destination, paint)
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "sprite_sheet_$stamp.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SpriteStudio")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return "Unable to create PNG in Pictures."
        context.contentResolver.openOutputStream(uri)?.use { output ->
            if (!sheet.compress(Bitmap.CompressFormat.PNG, 100, output)) return "PNG encoding failed."
        } ?: return "Unable to write PNG file."
        if (Build.VERSION.SDK_INT >= 29) {
            val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            context.contentResolver.update(uri, ready, null, null)
        }
        sheet.recycle()
        return "Sprite sheet saved to Pictures/SpriteStudio."
    } catch (error: Exception) {
        return "Export failed: ${error.localizedMessage ?: "unknown error"}"
    } finally {
        decoded.forEach { if (!it.isRecycled) it.recycle() }
    }
}
