package com.spritestudio.ai.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "character_variants",
    indices = [Index(value = ["characterId"])]
)
data class CharacterVariantEntity(
    @PrimaryKey val id: String,
    val characterId: String,
    val name: String,
    val imagePath: String,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
