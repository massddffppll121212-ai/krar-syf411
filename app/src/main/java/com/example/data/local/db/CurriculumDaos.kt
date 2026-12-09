package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReadingProgressDao {
    @Query("SELECT * FROM reading_progress WHERE gradeNumber = :gradeNumber")
    fun observeProgressForGrade(gradeNumber: Int): Flow<List<ReadingProgressEntity>>

    @Query("SELECT * FROM reading_progress WHERE bookId = :bookId")
    fun observeProgressForBook(bookId: String): Flow<List<ReadingProgressEntity>>

    @Query("SELECT * FROM reading_progress WHERE lessonId = :lessonId LIMIT 1")
    fun observeProgressForLesson(lessonId: String): Flow<ReadingProgressEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(progress: ReadingProgressEntity)

    @Query("DELETE FROM reading_progress WHERE bookId = :bookId")
    suspend fun deleteProgressForBook(bookId: String)
}

@Dao
interface OfflinePackageDao {
    @Query("SELECT * FROM offline_packages WHERE gradeNumber = :gradeNumber")
    fun observePackagesForGrade(gradeNumber: Int): Flow<List<OfflinePackageEntity>>

    @Query("SELECT * FROM offline_packages WHERE bookId = :bookId LIMIT 1")
    fun observePackageForBook(bookId: String): Flow<OfflinePackageEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPackage(pkg: OfflinePackageEntity)
}

@Dao
interface ImportedBookDao {
    @Query("SELECT * FROM imported_books WHERE gradeNumber = :gradeNumber ORDER BY createdAtMillis DESC")
    fun observeImportedBooksForGrade(gradeNumber: Int): Flow<List<ImportedBookEntity>>

    @Query("SELECT * FROM imported_books ORDER BY gradeNumber ASC, createdAtMillis DESC")
    fun observeAllImportedBooks(): Flow<List<ImportedBookEntity>>

    @Query("SELECT * FROM imported_books WHERE bookId = :bookId LIMIT 1")
    suspend fun getImportedBookById(bookId: String): ImportedBookEntity?

    @Query("SELECT * FROM imported_books WHERE bookId = :bookId LIMIT 1")
    fun observeImportedBookById(bookId: String): Flow<ImportedBookEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImportedBook(book: ImportedBookEntity)

    @Query("DELETE FROM imported_books WHERE bookId = :bookId")
    suspend fun deleteImportedBookById(bookId: String)
}

@Dao
interface BookCoverDao {
    @Query("SELECT * FROM book_covers")
    fun observeAllCovers(): Flow<List<BookCoverEntity>>

    @Query("SELECT * FROM book_covers WHERE bookId = :bookId LIMIT 1")
    fun observeCoverForBook(bookId: String): Flow<BookCoverEntity?>

    @Query("SELECT * FROM book_covers WHERE bookId = :bookId LIMIT 1")
    suspend fun getCoverForBook(bookId: String): BookCoverEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCover(cover: BookCoverEntity)

    @Query("DELETE FROM book_covers WHERE bookId = :bookId")
    suspend fun deleteCoverByBookId(bookId: String)
}

@Dao
interface HiddenCatalogBookDao {
    @Query("SELECT bookId FROM hidden_catalog_books")
    fun observeHiddenBookIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun hideBook(entity: HiddenCatalogBookEntity)

    @Query("DELETE FROM hidden_catalog_books WHERE bookId = :bookId")
    suspend fun unhideBook(bookId: String)
}

