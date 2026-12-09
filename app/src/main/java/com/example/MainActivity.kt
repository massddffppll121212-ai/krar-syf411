package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.components.LoadingStateView
import com.example.ui.screens.BookUnitsScreen
import com.example.ui.screens.GradeHomeScreen
import com.example.ui.screens.GradeSelectionScreen
import com.example.ui.screens.LessonReaderScreen
import com.example.ui.screens.PdfReaderScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.YemenCurriculumTheme
import com.example.ui.viewmodel.AppLaunchUiState
import com.example.ui.viewmodel.AppLaunchViewModel
import com.example.ui.viewmodel.BookUnitsViewModel
import com.example.ui.viewmodel.GradeHomeViewModel
import com.example.ui.viewmodel.LessonReaderViewModel
import com.example.ui.viewmodel.PdfReaderViewModel
import com.example.ui.viewmodel.SettingsViewModel

object AppRoutes {
    const val GRADE_SELECTION = "grade_selection"
    const val GRADE_HOME_PATTERN = "grade_home/{gradeNumber}"
    const val BOOK_UNITS_PATTERN = "book_units/{bookId}"
    const val LESSON_READER_PATTERN = "lesson_reader/{lessonId}"
    const val PDF_READER_PATTERN = "pdf_reader/{bookId}"
    const val SETTINGS = "settings"

    fun gradeHome(gradeNumber: Int) = "grade_home/$gradeNumber"
    fun bookUnits(bookId: String) = "book_units/$bookId"
    fun lessonReader(lessonId: String) = "lesson_reader/$lessonId"
    fun pdfReader(bookId: String) = "pdf_reader/$bookId"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as YemenCurriculumApp).container
        setContent {
            YemenCurriculumTheme {
                YemenCurriculumAppRoot(container = container)
            }
        }
    }
}

