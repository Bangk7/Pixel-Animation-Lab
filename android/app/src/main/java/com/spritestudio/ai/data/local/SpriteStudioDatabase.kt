package com.spritestudio.ai.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [ProjectEntity::class], version = 1, exportSchema = false)
abstract class SpriteStudioDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao

    companion object {
        @Volatile private var INSTANCE: SpriteStudioDatabase? = null
        fun get(context: Context): SpriteStudioDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SpriteStudioDatabase::class.java,
                    "sprite-studio.db"
                ).build().also { INSTANCE = it }
            }
    }
}
