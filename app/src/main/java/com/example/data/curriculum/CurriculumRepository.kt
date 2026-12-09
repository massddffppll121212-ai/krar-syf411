package com.example.data.curriculum

import android.graphics.Bitmap
import android.net.Uri
import com.example.data.local.db.BookCoverDao
import com.example.data.local.db.BookCoverEntity
import com.example.data.local.db.HiddenCatalogBookDao
import com.example.data.local.db.HiddenCatalogBookEntity
import com.example.data.local.db.ImportedBookDao
import com.example.data.local.db.ImportedBookEntity
import com.example.data.local.db.OfflinePackageDao
import com.example.data.local.db.OfflinePackageEntity
import com.example.data.local.db.ReadingProgressDao
import com.example.data.local.db.ReadingProgressEntity
import com.example.data.model.BookCoverInfo
import com.example.data.model.CoverSourceType
import com.example.data.model.CurriculumCatalog
import com.example.data.model.CurriculumLesson
import com.example.data.model.GradeCurriculum
import com.example.data.model.ImportedPdfBook
import com.example.data.model.OfflinePackageStatus
import com.example.data.model.SubjectBook
import com.example.data.model.SubjectCode
import com.example.data.security.BookDeletionSecurityRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

interface CurriculumRepository {
    suspend fun getCatalog(): Result<CurriculumCatalog>
    suspend fun getGradeCurriculum(gradeNumber: Int): Result<GradeCurriculum>
    suspend fun getBookByStableId(bookId: String): Result<SubjectBook>
    suspend fun getLessonByStableId(lessonId: String): Result<CurriculumLesson>

    fun observeProgressForGrade(gradeNumber: Int): Flow<Map<String, ReadingProgressEntity>>
    fun observeProgressForBook(bookId: String): Flow<Map<String, ReadingProgressEntity>>
    fun observeProgressForLesson(lessonId: String): Flow<ReadingProgressEntity?>

    suspend fun saveLessonProgress(
        lesson: CurriculumLesson,
        currentPageIndex: Int,
        markCompleted: Boolean = false
    )

    fun observeOfflinePackageForBook(bookId: String): Flow<OfflinePackageStatus>
    suspend fun ensureBookOfflineManifestRecorded(book: SubjectBook, catalogVersion: String)

    // Imported PDF books & covers & protected deletion
    fun observeImportedBooksForGrade(gradeNumber: Int): Flow<List<ImportedPdfBook>>
    fun observeAllImportedBooks(): Flow<List<ImportedPdfBook>>
    fun observeImportedBookById(bookId: String): Flow<ImportedPdfBook?>
    fun observeAllCovers(): Flow<Map<String, BookCoverInfo>>
    fun observeCoverForBook(bookId: String): Flow<BookCoverInfo?>
    fun observeHiddenCatalogBookIds(): Flow<Set<String>>

    suspend fun readSuggestedPdfTitle(uri: Uri): String
    suspend fun importPdfBook(
        uri: Uri,
        gradeNumber: Int,
        titleAr: String,
        subjectCode: SubjectCode = SubjectCode.OTHER
    ): Result<ImportedPdfBook>

    suspend fun setCustomBookCover(bookId: String, imageUri: Uri): Result<BookCoverInfo>

    suspend fun deleteBookWithPassword(
        bookId: String,
        isImportedPdf: Boolean,
        password: String
    ): Result<Unit>

    suspend fun renderPdfPage(
        pdfFilePath: String,
        pageIndex: Int,
        targetWidthPx: Int = 1080
    ): Result<Bitmap>

    suspend fun extractPdfPageTextIfReliable(
        pdfFilePath: String,
        pageIndex: Int
    ): String?

    suspend fun savePdfReadingPage(book: ImportedPdfBook, pageIndex: Int)
    fun observePdfReadingProgress(bookId: String): Flow<ReadingProgressEntity?>
}