@Composable
fun YemenCurriculumAppRoot(
    container: AppContainer
) {
    val launchViewModel: AppLaunchViewModel = viewModel(
        factory = AppLaunchViewModel.factory(container.gradePreferencesRepository)
    )
    val launchState by launchViewModel.launchState.collectAsStateWithLifecycle()

    when (val state = launchState) {
        is AppLaunchUiState.Loading -> {
            LoadingStateView()
        }
        is AppLaunchUiState.NeedsGradeSelection,
        is AppLaunchUiState.GradeSelected -> {
            val initialDestination = remember {
                when (state) {
                    is AppLaunchUiState.GradeSelected -> AppRoutes.gradeHome(state.gradeNumber)
                    else -> AppRoutes.GRADE_SELECTION
                }
            }
            val currentSavedGrade = (state as? AppLaunchUiState.GradeSelected)?.gradeNumber
            val navController = rememberNavController()

            NavHost(
                navController = navController,
                startDestination = initialDestination
            ) {
                composable(AppRoutes.GRADE_SELECTION) {
                    val canGoBack = navController.previousBackStackEntry != null
                    GradeSelectionScreen(
                        currentSelectedGrade = currentSavedGrade,
                        canGoBack = canGoBack,
                        onBackClick = { navController.popBackStack() },
                        onGradeSelected = { selectedGrade ->
                            launchViewModel.selectGrade(selectedGrade) {
                                navController.navigate(AppRoutes.gradeHome(selectedGrade)) {
                                    popUpTo(0) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        }
                    )
                }

                composable(
                    route = AppRoutes.GRADE_HOME_PATTERN,
                    arguments = listOf(navArgument("gradeNumber") { type = NavType.IntType })
                ) { backStackEntry ->
                    val gradeNumber = backStackEntry.arguments?.getInt("gradeNumber") ?: 1
                    val vm: GradeHomeViewModel = viewModel(
                        key = "grade_home_$gradeNumber",
                        factory = GradeHomeViewModel.factory(
                            gradeNumber = gradeNumber,
                            curriculumRepository = container.curriculumRepository
                        )
                    )
                    val uiState by vm.uiState.collectAsStateWithLifecycle()
                    val importState by vm.importState.collectAsStateWithLifecycle()
                    GradeHomeScreen(
                        uiState = uiState,
                        importState = importState,
                        onRetry = { vm.loadGradeData() },
                        onChangeGradeClick = {
                            navController.navigate(AppRoutes.GRADE_SELECTION)
                        },
                        onSettingsClick = {
                            navController.navigate(AppRoutes.SETTINGS)
                        },
                        onBookClick = { bookId ->
                            navController.navigate(AppRoutes.bookUnits(bookId))
                        },
                        onImportedBookClick = { bookId ->
                            navController.navigate(AppRoutes.pdfReader(bookId))
                        },
                        onPdfUriPicked = { uri -> vm.preparePdfImport(uri) },
                        onConfirmPdfImport = { title, targetGrade, subject ->
                            vm.confirmPdfImport(title, targetGrade, subject)
                        },
                        onCancelPdfImport = { vm.cancelPdfImport() },
                        onClearImportFeedback = { vm.clearImportFeedback() }
                    )
                }

                composable(
                    route = AppRoutes.BOOK_UNITS_PATTERN,
                    arguments = listOf(navArgument("bookId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val bookId = backStackEntry.arguments?.getString("bookId").orEmpty()
                    val vm: BookUnitsViewModel = viewModel(
                        key = "book_units_$bookId",
                        factory = BookUnitsViewModel.factory(
                            bookId = bookId,
                            curriculumRepository = container.curriculumRepository
                        )
                    )
                    val uiState by vm.uiState.collectAsStateWithLifecycle()
                    BookUnitsScreen(
                        uiState = uiState,
                        onBackClick = { navController.popBackStack() },
                        onRetry = { vm.loadBook() },
                        onLessonClick = { lessonId ->
                            navController.navigate(AppRoutes.lessonReader(lessonId))
                        },
                        onPickCoverUri = { uri -> vm.updateBookCover(uri) },
                        onClearCoverMessage = { vm.clearCoverMessage() }
                    )
                }

                composable(
                    route = AppRoutes.LESSON_READER_PATTERN,
                    arguments = listOf(navArgument("lessonId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val lessonId = backStackEntry.arguments?.getString("lessonId").orEmpty()
                    val speechController = remember(lessonId) {
                        container.createLessonSpeechController()
                    }
                    val vm: LessonReaderViewModel = viewModel(
                        key = "lesson_reader_$lessonId",
                        factory = LessonReaderViewModel.factory(
                            lessonId = lessonId,
                            curriculumRepository = container.curriculumRepository,
                            gradePreferencesRepository = container.gradePreferencesRepository,
                            speechController = speechController
                        )
                    )
                    val uiState by vm.uiState.collectAsStateWithLifecycle()
                    LessonReaderScreen(
                        uiState = uiState,
                        onBackClick = { navController.popBackStack() },
                        onRetry = { vm.loadLesson() },
                        onGoToPage = { pageIndex -> vm.goToPage(pageIndex) },
                        onMarkCompleted = { vm.markCompleted() },
                        onIncreaseFont = { vm.increaseFontScale() },
                        onDecreaseFont = { vm.decreaseFontScale() },
                        onToggleAudio = { vm.toggleAudioPlayback() },
                        onStopAudio = { vm.stopAudioPlayback() },
                        onCycleSpeechRate = { vm.cycleSpeechRate() },
                        onDismissAudioMessage = { vm.clearSpeechMessage() }
                    )
                }

                composable(
                    route = AppRoutes.PDF_READER_PATTERN,
                    arguments = listOf(navArgument("bookId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val bookId = backStackEntry.arguments?.getString("bookId").orEmpty()
                    val speechController = remember(bookId) {
                        container.createLessonSpeechController()
                    }
                    val vm: PdfReaderViewModel = viewModel(
                        key = "pdf_reader_$bookId",
                        factory = PdfReaderViewModel.factory(
                            bookId = bookId,
                            curriculumRepository = container.curriculumRepository,
                            speechController = speechController
                        )
                    )
                    val uiState by vm.uiState.collectAsStateWithLifecycle()
                    PdfReaderScreen(
                        uiState = uiState,
                        onBackClick = { navController.popBackStack() },
                        onGoToPage = { pageIdx -> vm.goToPage(pageIdx) },
                        onRequestPageBitmap = { pageIdx -> vm.requestPageBitmap(pageIdx) },
                        onToggleAudio = { vm.toggleAudioPlayback() },
                        onStopAudio = { vm.stopAudioPlayback() },
                        onCycleSpeechRate = { vm.cycleSpeechRate() },
                        onDismissAudioMessage = { vm.clearSpeechMessage() }
                    )
                }

                composable(AppRoutes.SETTINGS) {
                    val vm: SettingsViewModel = viewModel(
                        key = "settings_screen",
                        factory = SettingsViewModel.factory(
                            curriculumRepository = container.curriculumRepository,
                            securityRepository = container.bookDeletionSecurityRepository
                        )
                    )
                    val uiState by vm.uiState.collectAsStateWithLifecycle()
                    SettingsScreen(
                        uiState = uiState,
                        onBackClick = {
                            vm.returnToSettingsMain()
                            navController.popBackStack()
                        },
                        onReturnToSettingsMain = { vm.returnToSettingsMain() },
                        onDeleteBooksOptionClick = { vm.onDeleteBooksOptionClicked() },
                        onChangePasswordOptionClick = { vm.onChangePasswordOptionClicked() },
                        onOpenBookCoversClick = { vm.onOpenBookCoversSection() },
                        onDismissPasswordDialog = { vm.dismissPasswordDialog() },
                        onSubmitCreatePassword = { pwd, confirm -> vm.submitCreatePassword(pwd, confirm) },
                        onSubmitVerifyPassword = { pwd -> vm.submitVerifyPassword(pwd) },
                        onSubmitChangePassword = { current, next, confirm ->
                            vm.submitChangePassword(current, next, confirm)
                        },
                        onSelectBookForDeletion = { bookId -> vm.selectBookForDeletion(bookId) },
                        onRequestDeleteConfirmation = { book -> vm.requestDeleteConfirmation(book) },
                        onConfirmDeleteBook = { vm.confirmDeleteSelectedBook() },
                        onCancelDeleteConfirmation = { vm.cancelDeleteConfirmation() },
                        onSetCustomBookCover = { bookId, uri -> vm.setCustomBookCover(bookId, uri) },
                        onClearStatusMessage = { vm.clearStatusMessage() }
                    )
                }
            }
        }
    }
}
