package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ReadingProgressEntity::class,
        OfflinePackageEntity::class,
        ImportedBookEntity::class,
        BookCoverEntity::class,
        HiddenCatalogBookEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun readingProgressDao(): ReadingProgressDao
    abstract fun offlinePackageDao(): OfflinePackageDao
    abstract fun importedBookDao(): ImportedBookDao
    abstract fun bookCoverDao(): BookCoverDao
    abstract fun hiddenCatalogBookDao(): HiddenCatalogBookDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `imported_books` (
                        `bookId` TEXT NOT NULL,
                        `gradeNumber` INTEGER NOT NULL,
                        `titleAr` TEXT NOT NULL,
                        `subjectCodeRaw` TEXT NOT NULL,
                        `semesterAr` TEXT NOT NULL,
                        `pdfFilePath` TEXT NOT NULL,
                        `originalFileName` TEXT NOT NULL,
                        `pageCount` INTEGER NOT NULL,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`bookId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `book_covers` (
                        `bookId` TEXT NOT NULL,
                        `coverImagePath` TEXT NOT NULL,
                        `coverWidth` INTEGER NOT NULL,
                        `coverHeight` INTEGER NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`bookId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hidden_catalog_books` (
                        `bookId` TEXT NOT NULL,
                        `hiddenAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`bookId`)
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "yemen_curriculum.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

