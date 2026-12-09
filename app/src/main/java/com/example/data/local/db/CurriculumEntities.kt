package com.example.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "reading_progress")
data class ReadingProgressEntity(
    @PrimaryKey val lessonId: String,
    val bookId: String,
    val gradeNumber: Int,
    val currentPageIndex: Int,
    val totalPages: Int,
    val isCompleted: Boolean,
    val updatedAtMillis: Long
)

@Entity(tableName = "offline_packages")
data class OfflinePackageEntity(
    @PrimaryKey val bookId: String,
    val gradeNumber: Int,
    val packageVersion: String,
    val statusName: String,
    val localDirectoryPath: String?,
    val bytesStored: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "imported_books")
data class ImportedBookEntity(
    @PrimaryKey val bookId: String,
    val gradeNumber: Int,
    val titleAr: String,
    val subjectCodeRaw: String,
    val semesterAr: String,
    val pdfFilePath: String,
    val originalFileName: String,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val createdAtMillis: Long
)

@Entity(tableName = "book_covers")
data class BookCoverEntity(
    @PrimaryKey val bookId: String,
    val coverImagePath: String,
    val coverWidth: Int,
    val coverHeight: Int,
    val sourceType: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "hidden_catalog_books")
data class HiddenCatalogBookEntity(
    @PrimaryKey val bookId: String,
    val hiddenAtMillis: Long
)

