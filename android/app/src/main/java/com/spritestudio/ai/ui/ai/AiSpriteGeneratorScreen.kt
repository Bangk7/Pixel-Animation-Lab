package com.spritestudio.ai.ui.ai

import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.spritestudio.ai.data.remote.ApiClient
import com.spritestudio.ai.data.remote.SpriteGenerationRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun AiSpriteGeneratorScreen(hasActiveProject: Boolean, onUseFrames: (List<android.net.Uri>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var serverUrl by remember { mutableStateOf("http://10.0.2.2:8000/") }
    var description by remember { mutableStateOf("A young xianxia sword cultivator, long dark hair, deep-sea-blue robe with silver trim, holding a spirit sword") }
    var animation by remember { mutableStateOf("idle") }
    var frameCount by remember { mutableStateOf("8") }
    var background by remember { mutableStateOf("transparent") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Connect the backend and configure an image-provider API key to generate artwork.") }
    var generatedFile by remember { mutableStateOf<File?>(null) }
    var gridColumns by remember { mutableStateOf("4") }
    var gridRows by remember { mutableStateOf("2") }
    var slicing by remember { mutableStateOf(false) }
    var slicedFrames by remember { mutableStateOf<List<Uri>>(emptyList()) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("AI SPRITE GENERATOR", color = Color(0xFF9BA6FF), style = MaterialTheme.typography.labelLarge)
        Text("Describe it. Let AI draw it.", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        Text("Generate an actual pixel-art PNG from a text description.", color = Color(0xFFB7B9C5))
        OutlinedTextField(value = serverUrl, onValueChange = { serverUrl = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Backend URL") }, supportingText = { Text("Emulator default: http://10.0.2.2:8000/") }, singleLine = true)
        OutlinedTextField(value = description, onValueChange = { description = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Character description") }, minLines = 3)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = animation, onValueChange = { animation = it }, modifier = Modifier.weight(1f), label = { Text("Animation") }, singleLine = true)
            OutlinedTextField(value = frameCount, onValueChange = { frameCount = it.filter(Char::isDigit).take(2) }, modifier = Modifier.weight(1f), label = { Text("Frames (draft)") }, singleLine = true)
        }
        OutlinedTextField(value = background, onValueChange = { background = if (it.equals("green", true)) "green" else "transparent" }, modifier = Modifier.fillMaxWidth(), label = { Text("Background: transparent or green") }, singleLine = true)
        Button(
            onClick = {
                val normalizedUrl = serverUrl.trim().let { if (it.endsWith("/")) it else "$it/" }
                val count = frameCount.toIntOrNull()?.coerceIn(1, 32) ?: 1
                loading = true
                message = "Sending request to image model…"
                generatedFile = null
                slicedFrames = emptyList()
                scope.launch {
                    try {
                        val response = withContext(Dispatchers.IO) {
                            ApiClient.create(normalizedUrl).generateSprite(
                                SpriteGenerationRequest(
                                    character_description = description,
                                    animation = animation.ifBlank { "idle" },
                                    frame_count = count,
                                    background = background
                                )
                            )
                        }
                        if (!response.isSuccessful) {
                            val detail = response.errorBody()?.string()?.take(500)
                            throw IllegalStateException(detail ?: "Generation failed: HTTP " + response.code())
                        }
                        val bytes = withContext(Dispatchers.IO) { response.body()?.bytes() }
                            ?: throw IllegalStateException("The server returned an empty image.")
                        val file = withContext(Dispatchers.IO) {
                            File(context.cacheDir, "ai_sprite_" + System.currentTimeMillis() + ".png").apply { writeBytes(bytes) }
                        }
                        generatedFile = file
                        message = "AI image generated. This is a draft; exact frame slicing and cleanup are next."
                    } catch (error: Exception) {
                        message = error.message ?: "Could not generate image. Check backend URL and provider configuration."
                    } finally {
                        loading = false
                    }
                }
            },
            enabled = !loading && description.trim().length >= 3,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (loading) CircularProgressIndicator(strokeWidth = 2.dp) else Text("✦  Generate with AI")
        }
        Text(message, color = Color(0xFFB7B9C5))
        generatedFile?.let { file ->
            AsyncImage(model = file, contentDescription = "AI-generated sprite sheet draft", modifier = Modifier.fillMaxWidth().height(280.dp), contentScale = ContentScale.Fit)
            Text("SLICE GRID", color = Color(0xFF9BA6FF))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = gridColumns, onValueChange = { gridColumns = it.filter(Char::isDigit).take(2) }, modifier = Modifier.weight(1f), label = { Text("Columns") })
                OutlinedTextField(value = gridRows, onValueChange = { gridRows = it.filter(Char::isDigit).take(2) }, modifier = Modifier.weight(1f), label = { Text("Rows") })
            }
            Button(onClick = {
                slicing = true
                scope.launch {
                    try {
                        val result = withContext(Dispatchers.IO) { sliceAiSheet(file, gridColumns.toInt(), gridRows.toInt(), context.filesDir) }
                        slicedFrames = result
                        message = "Created " + result.size + " frames."
                    } catch (error: Exception) { message = error.message ?: "Slice failed." }
                    finally { slicing = false }
                }
            }, enabled = !slicing, modifier = Modifier.fillMaxWidth()) { Text(if (slicing) "Slicing…" else "Slice into frames") }
            if (slicedFrames.isNotEmpty()) {
                Text("Frames: " + slicedFrames.size, color = Color(0xFF9BA6FF))
                Button(onClick = { onUseFrames(slicedFrames) }, enabled = hasActiveProject, modifier = Modifier.fillMaxWidth()) { Text("Add frames to Sprite Editor") }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Requires SPRITE_IMAGE_API_KEY on your backend. The key is never stored in this Android app.", color = Color(0xFF858A9B), style = MaterialTheme.typography.bodySmall)
    }
}
