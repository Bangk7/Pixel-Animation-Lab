package com.spritestudio.ai.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "characters")
data class CharacterEntity(
    @PrimaryKey val id: String,
    val name: String,
    val imagePath: String,
    val createdAt: Long = System.currentTimeMillis()
)
