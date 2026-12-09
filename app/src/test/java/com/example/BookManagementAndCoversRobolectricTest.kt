package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.curriculum.AssetCurriculumDataSource
import com.example.data.curriculum.DefaultCurriculumRepository
import com.example.data.curriculum.ImportedPdfCopyResult
import com.example.data.curriculum.PdfBookStorageManager
import com.example.data.curriculum.SavedCoverResult
import com.example.data.local.GradePreferencesRepository
import com.example.data.local.PreferencesLoadState
import com.example.data.local.UserPreferences
import com.example.data.local.db.AppDatabase
import com.example.data.model.SubjectCode
import com.example.data.security.BookDeletionSecurityRepository
import com.example.data.security.DataStoreBookDeletionSecurityRepository
import com.example.data.security.PasswordActionResult
import com.example.data.security.PasswordCrypto
import com.example.ui.theme.YemenCurriculumTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BookManagementAndCoversRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var tempFilesDir: File

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        tempFilesDir = File(context.cacheDir, "test_books_${System.nanoTime()}").apply { mkdirs() }
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        tempFilesDir.deleteRecursively()
    }

    @Test
    fun `password security hashes password with salt and rejects wrong passwords`() = runTest {
        val security = DataStoreBookDeletionSecurityRepository(context)
        val rawPass = "Yemen@2026"

        val mismatch = security.createPassword(rawPass, "different")
        assertTrue(mismatch is PasswordActionResult.Error)
        assertFalse(security.isPasswordConfigured())

        val created = security.createPassword(rawPass, rawPass)
        assertEquals(PasswordActionResult.Success, created)
        assertTrue(security.isPasswordConfigured())

        assertFalse(security.verifyPassword("wrong_pass"))
        assertTrue(security.verifyPassword(rawPass))

        // Verify password is not stored in plaintext in DataStore file
        val datastoreDir = File(context.filesDir, "datastore")
        val prefsFiles = datastoreDir.listFiles()?.filter { it.name.contains("yemen_security_preferences") }.orEmpty()
        assertTrue(prefsFiles.isNotEmpty())
        prefsFiles.forEach { file ->
            val rawBytes = file.readBytes().toString(Charsets.UTF_8)
            assertFalse("Password must never be stored in plaintext", rawBytes.contains(rawPass))
        }

        // Verify changePassword checks current password
        val badChange = security.changePassword("wrong_current", "newPass1", "newPass1")
        assertTrue(badChange is PasswordActionResult.Error)
        assertTrue(security.verifyPassword(rawPass))

        val goodChange = security.changePassword(rawPass, "newPass1", "newPass1")
        assertEquals(PasswordActionResult.Success, goodChange)
        assertFalse(security.verifyPassword(rawPass))
        assertTrue(security.verifyPassword("newPass1"))
    }

    @Test
    fun `database migration 1 to 2 preserves existing reading progress and offline packages`() = runTest {
        val dbName = "migration_test_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create v1 database manually with existing user progress
        val v1Helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `reading_progress` (
                                `lessonId` TEXT NOT NULL,
                                `bookId` TEXT NOT NULL,
                                `gradeNumber` INTEGER NOT NULL,
                                `currentPageIndex` INTEGER NOT NULL,
                                `totalPages` INTEGER NOT NULL,
                                `isCompleted` INTEGER NOT NULL,
                                `updatedAtMillis` INTEGER NOT NULL,
                                PRIMARY KEY(`lessonId`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `offline_packages` (
                                `bookId` TEXT NOT NULL,
                                `gradeNumber` INTEGER NOT NULL,
                                `packageVersion` TEXT NOT NULL,
                                `statusName` TEXT NOT NULL,
                                `localDirectoryPath` TEXT,
                                `bytesStored` INTEGER NOT NULL,
                                `updatedAtMillis` INTEGER NOT NULL,
                                PRIMARY KEY(`bookId`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO reading_progress VALUES
                            ('ye_g1_arabic_u1_l1', 'ye_g1_arabic_v1', 1, 2, 4, 1, 1000)
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO offline_packages VALUES
                            ('ye_g1_arabic_v1', 1, 'staging-v1.0', 'CATALOG_STAGING_ONLY', NULL, 0, 1000)
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        v1Helper.writableDatabase.close()
        v1Helper.close()

        // Open with Room v2 and MIGRATION_1_2
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        try {
            val savedProgress = migratedDb.readingProgressDao()
                .observeProgressForLesson("ye_g1_arabic_u1_l1")
                .first()
            assertNotNull(savedProgress)
            assertEquals(2, savedProgress?.currentPageIndex)
            assertEquals(true, savedProgress?.isCompleted)

            val savedPkg = migratedDb.offlinePackageDao()
                .observePackageForBook("ye_g1_arabic_v1")
                .first()
            assertNotNull(savedPkg)
            assertEquals("CATALOG_STAGING_ONLY", savedPkg?.statusName)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `import pdf extracts cover, persists across restart, and keeps book covers strictly isolated by bookId`() = runTest {
        val storage = FakePdfBookStorageManager(tempFilesDir)
        val security = InMemoryBookDeletionSecurityRepository()
        security.createPassword("1234", "1234")

        val repo1 = DefaultCurriculumRepository(
            dataSource = AssetCurriculumDataSource(context),
            readingProgressDao = db.readingProgressDao(),
            offlinePackageDao = db.offlinePackageDao(),
            importedBookDao = db.importedBookDao(),
            bookCoverDao = db.bookCoverDao(),
            hiddenCatalogBookDao = db.hiddenCatalogBookDao(),
            pdfBookStorageManager = storage,
            securityRepository = security
        )

        // Import Book A (portrait red cover) and Book B (landscape blue cover)
        val bookA = repo1.importPdfBook(
            uri = Uri.parse("content://test/book_a.pdf"),
            gradeNumber = 1,
            titleAr = "كتاب القراءة المستورد",
            subjectCode = SubjectCode.ARABIC
        ).getOrThrow()

        val bookB = repo1.importPdfBook(
            uri = Uri.parse("content://test/book_b.pdf"),
            gradeNumber = 1,
            titleAr = "كتاب الحساب المستورد",
            subjectCode = SubjectCode.MATH
        ).getOrThrow()

        // Import Book C whose cover extraction fails (should use fallback without crash)
        val bookC = repo1.importPdfBook(
            uri = Uri.parse("content://test/no_cover.pdf"),
            gradeNumber = 1,
            titleAr = "كتاب بدون غلاف",
            subjectCode = SubjectCode.SCIENCE
        ).getOrThrow()

        // Also assign custom cover to a built-in catalog book
        repo1.setCustomBookCover("ye_g1_quran_v1", Uri.parse("content://test/quran_cover.png")).getOrThrow()

        // Simulate app restart with a new repository instance over the same Room DB
        val repo2 = DefaultCurriculumRepository(
            dataSource = AssetCurriculumDataSource(context),
            readingProgressDao = db.readingProgressDao(),
            offlinePackageDao = db.offlinePackageDao(),
            importedBookDao = db.importedBookDao(),
            bookCoverDao = db.bookCoverDao(),
            hiddenCatalogBookDao = db.hiddenCatalogBookDao(),
            pdfBookStorageManager = storage,
            securityRepository = security
        )

        val importedAfterRestart = repo2.observeImportedBooksForGrade(1).first()
        assertEquals(3, importedAfterRestart.size)

        val covers = repo2.observeAllCovers().first()
        val coverA = covers[bookA.bookId]
        val coverB = covers[bookB.bookId]
        val coverC = covers[bookC.bookId]
        val coverQuran = covers["ye_g1_quran_v1"]

        assertNotNull(coverA)
        assertNotNull(coverB)
        assertNull(coverC)
        assertNotNull(coverQuran)

        // Ensure strict 1:1 bookId isolation & preserved aspect ratios
        assertEquals(120, coverA!!.coverWidth)
        assertEquals(180, coverA.coverHeight)
        assertEquals(200, coverB!!.coverWidth)
        assertEquals(140, coverB.coverHeight)
        assertTrue(coverA.coverImagePath != coverB.coverImagePath)

        val bmpA = BitmapFactory.decodeFile(coverA.coverImagePath)
        val bmpB = BitmapFactory.decodeFile(coverB.coverImagePath)
        assertNotNull(bmpA)
        assertNotNull(bmpB)
        assertEquals(120, bmpA.width)
        assertEquals(180, bmpA.height)
        assertEquals(200, bmpB.width)
        assertEquals(140, bmpB.height)
        bmpA.recycle()
        bmpB.recycle()

        // Repository-level guard: wrong password must reject deletion and preserve book
        val failedDelete = repo2.deleteBookWithPassword(bookA.bookId, isImportedPdf = true, password = "wrong")
        assertTrue(failedDelete.isFailure)
        assertEquals(3, repo2.observeImportedBooksForGrade(1).first().size)
    }

    @Test
    fun `home screen has no delete icons on book cards and shows real covers and import slot`() {
        val storage = FakePdfBookStorageManager(tempFilesDir)
        val security = InMemoryBookDeletionSecurityRepository()
        val repo = DefaultCurriculumRepository(
            dataSource = AssetCurriculumDataSource(context),
            readingProgressDao = db.readingProgressDao(),
            offlinePackageDao = db.offlinePackageDao(),
            importedBookDao = db.importedBookDao(),
            bookCoverDao = db.bookCoverDao(),
            hiddenCatalogBookDao = db.hiddenCatalogBookDao(),
            pdfBookStorageManager = storage,
            securityRepository = security
        )

        val imported = kotlinx.coroutines.runBlocking {
            repo.importPdfBook(
                uri = Uri.parse("content://test/book_a.pdf"),
                gradeNumber = 2,
                titleAr = "كتاب العلوم المصور",
                subjectCode = SubjectCode.SCIENCE
            ).getOrThrow()
        }

        val container = object : AppContainer {
            override val gradePreferencesRepository = InMemoryGradePreferencesRepository(initialGrade = 2)
            override val curriculumRepository = repo
            override val bookDeletionSecurityRepository = security
            override fun createLessonSpeechController(): com.example.audio.LessonSpeechController =
                com.example.audio.AndroidLessonSpeechController(context)
        }

        composeTestRule.setContent {
            YemenCurriculumTheme {
                YemenCurriculumAppRoot(container = container)
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("active_grade_title").fetchSemanticsNodes().isNotEmpty()
        }

        // Import PDF slot and Settings icon are present
        composeTestRule.onNodeWithTag("import_pdf_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_button").assertIsDisplayed()

        // Scroll to imported book card and verify real cover image
        composeTestRule.onNodeWithTag("grade_home_grid")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("book_card_${imported.bookId}"))
        composeTestRule.onNodeWithTag("book_card_${imported.bookId}").assertIsDisplayed()
        val savedCover = kotlinx.coroutines.runBlocking { repo.observeCoverForBook(imported.bookId).first() }
        assertNotNull("Cover should be saved in DB", savedCover)
        assertTrue("Cover file should exist: ${savedCover?.coverImagePath}", File(savedCover!!.coverImagePath).exists())
        val decoded = BitmapFactory.decodeFile(savedCover.coverImagePath)
        assertNotNull("Decoded bitmap should not be null", decoded)
        assertTrue("Decoded bitmap dimensions: ${decoded.width}x${decoded.height}", decoded.width > 0 && decoded.height > 0)

        composeTestRule.waitForIdle()
        val hasImage = composeTestRule.onAllNodesWithTag("book_cover_image_${imported.bookId}", useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
        val hasFallback = composeTestRule.onAllNodesWithTag("book_cover_fallback_${imported.bookId}", useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
        if (!hasImage) {
            throw AssertionError("hasImage=$hasImage, hasFallback=$hasFallback, tree=\n" +
                composeTestRule.onRoot(useUnmergedTree = true).printToString())
        }
        composeTestRule.onNodeWithTag("book_cover_image_${imported.bookId}", useUnmergedTree = true).assertIsDisplayed()

        // No trash / delete icons on the main books screen
        assertTrue(
            composeTestRule.onAllNodes(hasContentDescription("حذف", substring = true))
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun `settings delete books requires password creation, blocks wrong password, supports cancel and confirmed delete`() {
        val storage = FakePdfBookStorageManager(tempFilesDir)
        val security = InMemoryBookDeletionSecurityRepository()
        val repo = DefaultCurriculumRepository(
            dataSource = AssetCurriculumDataSource(context),
            readingProgressDao = db.readingProgressDao(),
            offlinePackageDao = db.offlinePackageDao(),
            importedBookDao = db.importedBookDao(),
            bookCoverDao = db.bookCoverDao(),
            hiddenCatalogBookDao = db.hiddenCatalogBookDao(),
            pdfBookStorageManager = storage,
            securityRepository = security
        )

        val imported = kotlinx.coroutines.runBlocking {
            repo.importPdfBook(
                uri = Uri.parse("content://test/book_a.pdf"),
                gradeNumber = 1,
                titleAr = "كتاب التجربة للحذف",
                subjectCode = SubjectCode.ARABIC
            ).getOrThrow()
        }

        val container = object : AppContainer {
            override val gradePreferencesRepository = InMemoryGradePreferencesRepository(initialGrade = 1)
            override val curriculumRepository = repo
            override val bookDeletionSecurityRepository = security
            override fun createLessonSpeechController(): com.example.audio.LessonSpeechController =
                com.example.audio.AndroidLessonSpeechController(context)
        }

        composeTestRule.setContent {
            YemenCurriculumTheme {
                YemenCurriculumAppRoot(container = container)
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("settings_button").fetchSemanticsNodes().isNotEmpty()
        }

        // Navigate to Settings
        composeTestRule.onNodeWithTag("settings_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("section_book_management").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("إدارة الكتب").assertIsDisplayed()
        composeTestRule.onNodeWithText("حذف الكتب").assertIsDisplayed()

        // First time: no password configured -> shows create password dialog
        composeTestRule.onNodeWithTag("settings_delete_books_option").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("create_password_dialog").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("create_password_input").performTextInput("4321")
        composeTestRule.onNodeWithTag("create_password_confirm_input").performTextInput("4321")
        composeTestRule.onNodeWithTag("submit_create_password_button").performClick()

        // Unlocked delete books list appears
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("delete_books_list").fetchSemanticsNodes().isNotEmpty()
        }

        // Go back to Settings main (which locks session), then try wrong password
        composeTestRule.onNodeWithTag("settings_back_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("settings_delete_books_option").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("settings_delete_books_option").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("verify_password_dialog").fetchSemanticsNodes().isNotEmpty()
        }

        // Enter wrong password -> blocked with error message
        composeTestRule.onNodeWithTag("verify_password_input").performTextInput("0000")
        composeTestRule.onNodeWithTag("submit_verify_password_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("password_error_text").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("كلمة المرور غير صحيحة").assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithTag("delete_books_list").fetchSemanticsNodes().isEmpty()
        )

        // Dismiss and enter correct password
        composeTestRule.onNodeWithTag("cancel_password_dialog_button").performClick()
        composeTestRule.onNodeWithTag("settings_delete_books_option").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("verify_password_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("verify_password_input").performTextInput("4321")
        composeTestRule.onNodeWithTag("submit_verify_password_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("delete_book_item_${imported.bookId}")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Select book -> does NOT auto-delete
        composeTestRule.onNodeWithTag("delete_book_item_${imported.bookId}").performClick()
        assertEquals(1, kotlinx.coroutines.runBlocking { repo.observeAllImportedBooks().first().size })

        // Open confirmation dialog -> verify book name appears -> tap Cancel («إلغاء»)
        composeTestRule.onNodeWithTag("request_delete_selected_book_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("confirm_delete_dialog").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("هل أنت متأكد من حذف كتاب «كتاب التجربة للحذف»؟").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cancel_delete_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, kotlinx.coroutines.runBlocking { repo.observeAllImportedBooks().first().size })

        // Open confirmation dialog again -> tap Confirm Delete («تأكيد الحذف»)
        composeTestRule.onNodeWithTag("request_delete_selected_book_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("confirm_delete_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("confirm_delete_button").performClick()
        composeTestRule.waitForIdle()
        val remainingAfterClick = kotlinx.coroutines.runBlocking { repo.observeAllImportedBooks().first().size }
        assertEquals("Expected book to be deleted from DB after confirm click", 0, remainingAfterClick)

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("delete_book_item_${imported.bookId}")
                .fetchSemanticsNodes().isEmpty()
        }
    }

    private class FakePdfBookStorageManager(private val baseDir: File) : PdfBookStorageManager {
        override suspend fun getDisplayName(uri: Uri): String =
            uri.lastPathSegment ?: "book.pdf"

        override suspend fun copyPdfToAppStorage(uri: Uri, bookId: String): ImportedPdfCopyResult {
            val file = File(baseDir, "$bookId.pdf")
            file.writeText("%PDF-1.4\n%fake-pdf-${uri.lastPathSegment}")
            return ImportedPdfCopyResult(
                pdfFilePath = file.absolutePath,
                originalFileName = getDisplayName(uri),
                fileSizeBytes = file.length(),
                pageCount = 5
            )
        }

        override suspend fun extractPdfCover(pdfFilePath: String, bookId: String): SavedCoverResult? {
            val content = File(pdfFilePath).readText()
            if (content.contains("no_cover")) return null
            val (w, h, color) = if (content.contains("book_b")) {
                Triple(200, 140, Color.BLUE)
            } else {
                Triple(120, 180, Color.RED)
            }
            return writeColorPng(bookId, w, h, color)
        }

        override suspend fun saveCustomCoverFromUri(uri: Uri, bookId: String): SavedCoverResult {
            return writeColorPng(bookId, 160, 220, Color.GREEN)
        }

        override suspend fun renderPdfPage(
            pdfFilePath: String,
            pageIndex: Int,
            targetWidthPx: Int
        ): Bitmap = Bitmap.createBitmap(100, 140, Bitmap.Config.ARGB_8888)

        override suspend fun extractPageTextIfReliable(
            pdfFilePath: String,
            pageIndex: Int
        ): String? = null

        override suspend fun deleteBookFiles(pdfFilePath: String?, coverImagePath: String?) {
            pdfFilePath?.let { File(it).delete() }
            coverImagePath?.let { File(it).delete() }
        }

        private fun writeColorPng(bookId: String, w: Int, h: Int, color: Int): SavedCoverResult {
            val coverFile = File(baseDir, "${bookId}_cover.png")
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(bmp).drawColor(color)
            FileOutputStream(coverFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bmp.recycle()
            return SavedCoverResult(coverFile.absolutePath, w, h)
        }
    }

    private class InMemoryGradePreferencesRepository(
        initialGrade: Int?
    ) : GradePreferencesRepository {
        private val state = MutableStateFlow(
            UserPreferences(selectedGradeNumber = initialGrade, readerFontScale = 1.0f)
        )

        override val preferencesState: Flow<PreferencesLoadState> =
            state.map { PreferencesLoadState.Ready(it) }

        override suspend fun saveSelectedGrade(gradeNumber: Int) {
            state.value = state.value.copy(selectedGradeNumber = gradeNumber)
        }

        override suspend fun clearSelectedGrade() {
            state.value = state.value.copy(selectedGradeNumber = null)
        }

        override suspend fun saveReaderFontScale(scale: Float) {
            state.value = state.value.copy(readerFontScale = scale.coerceIn(0.85f, 1.5f))
        }
    }

    private class InMemoryBookDeletionSecurityRepository : BookDeletionSecurityRepository {
        private val configured = MutableStateFlow(false)
        private var hash: ByteArray? = null
        private var salt: ByteArray? = null

        override val isPasswordConfiguredFlow: Flow<Boolean> = configured
        override suspend fun isPasswordConfigured(): Boolean = configured.value

        override suspend fun createPassword(password: String, confirmPassword: String): PasswordActionResult {
            if (password.length < 4) return PasswordActionResult.Error("قصيرة جداً")
            if (password != confirmPassword) return PasswordActionResult.Error("غير متطابقتين")
            val newSalt = PasswordCrypto.generateSalt()
            salt = newSalt
            hash = PasswordCrypto.hashPassword(password.toCharArray(), newSalt, 1_000)
            configured.value = true
            return PasswordActionResult.Success
        }

        override suspend fun verifyPassword(password: String): Boolean {
            val s = salt ?: return false
            val h = hash ?: return false
            val candidate = PasswordCrypto.hashPassword(password.toCharArray(), s, 1_000)
            return PasswordCrypto.constantTimeEquals(candidate, h)
        }

        override suspend fun changePassword(
            currentPassword: String,
            newPassword: String,
            confirmNewPassword: String
        ): PasswordActionResult {
            if (!verifyPassword(currentPassword)) return PasswordActionResult.Error("كلمة المرور الحالية غير صحيحة")
            val newSalt = PasswordCrypto.generateSalt()
            salt = newSalt
            hash = PasswordCrypto.hashPassword(newPassword.toCharArray(), newSalt, 1_000)
            return PasswordActionResult.Success
        }
    }
}
