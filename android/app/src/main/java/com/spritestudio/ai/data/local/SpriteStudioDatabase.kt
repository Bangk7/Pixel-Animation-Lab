package com.spritestudio.ai.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [ProjectEntity::class, CharacterEntity::class], version = 2, exportSchema = false)
abstract class SpriteStudioDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun characterDao(): CharacterDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS characters (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, imagePath TEXT NOT NULL, createdAt INTEGER NOT NULL)")
            }
        }

        @Volatile private var INSTANCE: SpriteStudioDatabase? = null
        fun get(context: Context): SpriteStudioDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SpriteStudioDatabase::class.java,
                    "sprite-studio.db"
                ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
            }
    }
}
