package com.spritestudio.ai.ui.ai

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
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
import com.spritestudio.ai.data.local.CharacterEntity
import com.spritestudio.ai.data.local.CharacterVariantEntity
import com.spritestudio.ai.ui.characters.CharacterViewModel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import com.spritestudio.ai.data.remote.ApiClient
import com.spritestudio.ai.data.remote.SpriteGenerationRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

private fun spriteGridForCount(count: Int): Pair<Int, Int> {
    val safeCount = count.coerceIn(1, 32)
    val columns = kotlin.math.ceil(kotlin.math.sqrt(safeCount * 4.0 / 3.0)).toInt().coerceAtLeast(1)
    return columns to kotlin.math.ceil(safeCount / columns.toDouble()).toInt()
}


@Composable
fun AiSpriteGeneratorScreen(
    hasActiveProject: Boolean,
    savedCharacters: List<CharacterEntity> = emptyList(),
    characterViewModel: CharacterViewModel? = null,
    onUseFrames: (List<Uri>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backendPreferences = remember { context.getSharedPreferences("ai_draw_preferences", android.content.Context.MODE_PRIVATE) }
    var serverUrl by remember { mutableStateOf((backendPreferences.getString("server_url", null) ?: "https://sprite-studio-backend-nixi.onrender.com/").let { saved -> if (saved.contains("10.0.2.2")) "https://sprite-studio-backend-nixi.onrender.com/" else saved }) }
    var description by remember { mutableStateOf("A young xianxia sword cultivator, long dark hair, deep-sea-blue robe with silver trim, holding a spirit sword") }
    var animation by remember { mutableStateOf("idle") }
    val motionPresets = listOf(
        "Idle" to "idle: subtle breathing and gentle hair or cloth movement, keep the character centered",
        "Walk down" to "walk down: 8 distinct sequential walking poses facing toward the camera, loopable",
        "Walk up" to "walk up: 8 distinct sequential walking poses facing away from the camera, loopable",
        "Walk left" to "walk left: 8 distinct sequential walking poses facing left, loopable",
        "Walk right" to "walk right: 8 distinct sequential walking poses facing right, loopable",
        "Run" to "run left: 6 distinct sequential running poses facing left, loopable",
        "Attack" to "attack: 5 sequential readable sword attack poses with consistent character proportions",
        "Hurt" to "hurt: 3 sequential reaction poses, preserve the same character design",
        "Meditate" to "meditation: 4 calm seated poses with a subtle aura matching the outfit"
    )
    var frameCount by remember { mutableStateOf("8") }
    var frameWidth by remember { mutableStateOf("64") }
    var frameHeight by remember { mutableStateOf("64") }
    var pixelStyle by remember { mutableStateOf("16-bit pixel art") }
    var background by remember { mutableStateOf("transparent") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Choose a saved character profile or add a reference image.") }
    var generatedFile by remember { mutableStateOf<File?>(null) }
    var referenceUri by remember { mutableStateOf<Uri?>(null) }
    var analyzingReference by remember { mutableStateOf(false) }
    val promptsByReference = remember { mutableStateMapOf<String, String>() }
    val profilePreferences = remember { context.getSharedPreferences("ai_draw_preferences", android.content.Context.MODE_PRIVATE) }
    var selectedCharacterId by remember { mutableStateOf(profilePreferences.getString("selected_character_id", null)) }
    var profileMenuExpanded by remember { mutableStateOf(false) }
    var variantMenuExpanded by remember { mutableStateOf(false) }
    var selectedVariantId by remember { mutableStateOf(profilePreferences.getString("selected_variant_id", null)) }
    val selectedCharacter = savedCharacters.firstOrNull { it.id == selectedCharacterId }
    val variantsFlow = remember(selectedCharacterId, characterViewModel) { if (selectedCharacterId != null && characterViewModel != null) characterViewModel.observeVariants(selectedCharacterId!!) else flowOf(emptyList()) }
    val savedVariantsState by variantsFlow.map { it as List<CharacterVariantEntity>? }.collectAsState(initial = null)
    val savedVariants = savedVariantsState.orEmpty()
    val selectedVariant = savedVariants.firstOrNull { it.id == selectedVariantId }
    var gridColumns by remember { mutableStateOf("4") }
    var gridRows by remember { mutableStateOf("2") }
    var slicing by remember { mutableStateOf(false) }
    var slicedFrames by remember { mutableStateOf<List<Uri>>(emptyList()) }
    val referencePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) { }
            referenceUri = uri
            description = promptsByReference[uri.toString()] ?: description
            selectedCharacterId = null
            selectedVariantId = null
            profilePreferences.edit().remove("selected_character_id").remove("selected_variant_id").apply()
            message = "Reference image selected. The image will be sent to the configured image provider."
        }
    }

    LaunchedEffect(savedCharacters) {
        val savedProfile = savedCharacters.firstOrNull { it.id == selectedCharacterId }
        if (savedProfile != null && referenceUri == null) {
            description = listOf(
                savedProfile.description,
                savedProfile.outfit,
                if (savedProfile.palette.isNotBlank()) "Color palette: ${savedProfile.palette}" else ""
            ).filter { it.isNotBlank() }.joinToString(". ")
            referenceUri = Uri.fromFile(File(savedProfile.imagePath))
            message = "Restored character profile: ${savedProfile.name}."
        } else if (selectedCharacterId != null && savedCharacters.isNotEmpty() && savedProfile == null) {
            selectedCharacterId = null
            selectedVariantId = null
            profilePreferences.edit().remove("selected_character_id").remove("selected_variant_id").apply()
        }
    }

    LaunchedEffect(savedVariants, selectedCharacterId) {
        val chosen = savedVariants.firstOrNull { it.id == selectedVariantId }
        if (chosen != null) referenceUri = Uri.fromFile(File(chosen.imagePath))
        else if (savedVariantsState != null && selectedVariantId != null) {
            selectedVariantId = null
            profilePreferences.edit().remove("selected_variant_id").apply()
            selectedCharacter?.let { referenceUri = Uri.fromFile(File(it.imagePath)) }
            message = "Saved variant is no longer available. Restored the base character design."
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("AI SPRITE GENERATOR", color = Color(0xFF9BA6FF), style = MaterialTheme.typography.labelLarge)
        Text("Describe it. Let AI draw it.", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        Text("Generate a pixel-art PNG, optionally guided by a saved character profile.", color = Color(0xFFB7B9C5))
        if (savedCharacters.isNotEmpty()) {
            Box {
                OutlinedButton(onClick = { profileMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(savedCharacters.firstOrNull { it.id == selectedCharacterId }?.name ?: "Use saved character profile")
                }
                DropdownMenu(expanded = profileMenuExpanded, onDismissRequest = { profileMenuExpanded = false }) {
                    savedCharacters.forEach { character ->
                        DropdownMenuItem(text = { Text(character.name) }, onClick = {
                            selectedCharacterId = character.id
                            selectedVariantId = null
                            profilePreferences.edit().putString("selected_character_id", character.id).remove("selected_variant_id").apply()
                            description = listOf(character.description, character.outfit, if (character.palette.isNotBlank()) "Color palette: ${character.palette}" else "").filter { it.isNotBlank() }.joinToString(". ")
                            referenceUri = Uri.fromFile(File(character.imagePath))
                            profileMenuExpanded = false
                            message = "Loaded ${character.name}: design notes and reference image are ready."
                        })
                    }
                }
            }
        }
        if (selectedCharacter != null && savedVariants.isNotEmpty()) {
            Box {
                OutlinedButton(onClick = { variantMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(selectedVariant?.name ?: "Base design · " + selectedCharacter.name)
                }
                DropdownMenu(expanded = variantMenuExpanded, onDismissRequest = { variantMenuExpanded = false }) {
                    DropdownMenuItem(text = { Text("Base design · " + selectedCharacter.name) }, onClick = {
                        selectedVariantId = null
                        profilePreferences.edit().remove("selected_variant_id").apply()
                        description = listOf(selectedCharacter.description, selectedCharacter.outfit, if (selectedCharacter.palette.isNotBlank()) "Color palette: " + selectedCharacter.palette else "").filter { it.isNotBlank() }.joinToString(". ")
                        referenceUri = Uri.fromFile(File(selectedCharacter.imagePath))
                        variantMenuExpanded = false
                        message = "Using the base character design."
                    })
                    savedVariants.forEach { variant ->
                        DropdownMenuItem(text = { Text(variant.name) }, onClick = {
                            selectedVariantId = variant.id
                            profilePreferences.edit().putString("selected_variant_id", variant.id).apply()
                            description = listOf(selectedCharacter.description, variant.name, variant.notes, if (selectedCharacter.palette.isNotBlank()) "Color palette: " + selectedCharacter.palette else "").filter { it.isNotBlank() }.joinToString(". ")
                            referenceUri = Uri.fromFile(File(variant.imagePath))
                            variantMenuExpanded = false
                            message = "Using design variant: " + variant.name + "."
                        })
                    }
                }
            }
            Text("The selected variant image is used as the visual reference for generation.", color = Color(0xFFB7B9C5), style = MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(value = serverUrl, onValueChange = { serverUrl = it; backendPreferences.edit().putString("server_url", it).apply() }, modifier = Modifier.fillMaxWidth(), label = { Text("Backend URL") }, supportingText = { Text("Cloud backend: https://sprite-studio-backend-nixi.onrender.com/") }, singleLine = true)
        OutlinedTextField(value = description, onValueChange = { value -> description = value; referenceUri?.let { promptsByReference[it.toString()] = value } }, modifier = Modifier.fillMaxWidth(), label = { Text(if (referenceUri == null) "Character description" else "Prompt for this reference image (editable)") }, minLines = 4)
        OutlinedButton(onClick = { referencePicker.launch(arrayOf("image/png", "image/jpeg", "image/webp")) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (referenceUri == null) "＋ Choose character reference image" else "Change character reference image")
        }
        referenceUri?.let { uri ->
            AsyncImage(model = uri, contentDescription = "Selected character reference", modifier = Modifier.fillMaxWidth().height(220.dp), contentScale = ContentScale.Fit)
            OutlinedButton(
                onClick = {
                    analyzingReference = true
                    message = "Analyzing this image and drafting its own prompt…"
                    scope.launch {
                        try {
                            val bytes = withContext(Dispatchers.IO) {
                                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                    ?: error("Could not read the selected reference image.")
                            }
                            require(bytes.size <= 10 * 1024 * 1024) { "Reference image must be 10 MB or smaller." }
                            val mime = context.contentResolver.getType(uri) ?: "image/png"
                            val part = MultipartBody.Part.createFormData(
                                "image",
                                "reference-image",
                                bytes.toRequestBody(mime.toMediaTypeOrNull())
                            )
                            val response = withContext(Dispatchers.IO) {
                                ApiClient.create(serverUrl.trim().let { if (it.endsWith("/")) it else "$it/" })
                                    .analyzeReferenceImage(part)
                            }
                            if (!response.isSuccessful) {
                                throw IllegalStateException(response.errorBody()?.string()?.take(500) ?: "Image analysis failed: HTTP " + response.code())
                            }
                            val prompt = response.body()?.prompt?.takeIf { it.isNotBlank() }
                                ?: error("The vision model returned an empty prompt.")
                            description = prompt
                            promptsByReference[uri.toString()] = prompt
                            message = "Prompt created from this image. You can edit it before generating."
                        } catch (error: Exception) {
                            message = error.message ?: "Could not analyze this image."
                        } finally {
                            analyzingReference = false
                        }
                    }
                },
                enabled = !analyzingReference,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (analyzingReference) CircularProgressIndicator(strokeWidth = 2.dp)
                else Text("✧ Analyze image → write prompt")
            }
            Text("Each selected image keeps its own editable prompt. Analysis uses Cloudflare Workers AI and its free daily quota is limited.", color = Color(0xFF858A9B), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = {
                referenceUri = null
                selectedCharacterId = null
                selectedVariantId = null
                profilePreferences.edit().remove("selected_character_id").remove("selected_variant_id").apply()
            }) { Text("Remove reference image") }
        }
        Text("ANIMATION PRESETS", color = Color(0xFF9BA6FF), style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            motionPresets.forEach { (label, prompt) ->
                FilterChip(selected = animation == prompt || (label == "Idle" && animation == "idle"), onClick = {
                    animation = prompt
                    val presetFrames = when (label) {
                        "Walk down", "Walk up", "Walk left", "Walk right" -> 8
                        "Run" -> 6
                        "Attack" -> 5
                        "Hurt" -> 3
                        "Meditate" -> 4
                        else -> 8
                    }
                    frameCount = presetFrames.toString()
                    val (columns, rows) = spriteGridForCount(presetFrames)
                    gridColumns = columns.toString()
                    gridRows = rows.toString()
                }, label = { Text(label) })
            }
        }
        OutlinedTextField(value = animation, onValueChange = { animation = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Animation instruction (editable)") }, minLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = frameCount, onValueChange = {
                frameCount = it.filter(Char::isDigit).take(2)
                it.filter(Char::isDigit).toIntOrNull()?.takeIf { n -> n in 1..32 }?.let { n ->
                    val (columns, rows) = spriteGridForCount(n)
                    gridColumns = columns.toString()
                    gridRows = rows.toString()
                }
            }, modifier = Modifier.weight(1f), label = { Text("Frames (draft)") }, singleLine = true)
            OutlinedTextField(value = frameWidth, onValueChange = { frameWidth = it.filter(Char::isDigit).take(3) }, modifier = Modifier.weight(1f), label = { Text("Cell width") }, singleLine = true)
            OutlinedTextField(value = frameHeight, onValueChange = { frameHeight = it.filter(Char::isDigit).take(3) }, modifier = Modifier.weight(1f), label = { Text("Cell height") }, singleLine = true)
        }
        OutlinedTextField(value = pixelStyle, onValueChange = { pixelStyle = it.take(100) }, modifier = Modifier.fillMaxWidth(), label = { Text("Art style") }, singleLine = true)
        OutlinedTextField(value = background, onValueChange = { background = if (it.equals("green", true)) "green" else "transparent" }, modifier = Modifier.fillMaxWidth(), label = { Text("Background: transparent or green") }, singleLine = true)
        Button(
            onClick = {
                val normalizedUrl = serverUrl.trim().let { if (it.endsWith("/")) it else "$it/" }
                val count = frameCount.toIntOrNull()?.coerceIn(1, 32) ?: 1
                val cellWidth = frameWidth.toIntOrNull()?.coerceIn(8, 256) ?: 64
                val cellHeight = frameHeight.toIntOrNull()?.coerceIn(8, 256) ?: 64
                loading = true
                message = "Sending request to image model…"
                generatedFile = null
                slicedFrames = emptyList()
                scope.launch {
                    try {
                        val api = ApiClient.create(normalizedUrl)
                        val response = withContext(Dispatchers.IO) {
                            val ref = referenceUri
                            if (ref == null) {
                                api.generateSprite(SpriteGenerationRequest(
                                    character_description = description,
                                    animation = animation.ifBlank { "idle" },
                                    frame_count = count,
                                    frame_width = cellWidth,
                                    frame_height = cellHeight,
                                    style = pixelStyle.ifBlank { "16-bit pixel art" },
                                    background = background
                                ))
                            } else {
                                val bytes = context.contentResolver.openInputStream(ref)?.use { it.readBytes() }
                                    ?: error("Could not read the selected reference image.")
                                require(bytes.size <= 10 * 1024 * 1024) { "Reference image must be 10 MB or smaller." }
                                val mime = context.contentResolver.getType(ref) ?: when (ref.lastPathSegment?.substringAfterLast('.', "")?.lowercase()) {
                                    "jpg", "jpeg" -> "image/jpeg"
                                    "webp" -> "image/webp"
                                    else -> "image/png"
                                }
                                val imageBody = bytes.toRequestBody(mime.toMediaTypeOrNull())
                                val imagePart = MultipartBody.Part.createFormData("image", "character-reference", imageBody)
                                api.generateSpriteWithReference(
                                    imagePart,
                                    description.toRequestBody("text/plain".toMediaTypeOrNull()),
                                    (animation.ifBlank { "idle" }).toRequestBody("text/plain".toMediaTypeOrNull()),
                                    count.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
                                    background.toRequestBody("text/plain".toMediaTypeOrNull()),
                                    cellWidth.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
                                    cellHeight.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
                                    pixelStyle.toRequestBody("text/plain".toMediaTypeOrNull())
                                )
                            }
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
                        message = if (referenceUri == null) "AI image generated. Review the draft before slicing." else "Reference-guided image generated. Review identity and outfit consistency before slicing."
                    } catch (error: Exception) {
                        val detail = error.message.orEmpty()
                        message = if (detail.contains("10.0.2.2") || detail.contains("Failed to connect") || detail.contains("failed to connect")) {
                            "Cannot reach the cloud backend. Check your internet connection and confirm the Backend URL is https://sprite-studio-backend-nixi.onrender.com/."
                        } else detail.ifBlank { "Could not generate image. Check backend URL and provider configuration." }
                    } finally {
                        loading = false
                    }
                }
            },
            enabled = !loading && description.trim().length >= 3,
            modifier = Modifier.fillMaxWidth()
        ) { if (loading) CircularProgressIndicator(strokeWidth = 2.dp) else Text("✦  Generate with AI") }
        Text(message, color = Color(0xFFB7B9C5))
        generatedFile?.let { file ->
            AsyncImage(model = file, contentDescription = "AI-generated sprite sheet draft", modifier = Modifier.fillMaxWidth().height(280.dp), contentScale = ContentScale.Fit)
            Text("SLICE GRID", color = Color(0xFF9BA6FF))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = gridColumns, onValueChange = { gridColumns = it.filter(Char::isDigit).take(2) }, modifier = Modifier.weight(1f), label = { Text("Columns") })
                OutlinedTextField(value = gridRows, onValueChange = { gridRows = it.filter(Char::isDigit).take(2) }, modifier = Modifier.weight(1f), label = { Text("Rows") })
            }
            Button(onClick = {
                val columns = gridColumns.toIntOrNull()
                val rows = gridRows.toIntOrNull()
                if (columns == null || rows == null || columns !in 1..32 || rows !in 1..32) {
                    message = "Rows and columns must each be between 1 and 32."
                    return@Button
                }
                slicing = true
                scope.launch {
                    try {
                        val result = withContext(Dispatchers.IO) { sliceAiSheet(file, columns, rows, context.filesDir) }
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
        Text("Image generation uses Cloudflare Workers AI. Configure CLOUDFLARE_ACCOUNT_ID and CLOUDFLARE_API_TOKEN in Render. The free quota is limited; generation may pause when it is used up. Reference images are uploaded only when you select one.", color = Color(0xFF858A9B), style = MaterialTheme.typography.bodySmall)
    }
}
