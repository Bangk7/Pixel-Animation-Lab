package com.spritestudio.ai.data.repository

import android.content.Context
import android.net.Uri
import com.spritestudio.ai.data.local.CharacterDao
import com.spritestudio.ai.data.local.CharacterEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class CharacterRepository(
    private val context: Context,
    private val dao: CharacterDao
) {
    fun observeCharacters(): Flow<List<CharacterEntity>> = dao.observeAll()

    suspend fun importCharacter(
        name: String,
        source: Uri,
        description: String,
        outfit: String,
        palette: String
    ): CharacterEntity = withContext(Dispatchers.IO) {
        val folder = File(context.filesDir, "characters").apply { mkdirs() }
        val target = File(folder, "${UUID.randomUUID()}.img")
        val input = context.contentResolver.openInputStream(source)
            ?: error("Cannot read selected image")
        input.use { stream -> target.outputStream().use(stream::copyTo) }
        val character = CharacterEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "New character" },
            imagePath = target.absolutePath,
            description = description.trim(),
            outfit = outfit.trim(),
            palette = palette.trim()
        )
        dao.insert(character)
        character
    }

    suspend fun updateCharacter(
        existing: CharacterEntity,
        name: String,
        description: String,
        outfit: String,
        palette: String
    ) = withContext(Dispatchers.IO) {
        dao.insert(existing.copy(
            name = name.trim().ifBlank { existing.name },
            description = description.trim(),
            outfit = outfit.trim(),
            palette = palette.trim()
        ))
    }

    suspend fun deleteCharacter(character: CharacterEntity) = withContext(Dispatchers.IO) {
        File(character.imagePath).delete()
        dao.deleteById(character.id)
    }
}
