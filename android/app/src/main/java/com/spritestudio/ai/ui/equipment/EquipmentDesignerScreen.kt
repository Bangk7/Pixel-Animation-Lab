package com.spritestudio.ai.ui.equipment

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private data class EquipmentSlot(val id: String, val title: String, val description: String)

private val equipmentSlots = listOf(
    EquipmentSlot("hat", "Nón", "Mũ / nón / mũ trụ"),
    EquipmentSlot("armor", "Áo giáp", "Giáp thân"),
    EquipmentSlot("glove_l", "Giáp tay trái", "Tay trái nhân vật"),
    EquipmentSlot("glove_r", "Giáp tay phải", "Tay phải nhân vật"),
    EquipmentSlot("pants", "Quần", "Giáp chân / quần"),
    EquipmentSlot("boot_l", "Giày trái", "Chân trái nhân vật"),
    EquipmentSlot("boot_r", "Giày phải", "Chân phải nhân vật"),
    EquipmentSlot("ring_l", "Nhẫn trái", "Ngón tay trái"),
    EquipmentSlot("ring_r", "Nhẫn phải", "Ngón tay phải")
)

@Composable
fun EquipmentDesignerScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val folder = remember { File(context.filesDir, "equipment_slots").apply { mkdirs() } }
    var selectedSlot by remember { mutableIntStateOf(0) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var color by remember { mutableIntStateOf(android.graphics.Color.WHITE) }
    var brushSize by remember { mutableIntStateOf(1) }
    var eraser by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Chọn một ô trang bị để bắt đầu vẽ.") }
    var busy by remember { mutableStateOf(false) }
    var characterUri by remember { mutableStateOf<Uri?>(null) }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val gearPositions = remember { androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.geometry.Offset>().apply {
        put("hat", androidx.compose.ui.geometry.Offset(88f, 8f)); put("armor", androidx.compose.ui.geometry.Offset(78f, 68f))
        put("glove_l", androidx.compose.ui.geometry.Offset(48f, 78f)); put("glove_r", androidx.compose.ui.geometry.Offset(146f, 78f))
        put("pants", androidx.compose.ui.geometry.Offset(84f, 136f)); put("boot_l", androidx.compose.ui.geometry.Offset(78f, 194f))
        put("boot_r", androidx.compose.ui.geometry.Offset(128f, 194f)); put("ring_l", androidx.compose.ui.geometry.Offset(52f, 112f))
        put("ring_r", androidx.compose.ui.geometry.Offset(154f, 112f))
    } }
    val characterPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: SecurityException) { }
            characterUri = uri
        }
    }

    fun loadSlot(index: Int) {
        selectedSlot = index
        val file = File(folder, "${equipmentSlots[index].id}.png")
        bitmap = if (file.exists()) android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            ?.copy(Bitmap.Config.ARGB_8888, true)
        else Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        revision++
        message = "Đang chỉnh sửa: ${equipmentSlots[index].title}"
    }

    LaunchedEffect(Unit) { loadSlot(0) }

    val palette = listOf(
        android.graphics.Color.WHITE, android.graphics.Color.BLACK,
        0xFF8B4513.toInt(), 0xFFC0C0C0.toInt(),
        0xFFFFD700.toInt(), 0xFF00C8C8.toInt(),
        0xFF3478F6.toInt(), 0xFF9B59B6.toInt(),
        0xFFB52B35.toInt(), 0xFF36B36B.toInt()
    )

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("EQUIPMENT DESIGNER", color = Color(0xFF9BA6FF), fontSize = 12.sp)
        Text("Vẽ trang bị nhân vật", color = Color.White, style = MaterialTheme.typography.headlineMedium)
        Text("Mỗi món là một canvas pixel 64×64 riêng. Lưu từng món rồi xuất cả bộ.", color = Color(0xFFB7B9C5), fontSize = 12.sp)

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF20232D))) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("9 Ô TRANG BỊ", color = Color(0xFF9BA6FF), fontSize = 12.sp)
                equipmentSlots.chunked(3).forEachIndexed { rowIndex, row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        row.forEachIndexed { colIndex, slot ->
                            val index = rowIndex * 3 + colIndex
                            val exists = File(folder, "${slot.id}.png").exists()
                            Card(
                                Modifier.weight(1f).clickable { loadSlot(index) },
                                border = if (selectedSlot == index) BorderStroke(2.dp, Color(0xFF9BA6FF)) else null,
                                colors = CardDefaults.cardColors(containerColor = if (selectedSlot == index) Color(0xFF343B5B) else Color(0xFF292D39))
                            ) {
                                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(if (exists) "✓" else "＋", color = if (exists) Color(0xFF79D7A5) else Color(0xFF9BA6FF))
                                    Text(slot.title, color = Color.White, fontSize = 10.sp, lineHeight = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        Text("THỬ TRANG BỊ LÊN NHÂN VẬT", color = Color(0xFF9BA6FF), fontSize = 12.sp)
        Text("Chọn ảnh nhân vật PNG nền trong suốt, sau đó kéo từng món để căn vị trí.", color = Color(0xFFB7B9C5), fontSize = 11.sp)
        OutlinedButton(onClick = { characterPicker.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (characterUri == null) "＋ Chọn ảnh nhân vật" else "Đổi ảnh nhân vật")
        }
        Box(
            Modifier.fillMaxWidth().height(270.dp).background(Color(0xFF303541), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.TopStart
        ) {
            if (characterUri != null) {
                AsyncImage(model = characterUri, contentDescription = "Nhân vật thử trang bị", modifier = Modifier.fillMaxSize().padding(8.dp))
                equipmentSlots.forEach { slot ->
                    val itemFile = File(folder, "${slot.id}.png")
                    if (itemFile.exists()) {
                        val itemSize = when (slot.id) {
                            "hat" -> 44; "armor" -> 66; "glove_l", "glove_r" -> 28
                            "pants" -> 52; "boot_l", "boot_r" -> 26; else -> 16
                        }
                        val position = gearPositions[slot.id] ?: androidx.compose.ui.geometry.Offset(80f, 80f)
                        AsyncImage(
                            model = itemFile,
                            contentDescription = slot.title,
                            modifier = Modifier.offset(x = position.x.dp, y = position.y.dp).size(itemSize.dp)
                                .pointerInput(slot.id, density) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        val old = gearPositions[slot.id] ?: androidx.compose.ui.geometry.Offset(80f, 80f)
                                        gearPositions[slot.id] = androidx.compose.ui.geometry.Offset(
                                            (old.x + drag.x / density).coerceIn(0f, 190f),
                                            (old.y + drag.y / density).coerceIn(0f, 220f)
                                        )
                                    }
                                }
                        )
                    }
                }
            } else {
                Text("Chưa chọn ảnh nhân vật", color = Color(0xFFB7B9C5))
            }
        }
        val active = equipmentSlots[selectedSlot]
        Text("${active.title.uppercase()} · 64 × 64 PX", color = Color(0xFF9BA6FF), fontSize = 12.sp)
        Text(active.description, color = Color(0xFFB7B9C5), fontSize = 11.sp)
        val current = bitmap
        if (current != null) {
            Canvas(
                Modifier.fillMaxWidth().height(300.dp).background(Color(0xFF303541), RoundedCornerShape(12.dp))
                    .pointerInput(current, color, brushSize, eraser, selectedSlot) {
                        fun paintAt(point: androidx.compose.ui.geometry.Offset) {
                            val px = (point.x / size.width * current.width).toInt().coerceIn(0, current.width - 1)
                            val py = (point.y / size.height * current.height).toInt().coerceIn(0, current.height - 1)
                            val paint = Paint().apply {
                                this.color = if (eraser) android.graphics.Color.TRANSPARENT else color
                                style = Paint.Style.FILL
                                isAntiAlias = false
                                xfermode = if (eraser) PorterDuffXfermode(PorterDuff.Mode.CLEAR) else null
                            }
                            AndroidCanvas(current).drawRect(
                                px.toFloat(), py.toFloat(),
                                (px + brushSize).coerceAtMost(current.width).toFloat(),
                                (py + brushSize).coerceAtMost(current.height).toFloat(), paint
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
                        current, null,
                        android.graphics.Rect(0, 0, size.width.toInt(), size.height.toInt()),
                        Paint().apply { isFilterBitmap = false }
                    )
                }
                revision.hashCode()
            }
        }

        Text("MÀU VẼ", color = Color(0xFF9BA6FF), fontSize = 12.sp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            palette.forEach { swatch ->
                Surface(
                    Modifier.size(30.dp).clickable { color = swatch; eraser = false },
                    shape = RoundedCornerShape(6.dp), color = Color(swatch),
                    border = BorderStroke(if (color == swatch && !eraser) 3.dp else 1.dp, Color.LightGray)
                ) {}
            }
            OutlinedButton(onClick = { eraser = !eraser }) { Text(if (eraser) "Đang tẩy" else "Tẩy") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Cỡ nét: $brushSize px", color = Color.White, fontSize = 12.sp)
            Slider(value = brushSize.toFloat(), onValueChange = { brushSize = it.toInt().coerceIn(1, 12) }, modifier = Modifier.weight(1f), valueRange = 1f..12f, steps = 10)
        }
        Button(
            onClick = {
                val image = bitmap ?: return@Button
                busy = true
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            FileOutputStream(File(folder, "${active.id}.png")).use {
                                check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                            }
                        }.isSuccess
                    }
                    busy = false
                    message = if (result) "Đã lưu ${active.title}." else "Không thể lưu trang bị."
                }
            },
            enabled = current != null && !busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (busy) "Đang lưu…" else "Lưu ${active.title}") }

        OutlinedButton(
            onClick = {
                busy = true
                scope.launch {
                    val result = withContext(Dispatchers.IO) { exportEquipmentSet(context, folder) }
                    busy = false
                    message = result
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Xuất bộ trang bị PNG · 3×3") }
        Text(message, color = Color(0xFFB7C5FF), fontSize = 12.sp)
        Text("Ô chưa vẽ sẽ để trong suốt. Mỗi món được lưu riêng trong ứng dụng.", color = Color(0xFF858A9B), fontSize = 11.sp)
    }
}

private fun exportEquipmentSet(context: android.content.Context, folder: File): String {
    val cell = 64
    val sheet = Bitmap.createBitmap(cell * 3, cell * 3, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(sheet)
    equipmentSlots.forEachIndexed { index, slot ->
        val file = File(folder, "${slot.id}.png")
        if (file.exists()) {
            val image = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            if (image != null) {
                canvas.drawBitmap(image, null, android.graphics.Rect((index % 3) * cell, (index / 3) * cell, (index % 3 + 1) * cell, (index / 3 + 1) * cell), Paint().apply { isFilterBitmap = false })
                image.recycle()
            }
        }
    }
    return try {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "equipment_set_${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SpriteStudio")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri: Uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return "Không thể tạo file PNG."
        context.contentResolver.openOutputStream(uri)?.use { output ->
            check(sheet.compress(Bitmap.CompressFormat.PNG, 100, output))
        } ?: return "Không thể ghi file PNG."
        if (Build.VERSION.SDK_INT >= 29) {
            context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        }
        "Đã xuất bộ trang bị 192×192 vào Pictures/SpriteStudio."
    } catch (error: Exception) {
        "Xuất PNG thất bại: ${error.localizedMessage ?: "unknown error"}"
    } finally {
        sheet.recycle()
    }
}
