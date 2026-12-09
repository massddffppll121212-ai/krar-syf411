package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.IntSize
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.audio.LessonSpeechController
import com.example.audio.SpeechPlaybackState
import com.example.audio.SpeechStatus
import com.example.audio.splitArabicEducationalText
import com.example.data.curriculum.AssetCurriculumDataSource
import com.example.data.curriculum.CurriculumRepository
import com.example.data.curriculum.DefaultCurriculumRepository
import com.example.data.curriculum.ImportedPdfCopyResult
import com.example.data.curriculum.PdfBookStorageManager
import com.example.data.curriculum.SavedCoverResult
import com.example.data.local.GradePreferencesRepository
import com.example.data.local.PreferencesLoadState
import com.example.data.local.UserPreferences
import com.example.data.local.db.AppDatabase
import com.example.data.model.AudioAvailability
import com.example.data.model.ContentVerificationStatus
import com.example.data.model.CurriculumLesson
import com.example.data.model.LessonPage
import com.example.data.model.SourceProvenance
import com.example.data.model.SubjectCode
import com.example.data.security.BookDeletionSecurityRepository
import com.example.data.security.PasswordActionResult
import com.example.ui.components.clampZoomPanOffset
import com.example.ui.screens.LessonReaderScreen
import com.example.ui.screens.PdfReaderScreen
import com.example.ui.theme.YemenCurriculumTheme
import com.example.ui.viewmodel.LessonReaderUiState
import com.example.ui.viewmodel.LessonReaderViewModel
import com.example.ui.viewmodel.PdfReaderViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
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
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BookReaderRedesignRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var tempFilesDir: File

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        tempFilesDir = File(context.cacheDir, "reader_test_${System.nanoTime()}").apply { mkdirs() }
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
    fun `arabic text splitter preserves tashkeel and punctuation and filters non-educational chrome`() {
        val heading = "الدَّرْسُ الأَوَّلُ: الحُرُوفُ الهِجَائِيَّةُ"
        val body = "قَالَ التِّلْمِيذُ: مَا أَجْمَلَ القِرَاءَةَ! هَلْ تَقْرَأُ كُلَّ يَوْمٍ؟\n\n---\n\nنَعَمْ، أَقْرَأُ بِاسْتِمْرَارٍ."

        val segments = splitArabicEducationalText(heading = heading, body = body)

        assertEquals(4, segments.size)
        assertEquals("الدَّرْسُ الأَوَّلُ: الحُرُوفُ الهِجَائِيَّةُ", segments[0])
        assertEquals("قَالَ التِّلْمِيذُ: مَا أَجْمَلَ القِرَاءَةَ!", segments[1])
        assertEquals("هَلْ تَقْرَأُ كُلَّ يَوْمٍ؟", segments[2])
        assertEquals("نَعَمْ، أَقْرَأُ بِاسْتِمْرَارٍ.", segments[3])
        // Separator "---" without letters/digits must be excluded
        assertFalse(segments.any { it.contains("---") })
    }

    @Test
    fun `zoom pan clamping keeps page safely inside bounds at any zoom scale`() {
        val size = IntSize(width = 1000, height = 2000)

        // At 1x scale, offset resets to Zero
        assertEquals(
            Offset.Zero,
            clampZoomPanOffset(scale = 1.0f, rawOffset = Offset(300f, -400f), containerSize = size)
        )

        // At 2x scale, maxX = 500, maxY = 1000
        val clamped = clampZoomPanOffset(
            scale = 2.0f,
            rawOffset = Offset(1200f, -1500f),
            containerSize = size
        )
        assertEquals(500f, clamped.x, 0.01f)
        assertEquals(-1000f, clamped.y, 0.01f)
    }

    @Test
    fun `lesson reader starts fullscreen, toggles floating bars on tap, swipes RTL, zooms with two fingers without swipe conflict`() {
        val speechController = FakeLessonSpeechController()
        val lesson = buildSampleThreePageLesson()
        val currentPageState = androidx.compose.runtime.mutableIntStateOf(0)
        val fontScaleState = androidx.compose.runtime.mutableFloatStateOf(1.0f)

        composeTestRule.setContent {
            val speechState = speechController.state.collectAsState().value
            val currentPage = currentPageState.intValue
            val fontScale = fontScaleState.floatValue
            val uiState = LessonReaderUiState.Success(
                lesson = lesson,
                currentPageIndex = currentPage,
                isCompleted = false,
                fontScale = fontScale,
                speechState = speechState
            )
            YemenCurriculumTheme {
                LessonReaderScreen(
                    uiState = uiState,
                    onBackClick = {},
                    onRetry = {},
                    onGoToPage = { next ->
                        speechController.onPageChanged()
                        currentPageState.intValue = next
                    },
                    onMarkCompleted = {},
                    onIncreaseFont = { fontScaleState.floatValue += 0.1f },
                    onDecreaseFont = { fontScaleState.floatValue -= 0.1f },
                    onToggleAudio = {
                        val page = lesson.pages[currentPageState.intValue]
                        speechController.playOrTogglePause(
                            splitArabicEducationalText(page.headingAr, page.bodyAr)
                        )
                    },
                    onStopAudio = { speechController.stop() },
                    onCycleSpeechRate = {
                        val r = speechController.state.value.speechRate
                        speechController.setSpeechRate(
                            when {
                                r < 0.9f -> 1.0f
                                r < 1.15f -> 1.25f
                                else -> 0.75f
                            }
                        )
                    },
                    onDismissAudioMessage = { speechController.clearStatusMessage() }
                )
            }
        }

        composeTestRule.waitForIdle()

        // 1. Fullscreen by default: fixed top and bottom bars are hidden
        assertTrue(
            composeTestRule.onAllNodesWithTag("reader_floating_top_bar").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeTestRule.onAllNodesWithTag("reader_floating_bottom_bar").fetchSemanticsNodes().isEmpty()
        )
        // Sleek floating audio button is visible over the page
        composeTestRule.onNodeWithTag("audio_play_pause_button").assertIsDisplayed()

        // 2. Tapping screen reveals floating top & bottom controls; tapping again hides them
        composeTestRule.onNodeWithTag("reader_page_surface_0").performClick()
        composeTestRule.mainClock.advanceTimeBy(450)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reader_floating_top_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reader_floating_bottom_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reader_page_indicator").assertTextContains("١ / ٣")

        composeTestRule.onNodeWithTag("reader_page_surface_0").performClick()
        composeTestRule.mainClock.advanceTimeBy(450)
        composeTestRule.waitForIdle()
        assertTrue(
            composeTestRule.onAllNodesWithTag("reader_floating_top_bar").fetchSemanticsNodes().isEmpty()
        )

        // 3. RTL swipe navigation: dragging finger right moves to page 2 in RTL Arabic book
        composeTestRule.onNodeWithTag("lesson_book_pager").performTouchInput {
            swipeRight()
        }
        composeTestRule.waitForIdle()
        assertEquals(1, currentPageState.intValue)
        composeTestRule.onNodeWithText(lesson.pages[1].headingAr).assertIsDisplayed()

        // Swipe left returns back to page 1 in RTL
        composeTestRule.onNodeWithTag("lesson_book_pager").performTouchInput {
            swipeLeft()
        }
        composeTestRule.waitForIdle()
        assertEquals(0, currentPageState.intValue)

        // 4. Two-finger pinch-to-zoom scales page and prevents accidental swipe turn while zoomed
        composeTestRule.onNodeWithTag("reader_page_surface_0").performTouchInput {
            pinch(
                start0 = Offset(centerX - 30f, centerY),
                end0 = Offset(centerX - 180f, centerY),
                start1 = Offset(centerX + 30f, centerY),
                end1 = Offset(centerX + 180f, centerY)
            )
        }
        composeTestRule.waitForIdle()

        // Open controls -> Reset Zoom button should appear because zoomScale > 1.02f
        composeTestRule.onNodeWithTag("reader_page_surface_0").performClick()
        composeTestRule.mainClock.advanceTimeBy(450)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reset_zoom_button").assertIsDisplayed()

        // Attempting to swipe pager while zoomed must NOT change page
        composeTestRule.onNodeWithTag("lesson_book_pager").performTouchInput {
            swipeRight()
        }
        composeTestRule.waitForIdle()
        assertEquals(0, currentPageState.intValue)

        // Reset zoom -> swipe works again
        composeTestRule.onNodeWithTag("reset_zoom_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(
            composeTestRule.onAllNodesWithTag("reset_zoom_button").fetchSemanticsNodes().isEmpty()
        )
        composeTestRule.onNodeWithTag("lesson_book_pager").performTouchInput {
            swipeRight()
        }
        composeTestRule.waitForIdle()
        assertEquals(1, currentPageState.intValue)

        // 5. Jump-to-page dialog jumps directly to page 3
        composeTestRule.onNodeWithTag("jump_to_page_button").performClick()
        composeTestRule.onNodeWithTag("jump_to_page_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("jump_to_page_input").performTextReplacement("3")
        composeTestRule.onNodeWithTag("jump_to_page_confirm").performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, currentPageState.intValue)
        composeTestRule.onNodeWithTag("reader_page_indicator").assertTextContains("٣ / ٣")
    }

    @Test
    fun `audio TTS plays only educational page text, supports pause resume stop rate change, and stops on page flip`() {
        val fakeSpeech = FakeLessonSpeechController()
        val repo = DefaultCurriculumRepository(
            dataSource = AssetCurriculumDataSource(context),
            readingProgressDao = db.readingProgressDao(),
            offlinePackageDao = db.offlinePackageDao()
        )
        val prefs = InMemoryGradePreferencesRepository(initialGrade = 1)
        val vm = LessonReaderViewModel(
            lessonId = "ye_g1_arabic_u1_l1",
            curriculumRepository = repo,
            gradePreferencesRepository = prefs,
            speechController = fakeSpeech
        )

        composeTestRule.setContent {
            val state = vm.uiState.collectAsState().value
            YemenCurriculumTheme {
                LessonReaderScreen(
                    uiState = state,
                    onBackClick = {},
                    onRetry = { vm.loadLesson() },
                    onGoToPage = { vm.goToPage(it) },
                    onMarkCompleted = { vm.markCompleted() },
                    onIncreaseFont = { vm.increaseFontScale() },
                    onDecreaseFont = { vm.decreaseFontScale() },
                    onToggleAudio = { vm.toggleAudioPlayback() },
                    onStopAudio = { vm.stopAudioPlayback() },
                    onCycleSpeechRate = { vm.cycleSpeechRate() },
                    onDismissAudioMessage = { vm.clearSpeechMessage() }
                )
            }
        }

        waitForRealCondition {
            val current = vm.uiState.value
            if (current is LessonReaderUiState.Error) {
                throw AssertionError("LessonReaderViewModel entered Error: ${current.messageAr}")
            }
            current is LessonReaderUiState.Success
        }
        val state = vm.uiState.value as LessonReaderUiState.Success

        // Start playback via UI button -> must speak only heading + body, never page indicator or button labels
        composeTestRule.onNodeWithTag("audio_play_pause_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(SpeechStatus.PLAYING, fakeSpeech.state.value.status)
        assertTrue(fakeSpeech.lastSpokenSegments.isNotEmpty())
        val combinedSpoken = fakeSpeech.lastSpokenSegments.joinToString(" ")
        assertTrue(combinedSpoken.contains(state.lesson.pages[0].headingAr.take(8)))
        assertFalse(combinedSpoken.contains("صفحة"))
        assertFalse(combinedSpoken.contains("تمت قراءة الدرس"))

        // Advance to segment 1, then pause -> must stay at segment 1
        fakeSpeech.simulateNextSegment()
        composeTestRule.waitForIdle()
        assertEquals(1, fakeSpeech.state.value.currentSegmentIndex)
        composeTestRule.onNodeWithTag("audio_play_pause_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(SpeechStatus.PAUSED, fakeSpeech.state.value.status)
        assertEquals(1, fakeSpeech.state.value.currentSegmentIndex)

        // Resume -> resumes from segment 1
        composeTestRule.onNodeWithTag("audio_play_pause_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(SpeechStatus.PLAYING, fakeSpeech.state.value.status)
        assertEquals(1, fakeSpeech.state.value.currentSegmentIndex)

        // Cycle speed via UI chip: 1.0 -> 1.25 -> 0.75
        composeTestRule.onNodeWithTag("audio_speed_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1.25f, fakeSpeech.state.value.speechRate, 0.01f)
        composeTestRule.onNodeWithTag("audio_speed_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0.75f, fakeSpeech.state.value.speechRate, 0.01f)

        // Page change while playing automatically stops playback
        vm.goToPage(1)
        composeTestRule.waitForIdle()
        assertEquals(SpeechStatus.IDLE, fakeSpeech.state.value.status)

        // Explicit stop from active state resets to IDLE
        composeTestRule.onNodeWithTag("audio_play_pause_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(SpeechStatus.PLAYING, fakeSpeech.state.value.status)
        composeTestRule.onNodeWithTag("audio_stop_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(SpeechStatus.IDLE, fakeSpeech.state.value.status)
    }

    @Test
    fun `scanned PDF page without reliable text shows unavailable audio notice and preserves reading page across exit`() {
        val storage = FakePdfStorageWithPages(tempFilesDir, pageCount = 4, extractedTextByPage = emptyMap())
        val repo = DefaultCurriculumRepository(
            dataSource = AssetCurriculumDataSource(context),
            readingProgressDao = db.readingProgressDao(),
            offlinePackageDao = db.offlinePackageDao(),
            importedBookDao = db.importedBookDao(),
            bookCoverDao = db.bookCoverDao(),
            hiddenCatalogBookDao = db.hiddenCatalogBookDao(),
            pdfBookStorageManager = storage,
            securityRepository = InMemorySecurityRepository()
        )
        val imported = runBlocking {
            repo.importPdfBook(
                uri = Uri.parse("content://test/scanned_math.pdf"),
                gradeNumber = 3,
                titleAr = "الرياضيات المصور",
                subjectCode = SubjectCode.MATH
            ).getOrThrow()
        }

        val speechController = FakeLessonSpeechController()
        val vm1 = PdfReaderViewModel(
            bookId = imported.bookId,
            curriculumRepository = repo,
            speechController = speechController
        )

        composeTestRule.setContent {
            val state = vm1.uiState.collectAsState().value
            YemenCurriculumTheme {
                PdfReaderScreen(
                    uiState = state,
                    onBackClick = {},
                    onGoToPage = { vm1.goToPage(it) },
                    onRequestPageBitmap = { vm1.requestPageBitmap(it) },
                    onToggleAudio = { vm1.toggleAudioPlayback() },
                    onStopAudio = { vm1.stopAudioPlayback() },
                    onCycleSpeechRate = { vm1.cycleSpeechRate() },
                    onDismissAudioMessage = { vm1.clearSpeechMessage() }
                )
            }
        }

        // Wait for ViewModel to load imported PDF
        waitForRealCondition {
            val current = vm1.uiState.value
            if (current is com.example.ui.viewmodel.PdfReaderUiState.Error) {
                throw AssertionError("PdfReaderViewModel entered Error: ${current.messageAr}")
            }
            current is com.example.ui.viewmodel.PdfReaderUiState.Success
        }

        // Attempt audio via UI button on scanned PDF page -> no fabricated speech, shows unavailability notice
        composeTestRule.onNodeWithTag("audio_play_pause_button").performClick()
        waitForRealCondition {
            speechController.state.value.status == SpeechStatus.UNAVAILABLE_NO_TEXT
        }
        composeTestRule.onNodeWithTag("audio_unavailable_notice").assertIsDisplayed()
        assertTrue(speechController.lastSpokenSegments.isEmpty())
        assertTrue(speechController.state.value.statusMessageAr?.contains("لا يتوفر نص موثوق") == true)

        // Move to page index 2 (page 3), wait for Room save, then simulate exiting and reopening reader
        vm1.goToPage(2)
        waitForRealCondition {
            runBlocking { repo.observePdfReadingProgress(imported.bookId).first()?.currentPageIndex == 2 }
        }

        // New ViewModel instance simulates returning to the book later
        val vmReopened = PdfReaderViewModel(
            bookId = imported.bookId,
            curriculumRepository = repo,
            speechController = FakeLessonSpeechController()
        )
        waitForRealCondition {
            val s = vmReopened.uiState.value
            s is com.example.ui.viewmodel.PdfReaderUiState.Success && s.currentPageIndex == 2
        }
        val restored = vmReopened.uiState.value as com.example.ui.viewmodel.PdfReaderUiState.Success
        assertEquals(2, restored.currentPageIndex)
        assertEquals(4, restored.totalPages)
    }

    @Test
    fun `pdf reader supports fullscreen tap toggle, RTL swipe turning, pinch zoom, and single-finger pan without swipe conflict`() {
        val storage = FakePdfStorageWithPages(tempFilesDir, pageCount = 4, extractedTextByPage = mapOf(0 to "النص التجريبي"))
        val repo = DefaultCurriculumRepository(
            dataSource = AssetCurriculumDataSource(context),
            readingProgressDao = db.readingProgressDao(),
            offlinePackageDao = db.offlinePackageDao(),
            importedBookDao = db.importedBookDao(),
            bookCoverDao = db.bookCoverDao(),
            hiddenCatalogBookDao = db.hiddenCatalogBookDao(),
            pdfBookStorageManager = storage,
            securityRepository = InMemorySecurityRepository()
        )
        val imported = runBlocking {
            repo.importPdfBook(
                uri = Uri.parse("content://test/science_book.pdf"),
                gradeNumber = 4,
                titleAr = "كتاب العلوم",
                subjectCode = SubjectCode.SCIENCE
            ).getOrThrow()
        }

        val vm = PdfReaderViewModel(
            bookId = imported.bookId,
            curriculumRepository = repo,
            speechController = FakeLessonSpeechController()
        )

        composeTestRule.setContent {
            val state = vm.uiState.collectAsState().value
            YemenCurriculumTheme {
                PdfReaderScreen(
                    uiState = state,
                    onBackClick = {},
                    onGoToPage = { vm.goToPage(it) },
                    onRequestPageBitmap = { vm.requestPageBitmap(it) },
                    onToggleAudio = { vm.toggleAudioPlayback() },
                    onStopAudio = { vm.stopAudioPlayback() },
                    onCycleSpeechRate = { vm.cycleSpeechRate() },
                    onDismissAudioMessage = { vm.clearSpeechMessage() }
                )
            }
        }

        waitForRealCondition {
            val s = vm.uiState.value
            s is com.example.ui.viewmodel.PdfReaderUiState.Success && s.pageBitmaps.containsKey(0)
        }

        // Fullscreen: bars hidden initially
        assertTrue(composeTestRule.onAllNodesWithTag("reader_floating_top_bar").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("reader_floating_bottom_bar").fetchSemanticsNodes().isEmpty())

        // Tap toggles floating controls
        composeTestRule.onNodeWithTag("reader_page_surface_0").performClick()
        composeTestRule.mainClock.advanceTimeBy(450)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reader_floating_top_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reader_page_indicator").assertTextContains("١ / ٤")

        // Pinch to zoom -> reset_zoom_button appears and single-finger pan does not flip page
        composeTestRule.onNodeWithTag("reader_page_surface_0").performTouchInput {
            pinch(
                start0 = Offset(centerX - 30f, centerY),
                end0 = Offset(centerX - 180f, centerY),
                start1 = Offset(centerX + 30f, centerY),
                end1 = Offset(centerX + 180f, centerY)
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reset_zoom_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("pdf_book_pager").performTouchInput {
            swipeRight()
        }
        composeTestRule.waitForIdle()
        val zoomedState = vm.uiState.value as com.example.ui.viewmodel.PdfReaderUiState.Success
        assertEquals(0, zoomedState.currentPageIndex)

        // Reset zoom -> RTL swipeRight advances smoothly to page 2 (index 1)
        composeTestRule.onNodeWithTag("reset_zoom_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pdf_book_pager").performTouchInput {
            swipeRight()
        }
        waitForRealCondition {
            (vm.uiState.value as? com.example.ui.viewmodel.PdfReaderUiState.Success)?.currentPageIndex == 1
        }
        composeTestRule.onNodeWithTag("reader_page_indicator").assertTextContains("٢ / ٤")
    }

    @Test
    fun `lesson reader persists reading page number across exit and return`() {
        val repo = DefaultCurriculumRepository(
            dataSource = AssetCurriculumDataSource(context),
            readingProgressDao = db.readingProgressDao(),
            offlinePackageDao = db.offlinePackageDao()
        )
        val prefs = InMemoryGradePreferencesRepository(initialGrade = 1)
        val vmFirst = LessonReaderViewModel(
            lessonId = "ye_g1_arabic_u1_l1",
            curriculumRepository = repo,
            gradePreferencesRepository = prefs,
            speechController = FakeLessonSpeechController()
        )

        waitForRealCondition {
            vmFirst.uiState.value is LessonReaderUiState.Success
        }
        vmFirst.goToPage(1)
        waitForRealCondition {
            runBlocking { repo.observeProgressForLesson("ye_g1_arabic_u1_l1").first()?.currentPageIndex == 1 }
        }

        // Reopen a fresh LessonReaderViewModel after exiting
        val vmReopened = LessonReaderViewModel(
            lessonId = "ye_g1_arabic_u1_l1",
            curriculumRepository = repo,
            gradePreferencesRepository = prefs,
            speechController = FakeLessonSpeechController()
        )
        waitForRealCondition {
            val s = vmReopened.uiState.value
            s is LessonReaderUiState.Success && s.currentPageIndex == 1
        }
        val restored = vmReopened.uiState.value as LessonReaderUiState.Success
        assertEquals(1, restored.currentPageIndex)
    }

    private fun waitForRealCondition(timeoutMs: Long = 5000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            composeTestRule.waitForIdle()
            if (condition()) return
            Thread.sleep(25)
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeTestRule.waitForIdle()
        assertTrue("Condition timed out after ${timeoutMs}ms", condition())
    }

    private fun buildSampleThreePageLesson(): CurriculumLesson {
        val provenance = SourceProvenance(
            sourceDocument = "كتاب القراءة التجريبي",
            bookEdition = "النسخة التجريبية",
            printedPageRef = "ص ١-٣",
            originalSourceText = "نص أصلي تجريبي",
            isOriginalSourceUnmodified = true
        )
        return CurriculumLesson(
            stableId = "test_lesson_3pages",
            unitStableId = "test_unit_1",
            bookStableId = "test_book_1",
            gradeNumber = 1,
            lessonNumber = 1,
            titleAr = "الدرس الأول: الحروف",
            summaryAr = "ملخص الدرس",
            verificationStatus = ContentVerificationStatus.STAGING_UNVERIFIED,
            provenance = provenance,
            audioAvailability = AudioAvailability(isEnabled = true, isHumanRecordedVerified = false, noticeAr = ""),
            pages = listOf(
                LessonPage(0, "الصفحة الأولى: البداية", "بِسْمِ اللَّهِ نَبْدَأُ القِرَاءَةَ فِي الكِتَابِ.", "ص ١"),
                LessonPage(1, "الصفحة الثانية: المتابعة", "نَتَعَلَّمُ الحُرُوفَ العَرَبِيَّةَ بِوُضُوحٍ وَجَمَالٍ.", "ص ٢"),
                LessonPage(2, "الصفحة الثالثة: الخاتمة", "نُحَافِظُ عَلَى نَظَافَةِ الكِتَابِ المَدْرَسِيِّ.", "ص ٣")
            )
        )
    }

    private class FakeLessonSpeechController : LessonSpeechController {
        private val _state = MutableStateFlow(SpeechPlaybackState())
        override val state: StateFlow<SpeechPlaybackState> = _state.asStateFlow()

        var lastSpokenSegments: List<String> = emptyList()
            private set

        override fun playOrTogglePause(segments: List<String>) {
            val clean = segments.map { it.trim() }.filter { s -> s.any { it.isLetterOrDigit() } }
            if (clean.isEmpty()) {
                _state.update {
                    it.copy(
                        status = SpeechStatus.UNAVAILABLE_NO_TEXT,
                        currentSegmentIndex = 0,
                        totalSegments = 0,
                        statusMessageAr = "لا يتوفر نص موثوق للقراءة الصوتية في هذه الصفحة (صفحة مصوّرة)"
                    )
                }
                return
            }
            val current = _state.value
            if (current.status == SpeechStatus.PLAYING) {
                _state.update { it.copy(status = SpeechStatus.PAUSED, statusMessageAr = null) }
                return
            }
            if (current.status == SpeechStatus.PAUSED && lastSpokenSegments == clean) {
                _state.update { it.copy(status = SpeechStatus.PLAYING, statusMessageAr = null) }
                return
            }
            lastSpokenSegments = clean
            _state.update {
                it.copy(
                    status = SpeechStatus.PLAYING,
                    currentSegmentIndex = 0,
                    totalSegments = clean.size,
                    statusMessageAr = null
                )
            }
        }

        fun simulateNextSegment() {
            val cur = _state.value
            if (cur.currentSegmentIndex + 1 < cur.totalSegments) {
                _state.update { it.copy(currentSegmentIndex = cur.currentSegmentIndex + 1) }
            }
        }

        override fun stop() {
            _state.update {
                it.copy(
                    status = SpeechStatus.IDLE,
                    currentSegmentIndex = 0,
                    totalSegments = 0,
                    statusMessageAr = null
                )
            }
        }

        override fun setSpeechRate(rate: Float) {
            _state.update { it.copy(speechRate = rate) }
        }

        override fun onPageChanged() {
            stop()
        }

        override fun clearStatusMessage() {
            _state.update { it.copy(statusMessageAr = null) }
        }

        override fun release() = Unit
    }

    private class FakePdfStorageWithPages(
        rootDir: File,
        private val pageCount: Int,
        private val extractedTextByPage: Map<Int, String>
    ) : PdfBookStorageManager {
        private val booksDir = File(rootDir, "pdfs").apply { mkdirs() }
        private val coversDir = File(rootDir, "covers").apply { mkdirs() }

        override suspend fun getDisplayName(uri: Uri): String =
            uri.lastPathSegment ?: "scanned_math.pdf"

        override suspend fun copyPdfToAppStorage(uri: Uri, bookId: String): ImportedPdfCopyResult {
            val pdfFile = File(booksDir, "$bookId.pdf").apply { writeText("%PDF-1.4\n") }
            return ImportedPdfCopyResult(
                pdfFilePath = pdfFile.absolutePath,
                originalFileName = getDisplayName(uri),
                fileSizeBytes = pdfFile.length(),
                pageCount = pageCount
            )
        }

        override suspend fun extractPdfCover(pdfFilePath: String, bookId: String): SavedCoverResult? {
            val coverFile = File(coversDir, "$bookId.png")
            writePng(coverFile, Color.BLUE, 120, 160)
            return SavedCoverResult(coverFile.absolutePath, 120, 160)
        }

        override suspend fun saveCustomCoverFromUri(uri: Uri, bookId: String): SavedCoverResult {
            val coverFile = File(coversDir, "${bookId}_custom.png")
            writePng(coverFile, Color.GREEN, 120, 160)
            return SavedCoverResult(coverFile.absolutePath, 120, 160)
        }

        override suspend fun renderPdfPage(
            pdfFilePath: String,
            pageIndex: Int,
            targetWidthPx: Int
        ): Bitmap {
            val bmp = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888)
            Canvas(bmp).drawColor(Color.WHITE)
            return bmp
        }

        override suspend fun extractPageTextIfReliable(pdfFilePath: String, pageIndex: Int): String? {
            return extractedTextByPage[pageIndex]
        }

        override suspend fun deleteBookFiles(pdfFilePath: String?, coverImagePath: String?) {
            pdfFilePath?.let { File(it).delete() }
            coverImagePath?.let { File(it).delete() }
        }

        private fun writePng(target: File, color: Int, w: Int, h: Int) {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(bmp).drawColor(color)
            FileOutputStream(target).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
            }
            bmp.recycle()
        }
    }

    private class InMemoryGradePreferencesRepository(
        initialGrade: Int?
    ) : GradePreferencesRepository {
        private val state = MutableStateFlow(UserPreferences(initialGrade, 1.0f))
        override val preferencesState: Flow<PreferencesLoadState> = state.map { PreferencesLoadState.Ready(it) }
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
