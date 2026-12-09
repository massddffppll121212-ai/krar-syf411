package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.curriculum.CurriculumRepository
import com.example.data.local.db.ReadingProgressEntity
import com.example.data.model.BookCoverInfo
import com.example.data.model.GradeCurriculum
import com.example.data.model.ImportedPdfBook
import com.example.data.model.SubjectCode
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface GradeHomeUiState {
    data object Loading : GradeHomeUiState
    data class Success(
        val gradeCurriculum: GradeCurriculum,
        val catalogNoticeAr: String,
        val catalogVersion: String,
        val progressByLessonId: Map<String, ReadingProgressEntity>,
        val importedBooks: List<ImportedPdfBook> = emptyList(),
        val coverByBookId: Map<String, BookCoverInfo> = emptyMap()
    ) : GradeHomeUiState

    data class Error(val messageAr: String) : GradeHomeUiState
}

data class PdfImportDialogState(
    val uri: Uri? = null,
    val suggestedTitle: String = "",
    val targetGradeNumber: Int = 1,
    val subjectCode: SubjectCode = SubjectCode.OTHER,
    val isImporting: Boolean = false,
    val errorMessageAr: String? = null,
    val successMessageAr: String? = null
)

class GradeHomeViewModel(
    private val gradeNumber: Int,
    private val curriculumRepository: CurriculumRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<GradeHomeUiState>(GradeHomeUiState.Loading)
    val uiState: StateFlow<GradeHomeUiState> = _uiState.asStateFlow()

    private val _importState = MutableStateFlow(PdfImportDialogState(targetGradeNumber = gradeNumber))
    val importState: StateFlow<PdfImportDialogState> = _importState.asStateFlow()

    private var loadJob: Job? = null

    init {
        loadGradeData()
    }

    fun loadGradeData() {
        loadJob?.cancel()
        _uiState.value = GradeHomeUiState.Loading
        loadJob = viewModelScope.launch {
            val catalogFlow = flow {
                val catalog = curriculumRepository.getCatalog().getOrThrow()
                val grade = catalog.grades.firstOrNull { it.gradeNumber == gradeNumber }
                    ?: error("تعذر العثور على بيانات الصف الدراسي")
                emit(Triple(grade, catalog.noticeAr, catalog.catalogVersion))
            }

            combine(
                catalogFlow,
                curriculumRepository.observeProgressForGrade(gradeNumber),
                curriculumRepository.observeImportedBooksForGrade(gradeNumber),
                curriculumRepository.observeAllCovers(),
                curriculumRepository.observeHiddenCatalogBookIds()
            ) { (grade, notice, version), progressMap, importedBooks, covers, hiddenIds ->
                val visibleGrade = grade.copy(
                    books = grade.books.filterNot { it.stableId in hiddenIds }
                )
                GradeHomeUiState.Success(
                    gradeCurriculum = visibleGrade,
                    catalogNoticeAr = notice,
                    catalogVersion = version,
                    progressByLessonId = progressMap,
                    importedBooks = importedBooks,
                    coverByBookId = covers
                ) as GradeHomeUiState
            }.catch { throwable ->
                emit(
                    GradeHomeUiState.Error(
                        throwable.message ?: "تعذر تحميل مواد الصف الدراسي"
                    )
                )
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    fun preparePdfImport(uri: Uri) {
        viewModelScope.launch {
            val suggestedTitle = curriculumRepository.readSuggestedPdfTitle(uri)
            _importState.value = PdfImportDialogState(
                uri = uri,
                suggestedTitle = suggestedTitle,
                targetGradeNumber = gradeNumber,
                subjectCode = SubjectCode.OTHER,
                isImporting = false,
                errorMessageAr = null,
                successMessageAr = null
            )
        }
    }

    fun cancelPdfImport() {
        _importState.update {
            PdfImportDialogState(targetGradeNumber = gradeNumber)
        }
    }

    fun clearImportFeedback() {
        _importState.update { it.copy(errorMessageAr = null, successMessageAr = null) }
    }

    fun confirmPdfImport(
        titleAr: String,
        targetGradeNumber: Int,
        subjectCode: SubjectCode
    ) {
        val pendingUri = _importState.value.uri ?: return
        if (titleAr.isBlank()) {
            _importState.update { it.copy(errorMessageAr = "يرجى إدخال اسم الكتاب") }
            return
        }
        viewModelScope.launch {
            _importState.update { it.copy(isImporting = true, errorMessageAr = null) }
            val result = curriculumRepository.importPdfBook(
                uri = pendingUri,
                gradeNumber = targetGradeNumber,
                titleAr = titleAr.trim(),
                subjectCode = subjectCode
            )
            result.fold(
                onSuccess = { imported ->
                    _importState.value = PdfImportDialogState(
                        targetGradeNumber = gradeNumber,
                        successMessageAr = "تم حفظ كتاب «${imported.titleAr}» بنجاح"
                    )
                },
                onFailure = { err ->
                    _importState.update {
                        it.copy(
                            isImporting = false,
                            errorMessageAr = err.message ?: "تعذر استيراد ملف PDF"
                        )
                    }
                }
            )
        }
    }

    companion object {
        fun factory(
            gradeNumber: Int,
            curriculumRepository: CurriculumRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return GradeHomeViewModel(gradeNumber, curriculumRepository) as T
            }
        }
    }
}
