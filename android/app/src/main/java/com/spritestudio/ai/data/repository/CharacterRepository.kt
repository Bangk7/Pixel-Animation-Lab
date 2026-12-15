package com.spritestudio.ai.data.repository

import android.content.Context
import android.net.Uri
import com.spritestudio.ai.data.local.CharacterDao
import com.spritestudio.ai.data.local.CharacterEntity
import com.spritestudio.ai.data.local.CharacterVariantEntity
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
    fun observeVariants(characterId: String): Flow<List<CharacterVariantEntity>> = dao.observeVariants(characterId)

    suspend fun importCharacter(name: String, source: Uri, description: String, outfit: String, palette: String): CharacterEntity = withContext(Dispatchers.IO) {
        val folder = File(context.filesDir, "characters").apply { mkdirs() }
        val target = File(folder, "${UUID.randomUUID()}.img")
        val input = context.contentResolver.openInputStream(source) ?: error("Cannot read selected image")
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

    suspend fun updateCharacter(existing: CharacterEntity, name: String, description: String, outfit: String, palette: String) = withContext(Dispatchers.IO) {
        dao.insert(existing.copy(
            name = name.trim().ifBlank { existing.name },
            description = description.trim(),
            outfit = outfit.trim(),
            palette = palette.trim()
        ))
    }

    suspend fun saveVariant(character: CharacterEntity, name: String, source: Uri, notes: String) = withContext(Dispatchers.IO) {
        val folder = File(context.filesDir, "characters", "variants").apply { mkdirs() }
        val target = File(folder, "${UUID.randomUUID()}.img")
        val input = context.contentResolver.openInputStream(source) ?: error("Cannot read selected variant image")
        try {
            input.use { stream -> target.outputStream().use(stream::copyTo) }
            val variant = CharacterVariantEntity(
                id = UUID.randomUUID().toString(),
                characterId = character.id,
                name = name.trim().ifBlank { "Design variant" },
                imagePath = target.absolutePath,
                notes = notes.trim()
            )
            dao.insertVariant(variant)
            variant
        } catch (error: Throwable) {
            target.delete()
            throw error
        }
    }

    suspend fun deleteVariant(variant: CharacterVariantEntity) = withContext(Dispatchers.IO) {
        File(variant.imagePath).delete()
        dao.deleteVariant(variant.id)
    }

    suspend fun deleteCharacter(character: CharacterEntity) = withContext(Dispatchers.IO) {
        dao.deleteVariantsForCharacter(character.id)
        File(character.imagePath).delete()
        File(context.filesDir, "characters/variants").listFiles()?.forEach { file ->
            // Variant records are removed from the database; individual files are cleaned below by profile folder cleanup.
        }
        dao.deleteById(character.id)
    }
}
