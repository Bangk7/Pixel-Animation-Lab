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
import com.spritestudio.ai.data.preferences.UserPreferences
import com.spritestudio.ai.data.remote.ApiClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.consume
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SpriteEditorScreen(projectId: String, sessionDao: EditorSessionDao, initialFrames: List<Uri> = emptyList(), onInitialFramesConsumed: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backendUrl by UserPreferences(context).backendBaseUrl.collectAsState(initial = "http://10.0.2.2:8000/")
    val frames = remember(projectId) { mutableStateListOf<Uri>() }
    var restoring by remember(projectId) { mutableStateOf(true) }
    var selected by remember { mutableIntStateOf(0) }
    var fps by remember { mutableIntStateOf(8) }
    var columns by remember { mutableIntStateOf(4) }
    var playing by remember { mutableStateOf(false) }
    var onionSkin by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var gifFps by remember { mutableIntStateOf(8) }
    var gifSize by remember { mutableIntStateOf(64) }
    var gifLoop by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf("") }
    var clipName by remember(projectId) { mutableStateOf("Idle") }
    var clips by remember(projectId) { mutableStateOf(listOf<AnimationClip>()) }
    var activeClipId by remember(projectId) { mutableStateOf<String?>(null) }
    var clipStart by remember { mutableIntStateOf(0) }
    var clipEnd by remember { mutableIntStateOf(0) }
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
        clips = withContext(Dispatchers.IO) { loadAnimationClips(context, projectId) }
        activeClipId = clips.firstOrNull()?.id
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
    LaunchedEffect(clips, activeClipId, frames.size) {
        val active = clips.firstOrNull { it.id == activeClipId }
        if (active != null && frames.isNotEmpty()) {
            clipStart = active.start.coerceIn(0, frames.lastIndex)
            clipEnd = active.end.coerceIn(clipStart, frames.lastIndex)
        }
    }
    LaunchedEffect(projectId, clips) {
        withContext(Dispatchers.IO) { saveAnimationClips(context, projectId, clips) }
    }
    LaunchedEffect(activeClipId, clips, fps) {
        gifFps = clips.firstOrNull { it.id == activeClipId }?.fps ?: fps
    }
    LaunchedEffect(playing, fps, frames.size, activeClipId, clips) {
        while (playing && frames.isNotEmpty()) {
            val active = clips.firstOrNull { it.id == activeClipId }
            val playbackFps = active?.fps ?: fps
            kotlinx.coroutines.delay(1000L / playbackFps.coerceIn(1, 24))
            val start = active?.start?.coerceIn(0, frames.lastIndex) ?: 0
            val end = active?.end?.coerceIn(start, frames.lastIndex) ?: frames.lastIndex
            selected = if (selected >= end) start else (selected + 1).coerceAtMost(end)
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
                else {
                    if (onionSkin && selected > 0 && !playing) {
                        AsyncImage(
                            model = frames[selected - 1],
                            contentDescription = "Previous frame onion skin",
                            modifier = Modifier.fillMaxSize().padding(12.dp).alpha(0.28f),
                            contentScale = ContentScale.Fit
                        )
                    }
                    AsyncImage(model = frames[selected.coerceIn(0, frames.lastIndex)], contentDescription = "Animation frame preview", modifier = Modifier.fillMaxSize().padding(12.dp), contentScale = ContentScale.Fit)
                }
                if (frames.isNotEmpty()) Text("${selected + 1} / ${frames.size}", color = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { picker.launch(arrayOf("image/*")) }, modifier = Modifier.weight(1f)) { Text("＋ Import frames") }
            OutlinedButton(onClick = { playing = !playing }, enabled = frames.isNotEmpty(), modifier = Modifier.weight(1f)) { Text(if (playing) "Pause" else "▶ Preview") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = onionSkin, onCheckedChange = { onionSkin = it }, enabled = frames.size > 1 && !playing)
            Column {
                Text("Onion skin · frame trước", color = Color.White, fontSize = 13.sp)
                Text("Hiển thị mờ frame liền trước để so sánh chuyển động.", color = Color(0xFF858A9B), fontSize = 11.sp)
            }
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
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF20232D))) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ANIMATION CLIPS", color = Color(0xFF9BA6FF), fontSize = 12.sp)
                Text("Tách timeline thành các hoạt ảnh riêng để xem và xuất từng đoạn.", color = Color(0xFFB7B9C5), fontSize = 12.sp)
                OutlinedTextField(value = clipName, onValueChange = { clipName = it }, label = { Text("Tên clip") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Bắt đầu: frame ${clipStart + 1}", color = Color.White, fontSize = 12.sp)
                Slider(value = clipStart.toFloat(), onValueChange = { clipStart = it.toInt().coerceIn(0, clipEnd) }, valueRange = 0f..(frames.lastIndex.coerceAtLeast(0)).toFloat(), enabled = frames.isNotEmpty())
                Text("Kết thúc: frame ${clipEnd + 1}", color = Color.White, fontSize = 12.sp)
                Slider(value = clipEnd.toFloat(), onValueChange = { clipEnd = it.toInt().coerceIn(clipStart, frames.lastIndex.coerceAtLeast(0)) }, valueRange = 0f..(frames.lastIndex.coerceAtLeast(0)).toFloat(), enabled = frames.isNotEmpty())
                Button(onClick = {
                    if (frames.isNotEmpty()) {
                        val clip = AnimationClip(UUID.randomUUID().toString(), clipName.ifBlank { "Clip ${clips.size + 1}" }, clipStart.coerceIn(0, frames.lastIndex), clipEnd.coerceIn(clipStart.coerceIn(0, frames.lastIndex), frames.lastIndex))
                        clips = clips + clip
                        activeClipId = clip.id
                        selected = clip.start
                        playing = false
                        message = "Clip '${clip.name}' created."
                    }
                }, enabled = frames.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("＋ Create clip from range") }
                clips.forEach { clip ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { activeClipId = clip.id; selected = clip.start; playing = false }, modifier = Modifier.weight(1f)) {
                            Text((if (activeClipId == clip.id) "✓ " else "") + "${clip.name} · ${clip.start + 1}-${clip.end + 1}")
                        }
                        TextButton(onClick = { clips = clips.filterNot { it.id == clip.id }; if (activeClipId == clip.id) activeClipId = null }) { Text("Delete") }
                    }
                }
                val selectedClip = clips.firstOrNull { it.id == activeClipId }
                if (selectedClip != null) {
                    Text("TỐC ĐỘ CLIP · ${selectedClip.fps} FPS", color = Color.White, fontSize = 12.sp)
                    Slider(
                        value = selectedClip.fps.toFloat(),
                        onValueChange = { value ->
                            clips = clips.map { clip ->
                                if (clip.id == selectedClip.id) clip.copy(fps = value.toInt().coerceIn(1, 24)) else clip
                            }
                        },
                        valueRange = 1f..24f,
                        steps = 22
                    )
                }
                TextButton(onClick = { activeClipId = null; playing = false }) { Text("Toàn bộ timeline") }
                Text(if (activeClipId == null) "Preview/export: toàn bộ frame · tốc độ chung" else "Preview/export: clip đang chọn · tốc độ riêng", color = Color(0xFFB7C5FF), fontSize = 11.sp)
            }
        }
        Button(onClick = {
            playing = false
            exporting = true
            message = "Building sprite sheet…"
            scope.launch {
                val active = clips.firstOrNull { it.id == activeClipId }
                val exportFrames = if (active == null) frames.toList() else frames.toList().subList(active.start.coerceIn(0, frames.size), (active.end + 1).coerceIn(active.start.coerceIn(0, frames.size), frames.size))
                val result = withContext(Dispatchers.IO) { exportSpriteSheet(context, exportFrames, columns) }
                exporting = false
                message = result
            }
        }, enabled = frames.isNotEmpty() && !exporting, modifier = Modifier.fillMaxWidth()) {
            if (exporting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Text("Export sprite sheet PNG")
        }
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF20232D))) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ANIMATED GIF EXPORT", color = Color(0xFF9BA6FF), fontSize = 12.sp)
                Text("Xuất clip đang chọn thành GIF động.", color = Color(0xFFB7B9C5), fontSize = 12.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Tốc độ", color = Color.White)
                    Text("${gifFps} FPS", color = Color(0xFFB7C5FF))
                }
                Slider(value = gifFps.toFloat(), onValueChange = { gifFps = it.toInt().coerceIn(1, 30) }, valueRange = 1f..30f, steps = 28)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Kích thước mỗi frame", color = Color.White)
                    Text("${gifSize} × ${gifSize}", color = Color(0xFFB7C5FF))
                }
                Slider(value = gifSize.toFloat(), onValueChange = { gifSize = it.toInt().coerceIn(32, 256) }, valueRange = 32f..256f, steps = 13)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = gifLoop, onCheckedChange = { gifLoop = it })
                    Text("Lặp vô hạn", color = Color.White)
                }
                Button(onClick = {
                    playing = false
                    exporting = true
                    message = "Đang tạo GIF…"
                    scope.launch {
                        val active = clips.firstOrNull { it.id == activeClipId }
                        val exportFrames = if (active == null) frames.toList() else frames.toList().subList(active.start.coerceIn(0, frames.size), (active.end + 1).coerceIn(active.start.coerceIn(0, frames.size), frames.size))
                        val effectiveFps = gifFps
                        val result = withContext(Dispatchers.IO) {
                            exportAnimationGif(context, exportFrames, backendUrl, effectiveFps, gifSize, gifLoop)
                        }
                        exporting = false
                        message = result
                    }
                }, enabled = frames.isNotEmpty() && !exporting, modifier = Modifier.fillMaxWidth()) {
                    Text("Export GIF")
                }
            }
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
            PixelPaintPanel(
                uri = frames[selected],
                enabled = !playing,
                onSaved = { editedUri ->
                    if (selected in frames.indices) {
                        frames[selected] = editedUri
                        message = "Pixel edits saved to frame ${selected + 1}."
                    }
                }
            )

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



