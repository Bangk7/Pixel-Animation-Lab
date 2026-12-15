package com.spritestudio.ai.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "editor_sessions")
data class EditorSessionEntity(
    @PrimaryKey val projectId: String,
    val frameUris: String,
    val fps: Int,
    val columns: Int,
    val selectedFrame: Int,
    val updatedAt: Long = System.currentTimeMillis()
)
