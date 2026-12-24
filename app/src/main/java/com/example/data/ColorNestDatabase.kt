package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ColoringPage::class],
    version = 5,
    exportSchema = false
)
abstract class ColorNestDatabase : RoomDatabase() {
    abstract fun coloringPageDao(): ColoringPageDao

    companion object {
        @Volatile
        private var INSTANCE: ColorNestDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE coloring_pages ADD COLUMN previewFileName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE coloring_pages ADD COLUMN isOriginalOffloaded INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE coloring_pages ADD COLUMN cloudPageId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE coloring_pages ADD COLUMN cloudChunkCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE coloring_pages ADD COLUMN originalByteSize INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE coloring_pages ADD COLUMN status TEXT NOT NULL DEFAULT 'not_started'")
                db.execSQL("UPDATE coloring_pages SET status = 'completed' WHERE isCompleted = 1")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE coloring_pages ADD COLUMN sourceType TEXT NOT NULL DEFAULT 'image'")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE coloring_pages_clean (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        category TEXT NOT NULL,
                        subcategory TEXT NOT NULL,
                        topic TEXT NOT NULL,
                        difficulty TEXT NOT NULL,
                        theme TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        imageFileName TEXT NOT NULL,
                        previewFileName TEXT NOT NULL,
                        isTransparentPng INTEGER NOT NULL,
                        isOriginalOffloaded INTEGER NOT NULL,
                        cloudPageId TEXT NOT NULL,
                        cloudChunkCount INTEGER NOT NULL,
                        originalByteSize INTEGER NOT NULL,
                        isFavorite INTEGER NOT NULL,
                        isCompleted INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        sourceType TEXT NOT NULL,
                        isUserGalleryCopy INTEGER NOT NULL,
                        parentOriginalId INTEGER,
                        shareCount INTEGER NOT NULL,
                        lastSharedAt INTEGER,
                        visualHash TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO coloring_pages_clean (
                        id, title, category, subcategory, topic, difficulty, theme, notes,
                        imageFileName, previewFileName, isTransparentPng, isOriginalOffloaded,
                        cloudPageId, cloudChunkCount, originalByteSize, isFavorite, isCompleted,
                        status, sourceType, isUserGalleryCopy, parentOriginalId, shareCount,
                        lastSharedAt, visualHash, createdAt, updatedAt
                    )
                    SELECT
                        id, title, category, subcategory, topic, difficulty, theme, notes,
                        imageFileName, previewFileName, isTransparentPng, isOriginalOffloaded,
                        cloudPageId, cloudChunkCount, originalByteSize, isFavorite, isCompleted,
                        status, sourceType, isUserGalleryCopy, parentOriginalId, shareCount,
                        lastSharedAt, visualHash, createdAt, updatedAt
                    FROM coloring_pages
                """.trimIndent())
                db.execSQL("DROP TABLE coloring_pages")
                db.execSQL("ALTER TABLE coloring_pages_clean RENAME TO coloring_pages")
            }
        }

        fun getInstance(context: Context): ColorNestDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ColorNestDatabase::class.java,
                    "colornest.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