@Composable
private fun PixelPaintPanel(uri: Uri, enabled: Boolean, onSaved: (Uri) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var revision by remember(uri) { mutableIntStateOf(0) }
    var color by remember { mutableIntStateOf(android.graphics.Color.BLACK) }
    var brushSize by remember { mutableIntStateOf(1) }
    var eraser by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(uri) {
        bitmap = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it)?.copy(Bitmap.Config.ARGB_8888, true) }
        }
        revision++
    }
    val palette = listOf(
        android.graphics.Color.BLACK, android.graphics.Color.WHITE,
        android.graphics.Color.RED, android.graphics.Color.YELLOW,
        android.graphics.Color.GREEN, android.graphics.Color.BLUE,
        android.graphics.Color.MAGENTA, android.graphics.Color.CYAN
    )
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF20232D))) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("PIXEL PAINT · VẼ TRỰC TIẾP", color = Color(0xFF9BA6FF), fontSize = 12.sp)
            Text("Chạm hoặc kéo trên ảnh để vẽ. Thay đổi sẽ áp dụng lên frame đang chọn.", color = Color(0xFFB7B9C5), fontSize = 11.sp)
            val current = bitmap
            if (current == null) {
                Text("Đang tải frame…", color = Color.White)
            } else {
                Canvas(
                    Modifier.fillMaxWidth().height(220.dp)
                        .pointerInput(current, color, brushSize, eraser, enabled) {
                            if (!enabled) return@pointerInput
                            fun paintAt(position: Offset) {
                                val x = (position.x / size.width * current.width).toInt().coerceIn(0, current.width - 1)
                                val y = (position.y / size.height * current.height).toInt().coerceIn(0, current.height - 1)
                                val paint = android.graphics.Paint().apply {
                                    this.color = if (eraser) android.graphics.Color.TRANSPARENT else color
                                    style = android.graphics.Paint.Style.FILL
                                    isAntiAlias = false
                                    xfermode = if (eraser) android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) else null
                                }
                                android.graphics.Canvas(current).drawRect(
                                    x.toFloat(), y.toFloat(),
                                    (x + brushSize).coerceAtMost(current.width).toFloat(),
                                    (y + brushSize).coerceAtMost(current.height).toFloat(),
                                    paint
                                )
                                revision++
                            }
                            detectDragGestures(
                                onDragStart = { paintAt(it) },
                                onDrag = { change, _ -> paintAt(change.position); change.consume() }
                            )
                        }
                ) {
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawBitmap(
                            current,
                            null,
                            android.graphics.Rect(0, 0, size.width.toInt(), size.height.toInt()),
                            android.graphics.Paint().apply { isFilterBitmap = false }
                        )
                    }
                    revision.hashCode()
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                palette.forEach { swatch ->
                    Surface(
                        modifier = Modifier.size(27.dp).clickable(enabled = enabled) { color = swatch; eraser = false },
                        shape = RoundedCornerShape(6.dp),
                        color = Color(swatch),
                        border = BorderStroke(if (color == swatch && !eraser) 3.dp else 1.dp, Color.LightGray)
                    ) {}
                }
                TextButton(onClick = { eraser = !eraser }, enabled = enabled) { Text(if (eraser) "Tẩy ✓" else "Tẩy") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Nét: $brushSize px", color = Color.White, fontSize = 12.sp)
                Slider(value = brushSize.toFloat(), onValueChange = { brushSize = it.toInt().coerceIn(1, 12) }, valueRange = 1f..12f, steps = 10, enabled = enabled)
            }
            Button(
                onClick = {
                    val source = bitmap ?: return@Button
                    saving = true
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            val folder = File(context.filesDir, "edited_frames").apply { mkdirs() }
                            val file = File(folder, "paint_${UUID.randomUUID()}.png")
                            FileOutputStream(file).use { source.compress(Bitmap.CompressFormat.PNG, 100, it) }
                            Uri.fromFile(file)
                        }
                        saving = false
                        onSaved(saved)
                    }
                },
                enabled = current != null && enabled && !saving,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text("Lưu chỉnh sửa vào frame")
            }
        }
    }
}

