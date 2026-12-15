package com.spritestudio.ai.ui.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

@Composable
fun SpriteEditorScreen() {
    val frames = remember { mutableStateListOf<Uri>() }
    var selected by remember { mutableIntStateOf(0) }
    var fps by remember { mutableIntStateOf(8) }
    var playing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { selectedUris ->
        frames.addAll(selectedUris)
        if (frames.isNotEmpty() && selected >= frames.size) selected = frames.lastIndex
    }
    LaunchedEffect(playing, fps, frames.size) {
        while (playing && frames.isNotEmpty()) {
            delay(1000L / fps.coerceAtLeast(1))
            selected = (selected + 1) % frames.size
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("SPRITE EDITOR", color = Color(0xFF9BA6FF), fontSize = 12.sp)
        Text("Frame workspace", color = Color.White, style = MaterialTheme.typography.headlineMedium)
        Text("Import ordered animation frames, preview motion and adjust playback speed.", color = Color(0xFFB7B9C5))
        Card(Modifier.fillMaxWidth().height(250.dp), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF20232D))) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (frames.isEmpty()) Text("Your frame preview will appear here", color = Color(0xFFB7B9C5))
                else AsyncImage(model = frames[selected.coerceIn(0, frames.lastIndex)], contentDescription = "Animation frame preview", modifier = Modifier.fillMaxSize().padding(12.dp), contentScale = ContentScale.Fit)
                if (frames.isNotEmpty()) Text((selected + 1).toString() + " / " + frames.size, color = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { picker.launch("image/*") }, modifier = Modifier.weight(1f)) { Text("＋ Import frames") }
            OutlinedButton(onClick = { playing = !playing }, enabled = frames.isNotEmpty(), modifier = Modifier.weight(1f)) { Text(if (playing) "Pause" else "▶ Preview") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("PLAYBACK SPEED", color = Color(0xFF9BA6FF), fontSize = 12.sp)
            Text(fps.toString() + " FPS", color = Color.White)
        }
        Slider(value = fps.toFloat(), onValueChange = { fps = it.toInt().coerceIn(1, 24) }, valueRange = 1f..24f, steps = 22)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("FRAMES · " + frames.size, color = Color(0xFF9BA6FF), fontSize = 12.sp)
            Text("Tap a frame to select", color = Color(0xFFB7B9C5), fontSize = 11.sp)
        }
        if (frames.isEmpty()) Text("Import PNG, JPG or WebP images to start an animation.", color = Color(0xFFB7B9C5))
        else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                frames.forEachIndexed { index, uri ->
                    Card(Modifier.width(82.dp).clickable { selected = index; playing = false }, colors = CardDefaults.cardColors(containerColor = if (selected == index) Color(0xFF343B5B) else Color(0xFF222532)), border = if (selected == index) BorderStroke(2.dp, Color(0xFF9BA6FF)) else null) {
                        Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            AsyncImage(model = uri, contentDescription = "Frame " + (index + 1), modifier = Modifier.size(66.dp), contentScale = ContentScale.Fit)
                            Text((index + 1).toString(), color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { if (selected > 0) { val item = frames.removeAt(selected); frames.add(selected - 1, item); selected-- } }, enabled = selected > 0 && !playing, modifier = Modifier.weight(1f)) { Text("Move left") }
                OutlinedButton(onClick = { if (selected < frames.lastIndex) { val item = frames.removeAt(selected); frames.add(selected + 1, item); selected++ } }, enabled = selected < frames.lastIndex && !playing, modifier = Modifier.weight(1f)) { Text("Move right") }
                OutlinedButton(onClick = { frames.removeAt(selected); selected = selected.coerceAtMost(frames.lastIndex); if (frames.isEmpty()) playing = false }, enabled = !playing, modifier = Modifier.weight(1f)) { Text("Remove") }
            }
        }
        Text("Local preview only. Cloud generation and export integration are still in development.", color = Color(0xFF858A9B), fontSize = 11.sp)
    }
}
