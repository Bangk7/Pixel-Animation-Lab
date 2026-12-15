package com.spritestudio.ai.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface EditorSessionDao {
    @Query("SELECT * FROM editor_sessions WHERE projectId = :projectId LIMIT 1")
    suspend fun get(projectId: String): EditorSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: EditorSessionEntity)

    @Query("DELETE FROM editor_sessions WHERE projectId = :projectId")
    suspend fun delete(projectId: String)
}