private data class AnimationClip(val id: String, val name: String, val start: Int, val end: Int, val fps: Int = 8)

private fun clipFile(context: android.content.Context, projectId: String) =
    File(context.filesDir, "animation_clips_${projectId.hashCode()}.json")

private fun loadAnimationClips(context: android.content.Context, projectId: String): List<AnimationClip> =
    runCatching {
        val array = org.json.JSONArray(clipFile(context, projectId).takeIf { it.exists() }?.readText() ?: "[]")
        (0 until array.length()).mapNotNull { index ->
            val item = array.getJSONObject(index)
            AnimationClip(item.getString("id"), item.getString("name"), item.getInt("start"), item.getInt("end"), item.optInt("fps", 8).coerceIn(1, 24))
        }
    }.getOrDefault(emptyList())

private fun saveAnimationClips(context: android.content.Context, projectId: String, clips: List<AnimationClip>) {
    runCatching {
        val array = org.json.JSONArray()
        clips.forEach { clip ->
            array.put(org.json.JSONObject().put("id", clip.id).put("name", clip.name).put("start", clip.start).put("end", clip.end).put("fps", clip.fps))
        }
        val file = clipFile(context, projectId)
        val temporary = File(file.parentFile, file.name + ".tmp")
        temporary.writeText(array.toString())
        if (!temporary.renameTo(file)) {
            file.writeText(array.toString())
            temporary.delete()
        }
    }
}

