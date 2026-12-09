package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.curriculum.AssetCurriculumDataSource
import com.example.data.curriculum.DefaultCurriculumRepository
import com.example.data.local.GradePreferencesRepository
import com.example.data.local.PreferencesLoadState
import com.example.data.local.UserPreferences
import com.example.data.local.db.AppDatabase
import com.example.data.model.ContentVerificationStatus
import com.example.data.security.BookDeletionSecurityRepository
import com.example.data.security.PasswordActionResult
import com.example.ui.theme.YemenCurriculumTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YemenCurriculumRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `asset curriculum contains grades 1 to 6 with stable IDs and staging protection`() = runTest {
        val dataSource = AssetCurriculumDataSource(context)
        val catalog = dataSource.loadCatalog()

        assertEquals(listOf(1, 2, 3, 4, 5, 6), catalog.grades.map { it.gradeNumber })

        val allIds = mutableSetOf<String>()
        catalog.grades.forEach { grade ->
            assertTrue(allIds.add(grade.stableId))
            assertTrue(grade.books.isNotEmpty())
            grade.books.forEach { book ->
                assertTrue(allIds.add(book.stableId))
                assertEquals(ContentVerificationStatus.STAGING_UNVERIFIED, book.verificationStatus)
                assertTrue(book.provenance.isOriginalSourceUnmodified)
                assertTrue(book.provenance.sourceDocument.isNotBlank())
                book.units.forEach { unit ->
                    assertTrue(allIds.add(unit.stableId))
                    unit.lessons.forEach { lesson ->
                        assertTrue(allIds.add(lesson.stableId))
                        assertFalse(lesson.audioAvailability.isEnabled)
                        assertFalse(lesson.audioAvailability.isHumanRecordedVerified)
                        assertTrue(lesson.pages.isNotEmpty())
                    }
                }
            }
        }
    }

    @Test
    fun `reading progress saves page index and completion locally in Room`() = runTest {
        val repo = DefaultCurriculumRepository(
            dataSource = AssetCurriculumDataSource(context),
            readingProgressDao = db.readingProgressDao(),
            offlinePackageDao = db.offlinePackageDao()
        )
        val lesson = repo.getLessonByStableId("ye_g1_arabic_u1_l1").getOrThrow()

        repo.saveLessonProgress(lesson, currentPageIndex = 1, markCompleted = true)
        val saved = repo.observeProgressForLesson("ye_g1_arabic_u1_l1").first()

        assertEquals(1, saved?.currentPageIndex)
        assertEquals(true, saved?.isCompleted)
        assertEquals("ye_g1_arabic_v1", saved?.bookId)
    }

    @Test
    fun `first launch shows grade selection and allows switching grades later`() {
        val fakePrefs = InMemoryGradePreferencesRepository(initialGrade = null)
        val repo = DefaultCurriculumRepository(
            dataSource = AssetCurriculumDataSource(context),
            readingProgressDao = db.readingProgressDao(),
            offlinePackageDao = db.offlinePackageDao()
        )
        val container = object : AppContainer {
            override val gradePreferencesRepository: GradePreferencesRepository = fakePrefs
            override val curriculumRepository = repo
            override val bookDeletionSecurityRepository: BookDeletionSecurityRepository =
                InMemorySecurityRepository()
            override fun createLessonSpeechController(): com.example.audio.LessonSpeechController =
                com.example.audio.AndroidLessonSpeechController(context)
        }

        composeTestRule.setContent {
            YemenCurriculumTheme {
                YemenCurriculumAppRoot(container = container)
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("grade_card_1").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("grade_card_1").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("active_grade_title").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithText("الصف الأول الأساسي").assertIsDisplayed()
        composeTestRule.onNodeWithTag("change_grade_button").assertIsDisplayed()

        // Switch to Grade 4
        composeTestRule.onNodeWithTag("change_grade_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("grade_card_4").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("grade_card_4").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("active_grade_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("الصف الرابع الأساسي").assertIsDisplayed()
        composeTestRule.onNodeWithTag("grade_home_grid")
            .performScrollToNode(hasTestTag("book_card_ye_g4_arabic_v1"))
        composeTestRule.onNodeWithTag("book_card_ye_g4_arabic_v1").assertIsDisplayed()
    }

    @Test
    fun `subsequent launch with saved grade skips selection screen and enters grade directly`() {
        val fakePrefs = InMemoryGradePreferencesRepository(initialGrade = 3)
        val repo = DefaultCurriculumRepository(
            dataSource = AssetCurriculumDataSource(context),
            readingProgressDao = db.readingProgressDao(),
            offlinePackageDao = db.offlinePackageDao()
        )
        val container = object : AppContainer {
            override val gradePreferencesRepository: GradePreferencesRepository = fakePrefs
            override val curriculumRepository = repo
            override val bookDeletionSecurityRepository: BookDeletionSecurityRepository =
                InMemorySecurityRepository()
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
        composeTestRule.onNodeWithText("الصف الثالث الأساسي").assertIsDisplayed()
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

    private class InMemorySecurityRepository : BookDeletionSecurityRepository {
        private val configured = MutableStateFlow(false)
        override val isPasswordConfiguredFlow: Flow<Boolean> = configured
        override suspend fun isPasswordConfigured(): Boolean = configured.value
        override suspend fun createPassword(password: String, confirmPassword: String) =
            PasswordActionResult.Success
        override suspend fun verifyPassword(password: String) = true
        override suspend fun changePassword(
            currentPassword: String,
            newPassword: String,
            confirmNewPassword: String
        ) = PasswordActionResult.Success
    }
}
