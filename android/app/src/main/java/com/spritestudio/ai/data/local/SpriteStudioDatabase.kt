package com.spritestudio.ai.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [ProjectEntity::class, CharacterEntity::class, EditorSessionEntity::class], version = 3, exportSchema = false)
abstract class SpriteStudioDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun characterDao(): CharacterDao
    abstract fun editorSessionDao(): EditorSessionDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS characters (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, imagePath TEXT NOT NULL, createdAt INTEGER NOT NULL)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS editor_sessions (projectId TEXT NOT NULL PRIMARY KEY, frameUris TEXT NOT NULL, fps INTEGER NOT NULL, columns INTEGER NOT NULL, selectedFrame INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
            }
        }

        @Volatile private var INSTANCE: SpriteStudioDatabase? = null
        fun get(context: Context): SpriteStudioDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SpriteStudioDatabase::class.java,
                    "sprite-studio.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { INSTANCE = it }
            }
    }
}