class DefaultCurriculumRepository(
    private val dataSource: CurriculumDataSource,
    private val readingProgressDao: ReadingProgressDao,
    private val offlinePackageDao: OfflinePackageDao,
    private val importedBookDao: ImportedBookDao? = null,
    private val bookCoverDao: BookCoverDao? = null,
    private val hiddenCatalogBookDao: HiddenCatalogBookDao? = null,
    private val pdfBookStorageManager: PdfBookStorageManager? = null,
    private val securityRepository: BookDeletionSecurityRepository? = null
) : CurriculumRepository {

    private val cacheMutex = Mutex()
    private var cachedCatalog: CurriculumCatalog? = null

    override suspend fun getCatalog(): Result<CurriculumCatalog> {
        cachedCatalog?.let { return Result.success(it) }
        return cacheMutex.withLock {
            cachedCatalog?.let { return@withLock Result.success(it) }
            runCatching {
                dataSource.loadCatalog().also { cachedCatalog = it }
            }
        }
    }

    override suspend fun getGradeCurriculum(gradeNumber: Int): Result<GradeCurriculum> {
        return getCatalog().mapCatching { catalog ->
            catalog.grades.firstOrNull { it.gradeNumber == gradeNumber }
                ?: error("الصف الدراسي غير متوفر في الفهرس الحالي: $gradeNumber")
        }
    }

    override suspend fun getBookByStableId(bookId: String): Result<SubjectBook> {
        return getCatalog().mapCatching { catalog ->
            catalog.grades
                .asSequence()
                .flatMap { it.books.asSequence() }
                .firstOrNull { it.stableId == bookId }
                ?: error("الكتاب المطلوب غير موجود: $bookId")
        }
    }

    override suspend fun getLessonByStableId(lessonId: String): Result<CurriculumLesson> {
        return getCatalog().mapCatching { catalog ->
            catalog.grades
                .asSequence()
                .flatMap { it.books.asSequence() }
                .flatMap { it.units.asSequence() }
                .flatMap { it.lessons.asSequence() }
                .firstOrNull { it.stableId == lessonId }
                ?: error("الدرس المطلوب غير موجود: $lessonId")
        }
    }

    override fun observeProgressForGrade(gradeNumber: Int): Flow<Map<String, ReadingProgressEntity>> {
        return readingProgressDao.observeProgressForGrade(gradeNumber)
            .map { list -> list.associateBy { it.lessonId } }
    }

    override fun observeProgressForBook(bookId: String): Flow<Map<String, ReadingProgressEntity>> {
        return readingProgressDao.observeProgressForBook(bookId)
            .map { list -> list.associateBy { it.lessonId } }
    }

    override fun observeProgressForLesson(lessonId: String): Flow<ReadingProgressEntity?> {
        return readingProgressDao.observeProgressForLesson(lessonId)
    }

    override suspend fun saveLessonProgress(
        lesson: CurriculumLesson,
        currentPageIndex: Int,
        markCompleted: Boolean
    ) {
        val totalPages = lesson.pages.size.coerceAtLeast(1)
        val clampedPage = currentPageIndex.coerceIn(0, totalPages - 1)
        val completed = markCompleted || (totalPages == 1 && clampedPage == 0 && markCompleted)
        readingProgressDao.upsertProgress(
            ReadingProgressEntity(
                lessonId = lesson.stableId,
                bookId = lesson.bookStableId,
                gradeNumber = lesson.gradeNumber,
                currentPageIndex = clampedPage,
                totalPages = totalPages,
                isCompleted = completed,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    override fun observeOfflinePackageForBook(bookId: String): Flow<OfflinePackageStatus> {
        return offlinePackageDao.observePackageForBook(bookId).map { entity ->
            when (entity?.statusName) {
                OfflinePackageStatus.DOWNLOADED_VERIFIED.name -> OfflinePackageStatus.DOWNLOADED_VERIFIED
                OfflinePackageStatus.CATALOG_STAGING_ONLY.name -> OfflinePackageStatus.CATALOG_STAGING_ONLY
                else -> OfflinePackageStatus.CATALOG_STAGING_ONLY
            }
        }
    }

    override suspend fun ensureBookOfflineManifestRecorded(
        book: SubjectBook,
        catalogVersion: String
    ) {
        offlinePackageDao.upsertPackage(
            OfflinePackageEntity(
                bookId = book.stableId,
                gradeNumber = book.gradeNumber,
                packageVersion = catalogVersion,
                statusName = OfflinePackageStatus.CATALOG_STAGING_ONLY.name,
                localDirectoryPath = null,
                bytesStored = 0L,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    override fun observeImportedBooksForGrade(gradeNumber: Int): Flow<List<ImportedPdfBook>> {
        val dao = importedBookDao ?: return kotlinx.coroutines.flow.flowOf(emptyList())
        return dao.observeImportedBooksForGrade(gradeNumber).map { list ->
            list.map { it.toDomain() }
        }
    }

    override fun observeAllImportedBooks(): Flow<List<ImportedPdfBook>> {
        val dao = importedBookDao ?: return kotlinx.coroutines.flow.flowOf(emptyList())
        return dao.observeAllImportedBooks().map { list ->
            list.map { it.toDomain() }
        }
    }

    override fun observeImportedBookById(bookId: String): Flow<ImportedPdfBook?> {
        val dao = importedBookDao ?: return kotlinx.coroutines.flow.flowOf(null)
        return dao.observeImportedBookById(bookId).map { it?.toDomain() }
    }

    override fun observeAllCovers(): Flow<Map<String, BookCoverInfo>> {
        val dao = bookCoverDao ?: return kotlinx.coroutines.flow.flowOf(emptyMap())
        return dao.observeAllCovers().map { list ->
            list.associate { entity -> entity.bookId to entity.toDomain() }
        }
    }

    override fun observeCoverForBook(bookId: String): Flow<BookCoverInfo?> {
        val dao = bookCoverDao ?: return kotlinx.coroutines.flow.flowOf(null)
        return dao.observeCoverForBook(bookId).map { it?.toDomain() }
    }

    override fun observeHiddenCatalogBookIds(): Flow<Set<String>> {
        val dao = hiddenCatalogBookDao ?: return kotlinx.coroutines.flow.flowOf(emptySet())
        return dao.observeHiddenBookIds().map { it.toSet() }
    }

    override suspend fun readSuggestedPdfTitle(uri: Uri): String {
        val storage = pdfBookStorageManager ?: return "كتاب مدرسي"
        val rawName = runCatching { storage.getDisplayName(uri) }.getOrDefault("كتاب مدرسي.pdf")
        return rawName
            .removeSuffix(".pdf")
            .removeSuffix(".PDF")
            .replace('_', ' ')
            .trim()
            .ifBlank { "كتاب مدرسي" }
    }

    override suspend fun importPdfBook(
        uri: Uri,
        gradeNumber: Int,
        titleAr: String,
        subjectCode: SubjectCode
    ): Result<ImportedPdfBook> = runCatching {
        val dao = requireNotNull(importedBookDao) { "قاعدة بيانات الكتب غير مهيأة" }
        val storage = requireNotNull(pdfBookStorageManager) { "مدير تخزين PDF غير مهيأ" }
        require(gradeNumber in 1..6) { "الصف الدراسي يجب أن يكون بين ١ و ٦" }

        val bookId = "imported_pdf_${UUID.randomUUID()}"
        val copyResult = storage.copyPdfToAppStorage(uri, bookId)
        val cleanTitle = titleAr.trim().ifBlank {
            copyResult.originalFileName.removeSuffix(".pdf").removeSuffix(".PDF").ifBlank { "كتاب مدرسي" }
        }
        val now = System.currentTimeMillis()
        val entity = ImportedBookEntity(
            bookId = bookId,
            gradeNumber = gradeNumber,
            titleAr = cleanTitle,
            subjectCodeRaw = subjectCode.raw,
            semesterAr = "كتاب PDF مستورد محفوظ محلياً",
            pdfFilePath = copyResult.pdfFilePath,
            originalFileName = copyResult.originalFileName,
            pageCount = copyResult.pageCount,
            fileSizeBytes = copyResult.fileSizeBytes,
            createdAtMillis = now
        )
        dao.upsertImportedBook(entity)

        val extractedCover = storage.extractPdfCover(copyResult.pdfFilePath, bookId)
        if (extractedCover != null && bookCoverDao != null) {
            bookCoverDao.upsertCover(
                BookCoverEntity(
                    bookId = bookId,
                    coverImagePath = extractedCover.coverImagePath,
                    coverWidth = extractedCover.width,
                    coverHeight = extractedCover.height,
                    sourceType = CoverSourceType.PDF_PAGE_1.name,
                    updatedAtMillis = now
                )
            )
        }

        entity.toDomain()
    }

    override suspend fun setCustomBookCover(
        bookId: String,
        imageUri: Uri
    ): Result<BookCoverInfo> = runCatching {
        val coverDao = requireNotNull(bookCoverDao) { "قاعدة بيانات الأغلفة غير مهيأة" }
        val storage = requireNotNull(pdfBookStorageManager) { "مدير تخزين الأغلفة غير مهيأ" }
        val saved = storage.saveCustomCoverFromUri(imageUri, bookId)
        val entity = BookCoverEntity(
            bookId = bookId,
            coverImagePath = saved.coverImagePath,
            coverWidth = saved.width,
            coverHeight = saved.height,
            sourceType = CoverSourceType.USER_IMAGE.name,
            updatedAtMillis = System.currentTimeMillis()
        )
        coverDao.upsertCover(entity)
        entity.toDomain()
    }

    override suspend fun deleteBookWithPassword(
        bookId: String,
        isImportedPdf: Boolean,
        password: String
    ): Result<Unit> = runCatching {
        val security = requireNotNull(securityRepository) { "خدمة التحقق من كلمة المرور غير مهيأة" }
        val verified = security.verifyPassword(password)
        check(verified) { "كلمة المرور غير صحيحة — لا يمكن إتمام الحذف" }

        if (isImportedPdf) {
            val impDao = requireNotNull(importedBookDao) { "قاعدة بيانات الكتب غير مهيأة" }
            val existing = impDao.getImportedBookById(bookId)
            val existingCover = bookCoverDao?.getCoverForBook(bookId)
            impDao.deleteImportedBookById(bookId)
            bookCoverDao?.deleteCoverByBookId(bookId)
            readingProgressDao.deleteProgressForBook(bookId)
            pdfBookStorageManager?.deleteBookFiles(
                pdfFilePath = existing?.pdfFilePath,
                coverImagePath = existingCover?.coverImagePath
            )
        } else {
            val hiddenDao = requireNotNull(hiddenCatalogBookDao) { "جدول إدارة الكتب غير مهيأ" }
            hiddenDao.hideBook(
                HiddenCatalogBookEntity(
                    bookId = bookId,
                    hiddenAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    override suspend fun renderPdfPage(
        pdfFilePath: String,
        pageIndex: Int,
        targetWidthPx: Int
    ): Result<Bitmap> = runCatching {
        val storage = requireNotNull(pdfBookStorageManager) { "قارئ PDF غير مهيأ" }
        storage.renderPdfPage(pdfFilePath, pageIndex, targetWidthPx)
    }

    override suspend fun extractPdfPageTextIfReliable(
        pdfFilePath: String,
        pageIndex: Int
    ): String? {
        return pdfBookStorageManager?.extractPageTextIfReliable(pdfFilePath, pageIndex)
    }

    override suspend fun savePdfReadingPage(book: ImportedPdfBook, pageIndex: Int) {
        val totalPages = book.pageCount.coerceAtLeast(1)
        val clampedPage = pageIndex.coerceIn(0, totalPages - 1)
        readingProgressDao.upsertProgress(
            ReadingProgressEntity(
                lessonId = pdfProgressKey(book.bookId),
                bookId = book.bookId,
                gradeNumber = book.gradeNumber,
                currentPageIndex = clampedPage,
                totalPages = totalPages,
                isCompleted = clampedPage >= totalPages - 1,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    override fun observePdfReadingProgress(bookId: String): Flow<ReadingProgressEntity?> {
        return readingProgressDao.observeProgressForLesson(pdfProgressKey(bookId))
    }

    private fun ImportedBookEntity.toDomain(): ImportedPdfBook = ImportedPdfBook(
        bookId = bookId,
        gradeNumber = gradeNumber,
        titleAr = titleAr,
        subjectCode = SubjectCode.fromRaw(subjectCodeRaw),
        semesterAr = semesterAr,
        pdfFilePath = pdfFilePath,
        originalFileName = originalFileName,
        pageCount = pageCount,
        fileSizeBytes = fileSizeBytes,
        createdAtMillis = createdAtMillis
    )

    private fun BookCoverEntity.toDomain(): BookCoverInfo = BookCoverInfo(
        bookId = bookId,
        coverImagePath = coverImagePath,
        coverWidth = coverWidth,
        coverHeight = coverHeight,
        sourceType = runCatching { CoverSourceType.valueOf(sourceType) }
            .getOrDefault(CoverSourceType.USER_IMAGE),
        updatedAtMillis = updatedAtMillis
    )

    companion object {
        fun pdfProgressKey(bookId: String) = "pdf_progress_$bookId"
    }
}
