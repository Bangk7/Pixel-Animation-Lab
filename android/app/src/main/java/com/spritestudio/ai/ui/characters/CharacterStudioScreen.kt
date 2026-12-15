package com.spritestudio.ai.ui.characters

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.spritestudio.ai.data.remote.ApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import coil.compose.AsyncImage
import com.spritestudio.ai.data.local.CharacterEntity
import com.spritestudio.ai.data.local.CharacterVariantEntity

@Composable
fun CharacterStudioScreen(vm: CharacterViewModel) {
    val characters by vm.characters.collectAsState()
    var characterName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var outfit by remember { mutableStateOf("") }
    var palette by remember { mutableStateOf("") }
    var pendingUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var editingCharacter by remember { mutableStateOf<CharacterEntity?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    fun clearForm() {
        characterName = ""; description = ""; outfit = ""; palette = ""
        pendingUri = null; editingCharacter = null
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        pendingUri = uri
        if (uri != null && characterName.isBlank()) characterName = "Character ${characters.size + 1}"
    }

    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("CHARACTER STUDIO", color = Color(0xFF9BA6FF), fontSize = 12.sp)
        Text("Character designer", color = Color.White, style = MaterialTheme.typography.headlineMedium)
        Text("Save a visual identity and keep alternate looks as reusable variants.", color = Color(0xFFB7B9C5))
        Text(if (editingCharacter == null) "NEW CHARACTER PROFILE" else "EDITING: ${editingCharacter?.name}", color = Color(0xFF9BA6FF), fontSize = 12.sp)
        OutlinedTextField(value = characterName, onValueChange = { characterName = it }, label = { Text("Character name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Appearance / identity") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        OutlinedTextField(value = outfit, onValueChange = { outfit = it }, label = { Text("Outfit and accessories") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        OutlinedTextField(value = palette, onValueChange = { palette = it }, label = { Text("Color palette") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        if (editingCharacter == null) {
            Button(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) { Text("Choose character reference image") }
            pendingUri?.let { uri -> AsyncImage(model = uri, contentDescription = "Selected character preview", modifier = Modifier.fillMaxWidth().height(160.dp)) }
        } else Text("The saved reference image will be kept while you update these design notes.", color = Color(0xFFB7B9C5), fontSize = 12.sp)

        if (pendingUri != null || editingCharacter != null) {
            Button(onClick = {
                errorMessage = null; statusMessage = null
                val current = editingCharacter
                if (current != null) {
                    statusMessage = "Saving profile changes…"
                    vm.updateCharacter(current, characterName, description, outfit, palette,
                        { errorMessage = it; statusMessage = null },
                        { statusMessage = "Profile update saved." })
                } else pendingUri?.let { uri ->
                    statusMessage = "Saving character profile…"
                    vm.importCharacter(characterName, uri, description, outfit, palette,
                        { errorMessage = it; statusMessage = null },
                        { statusMessage = "Character profile saved." })
                }
                clearForm()
            }, modifier = Modifier.fillMaxWidth()) { Text(if (editingCharacter == null) "Save character profile" else "Save changes") }
        }
        if (editingCharacter != null) OutlinedButton(onClick = { clearForm(); statusMessage = "Edit cancelled." }, modifier = Modifier.fillMaxWidth()) { Text("Cancel editing") }
        errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        statusMessage?.let { Text(it, color = Color(0xFF9BA6FF)) }
        Text("SAVED PROFILES · ${characters.size}", color = Color(0xFF9BA6FF), fontSize = 12.sp)
        if (characters.isEmpty()) Text("No character profiles yet.", color = Color(0xFFB7B9C5))
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(characters, key = { it.id }) { character ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CharacterCard(character,
                        onEdit = {
                            editingCharacter = character; characterName = character.name
                            description = character.description; outfit = character.outfit; palette = character.palette
                            pendingUri = null; errorMessage = null; statusMessage = null
                        },
                        onDelete = { vm.deleteCharacter(character); if (editingCharacter?.id == character.id) clearForm() })
                    CharacterVariantsSection(vm, character)
                }
            }
        }
    }
}

@Composable
private fun CharacterVariantsSection(vm: CharacterViewModel, character: CharacterEntity) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val variants by vm.observeVariants(character.id).collectAsState(initial = emptyList())
    var variantName by remember(character.id) { mutableStateOf("") }
    var variantNotes by remember(character.id) { mutableStateOf("") }
    var pendingVariantUri by remember(character.id) { mutableStateOf<android.net.Uri?>(null) }
    var message by remember(character.id) { mutableStateOf<String?>(null) }
    var aiPrompt by remember(character.id) { mutableStateOf("") }
    var batchCount by remember(character.id) { mutableIntStateOf(3) }
    var batchProgress by remember(character.id) { mutableStateOf("") }
    var serverUrl by remember(character.id) { mutableStateOf("http://10.0.2.2:8000/") }
    var generating by remember(character.id) { mutableStateOf(false) }
    var previewVariant by remember(character.id) { mutableStateOf<CharacterVariantEntity?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { pendingVariantUri = it }

    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF191D29))) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("DESIGN VARIANTS · ${variants.size}", color = Color(0xFF9BA6FF), fontSize = 11.sp)
            if (variants.isEmpty()) Text("No alternate designs saved.", color = Color(0xFFB7B9C5), fontSize = 12.sp)
            variants.forEach { variant -> VariantRow(variant, onPreview = { previewVariant = variant }, onDelete = { vm.deleteVariant(variant) }) }
            Text("AI OUTFIT DESIGN", color = Color(0xFF9BA6FF), fontSize = 11.sp)
            Text("Generate a new look using the original character image as reference. The saved base profile will not be changed.", color = Color(0xFFB7B9C5), fontSize = 12.sp)
            OutlinedTextField(value = aiPrompt, onValueChange = { aiPrompt = it.take(1000) }, label = { Text("Describe the new outfit / appearance") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            Text("NUMBER OF DESIGNS: $batchCount", color = Color(0xFFB7B9C5), fontSize = 12.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..4).forEach { count ->
                    FilterChip(selected = batchCount == count, onClick = { batchCount = count }, label = { Text("$count") }, enabled = !generating)
                }
            }
            OutlinedTextField(value = serverUrl, onValueChange = { serverUrl = it.trim() }, label = { Text("AI backend URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Button(
                onClick = {
                    val prompt = aiPrompt.trim()
                    val normalizedUrl = serverUrl.trim().let { if (it.endsWith("/")) it else "$it/" }
                    generating = true
                    generating = true
                    batchProgress = ""
                    message = "Preparing $batchCount design variations…"
                    scope.launch {
                        val savedFiles = mutableListOf<File>()
                        var savedCount = 0
                        try {
                            val source = File(character.imagePath)
                            require(source.exists()) { "Original character reference image is missing." }
                            val referenceBytes = withContext(Dispatchers.IO) { source.readBytes() }
                            require(referenceBytes.isNotEmpty() && referenceBytes.size <= 10 * 1024 * 1024) { "Reference image must be between 1 byte and 10 MB." }
                            val mime = when {
                                referenceBytes.size >= 12 && String(referenceBytes, 0, 4, Charsets.US_ASCII) == "RIFF" && String(referenceBytes, 8, 4, Charsets.US_ASCII) == "WEBP" -> "image/webp"
                                referenceBytes.size >= 3 && referenceBytes[0] == 0xFF.toByte() && referenceBytes[1] == 0xD8.toByte() && referenceBytes[2] == 0xFF.toByte() -> "image/jpeg"
                                else -> "image/png"
                            }
                            val api = ApiClient.create(normalizedUrl)
                            for (index in 1..batchCount) {
                                batchProgress = "Generating design $index of $batchCount…"
                                message = batchProgress
                                val imageBytes = withContext(Dispatchers.IO) {
                                    val imagePart = MultipartBody.Part.createFormData("image", source.name, referenceBytes.toRequestBody(mime.toMediaTypeOrNull()))
                                    val identity = buildString {
                                        append("CHARACTER IDENTITY: ")
                                        append(character.description.ifBlank { character.name })
                                        if (character.outfit.isNotBlank()) append(". Base outfit reference: ${character.outfit}")
                                        if (character.palette.isNotBlank()) append(". Preserve palette identity where compatible: ${character.palette}")
                                        append(". DESIGN CHANGE REQUEST: ")
                                        append(prompt)
                                        append(". Create design variation number $index of $batchCount with a distinct interpretation while following the same request. Keep the same character identity, face, hairstyle, hair color, body proportions, and recognizable features. Change only outfit/design details. One centered full-body character, no text, no watermark.")
                                    }
                                    val response = api.generateSpriteWithReference(
                                        imagePart,
                                        identity.toRequestBody("text/plain".toMediaTypeOrNull()),
                                        "single full-body character design concept".toRequestBody("text/plain".toMediaTypeOrNull()),
                                        "1".toRequestBody("text/plain".toMediaTypeOrNull()),
                                        "transparent".toRequestBody("text/plain".toMediaTypeOrNull()),
                                        "512".toRequestBody("text/plain".toMediaTypeOrNull()),
                                        "512".toRequestBody("text/plain".toMediaTypeOrNull()),
                                        "16-bit pixel art".toRequestBody("text/plain".toMediaTypeOrNull())
                                    )
                                    if (!response.isSuccessful) {
                                        val detail = response.errorBody()?.string()?.take(300)
                                        error(detail ?: "AI generation failed: HTTP ${response.code()}")
                                    }
                                    response.body()?.bytes() ?: error("AI returned an empty image for design $index.")
                                }
                                val generated = withContext(Dispatchers.IO) {
                                    File(context.cacheDir, "character_variant_${System.currentTimeMillis()}_$index.png").apply { writeBytes(imageBytes) }
                                }
                                savedFiles += generated
                                vm.saveVariantNow(
                                    character,
                                    "${prompt.take(34).ifBlank { "AI outfit" }} #$index",
                                    android.net.Uri.fromFile(generated),
                                    "$prompt · Design $index of $batchCount"
                                )
                                savedCount++
                                generated.delete()
                            }
                            aiPrompt = ""
                            message = "Saved $savedCount of $batchCount design variants. Original character profile is unchanged."
                        } catch (error: Exception) {
                            message = if (savedCount > 0) {
                                "Saved $savedCount of $batchCount variants; stopped after an error: ${error.message ?: "unknown error"}"
                            } else {
                                error.message ?: "Could not generate designs. Check backend URL and image-provider configuration."
                            }
                        } finally {
                            savedFiles.forEach { it.delete() }
                            batchProgress = ""
                            generating = false
                        }
                    }
                },
                enabled = !generating && aiPrompt.trim().length >= 3,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (generating) CircularProgressIndicator(strokeWidth = 2.dp) else Text("✦ Generate $batchCount outfit variants")
            }
            OutlinedTextField(value = variantName, onValueChange = { variantName = it }, label = { Text("Variant name (e.g. Battle outfit)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = variantNotes, onValueChange = { variantNotes = it }, label = { Text("Variant notes (optional)") }, modifier = Modifier.fillMaxWidth(), minLines = 1)
            OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) { Text(if (pendingVariantUri == null) "Choose variant image" else "Change variant image") }
            pendingVariantUri?.let { uri ->
                AsyncImage(model = uri, contentDescription = "Variant preview", modifier = Modifier.fillMaxWidth().height(110.dp))
                Button(onClick = {
                    vm.saveVariant(character, variantName, uri, variantNotes,
                        { message = it },
                        { variantName = ""; variantNotes = ""; pendingVariantUri = null; message = "Variant saved." })
                }, modifier = Modifier.fillMaxWidth()) { Text("Save design variant") }
            }
            if (batchProgress.isNotBlank()) LinearProgressIndicator(Modifier.fillMaxWidth())
            message?.let { Text(it, color = Color(0xFF9BA6FF), fontSize = 12.sp) }
        }
    }
    previewVariant?.let { variant ->
        AlertDialog(
            onDismissRequest = { previewVariant = null },
            title = { Text("Compare character design") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("BASE DESIGN", style = MaterialTheme.typography.labelSmall)
                            AsyncImage(model = File(character.imagePath), contentDescription = "Original character design", modifier = Modifier.fillMaxWidth().height(150.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text("VARIANT", style = MaterialTheme.typography.labelSmall)
                            AsyncImage(model = File(variant.imagePath), contentDescription = variant.name, modifier = Modifier.fillMaxWidth().height(150.dp))
                        }
                    }
                    Text(variant.name, style = MaterialTheme.typography.titleMedium)
                    if (variant.notes.isNotBlank()) Text(variant.notes, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { previewVariant = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun VariantRow(variant: CharacterVariantEntity, onPreview: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AsyncImage(model = java.io.File(variant.imagePath), contentDescription = variant.name, modifier = Modifier.size(64.dp).clickable(onClick = onPreview))
        Column(Modifier.weight(1f)) {
            Text(variant.name, color = Color.White)
            if (variant.notes.isNotBlank()) Text(variant.notes, color = Color(0xFFB7B9C5), fontSize = 11.sp)
            TextButton(onClick = onDelete) { Text("Delete variant") }
        }
    }
}

@Composable
private fun CharacterCard(character: CharacterEntity, onEdit: () -> Unit, onDelete: () -> Unit) {
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF222532))) {
        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AsyncImage(model = java.io.File(character.imagePath), contentDescription = character.name, modifier = Modifier.size(76.dp))
            Column(Modifier.weight(1f)) {
                Text(character.name, color = Color.White)
                if (character.description.isNotBlank()) Text(character.description, color = Color(0xFFB7B9C5), fontSize = 12.sp)
                if (character.outfit.isNotBlank()) Text("Outfit: ${character.outfit}", color = Color(0xFFB7B9C5), fontSize = 12.sp)
                if (character.palette.isNotBlank()) Text("Palette: ${character.palette}", color = Color(0xFFB7B9C5), fontSize = 12.sp)
                Row { TextButton(onClick = onEdit) { Text("Edit") }; TextButton(onClick = onDelete) { Text("Delete") } }
            }
        }
    }
}
