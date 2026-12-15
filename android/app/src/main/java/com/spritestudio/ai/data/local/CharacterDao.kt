package com.spritestudio.ai.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CharacterDao {
    @Query("SELECT * FROM characters ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CharacterEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(character: CharacterEntity)

    @Query("DELETE FROM characters WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM character_variants WHERE characterId = :characterId ORDER BY createdAt DESC")
    fun observeVariants(characterId: String): Flow<List<CharacterVariantEntity>>

    @Query("SELECT * FROM character_variants WHERE characterId = :characterId")
    suspend fun getVariants(characterId: String): List<CharacterVariantEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVariant(variant: CharacterVariantEntity)

    @Query("DELETE FROM character_variants WHERE id = :variantId")
    suspend fun deleteVariant(variantId: String)

    @Query("DELETE FROM character_variants WHERE characterId = :characterId")
    suspend fun deleteVariantsForCharacter(characterId: String)
}