private suspend fun exportAnimationGif(
    context: android.content.Context,
    uris: List<Uri>,
    backendUrl: String,
    fps: Int,
    size: Int,
    loop: Boolean
): String {
    if (uris.isEmpty()) return "No frames available for GIF export."
    return try {
        val parts = uris.mapIndexed { index, uri ->
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return "Could not read frame ${index + 1}."
            val mime = context.contentResolver.getType(uri) ?: "image/png"
            val extension = when (mime) {
                "image/jpeg" -> "jpg"
                "image/webp" -> "webp"
                else -> "png"
            }
            MultipartBody.Part.createFormData(
                "files",
                "frame_${index.toString().padStart(3, '0')}.$extension",
                bytes.toRequestBody(mime.toMediaType())
            )
        }
        val plain = "text/plain".toMediaType()
        val response = ApiClient.create(backendUrl).exportAnimationGif(
            parts,
            fps.toString().toRequestBody(plain),
            loop.toString().toRequestBody(plain),
            size.toString().toRequestBody(plain),
            size.toString().toRequestBody(plain)
        )
        if (!response.isSuccessful) return "GIF export failed: ${response.errorBody()?.string() ?: response.code().toString()}"
        val body = response.body() ?: return "GIF export returned an empty file."
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "animation_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.gif")
            put(MediaStore.Images.Media.MIME_TYPE, "image/gif")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SpriteStudio")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val outputUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return "Unable to create GIF in Pictures."
        context.contentResolver.openOutputStream(outputUri)?.use { output ->
            body.byteStream().use { input -> input.copyTo(output) }
        } ?: return "Unable to write GIF file."
        if (Build.VERSION.SDK_INT >= 29) {
            val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            context.contentResolver.update(outputUri, ready, null, null)
        }
        "GIF saved to Pictures/SpriteStudio."
    } catch (error: Exception) {
        "GIF export failed: ${error.localizedMessage ?: "unknown error"}"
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
