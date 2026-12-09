package com.example.ui.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.audio.LessonSpeechController
import com.example.audio.SpeechPlaybackState
import com.example.audio.splitArabicEducationalText
import com.example.data.curriculum.CurriculumRepository
import com.example.data.model.ImportedPdfBook
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface PdfReaderUiState {
    data object Loading : PdfReaderUiState
    data class Success(
        val book: ImportedPdfBook,
        val currentPageIndex: Int,
        val totalPages: Int,
        val pageBitmaps: Map<Int, Bitmap>,
        val speechState: SpeechPlaybackState
    ) : PdfReaderUiState

    data class Error(val messageAr: String) : PdfReaderUiState
}

class PdfReaderViewModel(
    private val bookId: String,
    private val curriculumRepository: CurriculumRepository,
    private val speechController: LessonSpeechController
) : ViewModel() {

    private val _uiState = MutableStateFlow<PdfReaderUiState>(PdfReaderUiState.Loading)
    val uiState: StateFlow<PdfReaderUiState> = _uiState.asStateFlow()

    private val pageCache = MutableStateFlow<Map<Int, Bitmap>>(emptyMap())
    private val activeRenderIndices = mutableSetOf<Int>()
    private var prefetchJob: Job? = null
    private var lastPrefetchedCenter: Int? = null

    init {
        observeBook()
    }

    private fun observeBook() {
        viewModelScope.launch {
            combine(
                curriculumRepository.observeImportedBookById(bookId),
                curriculumRepository.observePdfReadingProgress(bookId),
                pageCache,
                speechController.state
            ) { book, progress, cachedBitmaps, speech ->
                if (book == null) {
                    PdfReaderUiState.Error("الكتاب غير موجود أو تم حذفه")
                } else {
                    val total = book.pageCount.coerceAtLeast(1)
                    val pageIdx = (progress?.currentPageIndex ?: 0).coerceIn(0, total - 1)
                    if (lastPrefetchedCenter != pageIdx) {
                        lastPrefetchedCenter = pageIdx
                        ensurePagesCached(book, pageIdx, total)
                    }
                    PdfReaderUiState.Success(
                        book = book,
                        currentPageIndex = pageIdx,
                        totalPages = total,
                        pageBitmaps = cachedBitmaps,
                        speechState = speech
                    )
                }
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    fun requestPageBitmap(pageIndex: Int) {
        val current = _uiState.value as? PdfReaderUiState.Success ?: return
        if (pageIndex !in 0 until current.totalPages) return
        if (pageCache.value.containsKey(pageIndex) || pageIndex in activeRenderIndices) return

        viewModelScope.launch {
            renderAndCacheSinglePage(current.book, pageIndex, current.currentPageIndex)
        }
    }

    private fun ensurePagesCached(book: ImportedPdfBook, centerIndex: Int, totalPages: Int) {
        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch {
            val targets = listOf(centerIndex, centerIndex + 1, centerIndex - 1)
                .distinct()
                .filter { it in 0 until totalPages }

            for (idx in targets) {
                if (!pageCache.value.containsKey(idx)) {
                    renderAndCacheSinglePage(book, idx, centerIndex)
                }
            }
        }
    }

    private suspend fun renderAndCacheSinglePage(
        book: ImportedPdfBook,
        pageIndex: Int,
        centerIndex: Int
    ) {
        if (!activeRenderIndices.add(pageIndex)) return
        try {
            val result = curriculumRepository.renderPdfPage(
                pdfFilePath = book.pdfFilePath,
                pageIndex = pageIndex,
                targetWidthPx = 1080
            )
            result.onSuccess { bitmap ->
                pageCache.update { existing ->
                    val updated = LinkedHashMap(existing)
                    updated[pageIndex] = bitmap
                    // Keep at most 5 nearby pages cached in memory for low-RAM devices
                    if (updated.size > MAX_CACHED_PAGES) {
                        val keysToEvict = updated.keys
                            .sortedByDescending { kotlin.math.abs(it - centerIndex) }
                            .take(updated.size - MAX_CACHED_PAGES)
                        keysToEvict.forEach { updated.remove(it) }
                    }
                    updated
                }
            }
        } finally {
            activeRenderIndices.remove(pageIndex)
        }
    }

    fun goToPage(pageIndex: Int) {
        val current = _uiState.value as? PdfReaderUiState.Success ?: return
        val clamped = pageIndex.coerceIn(0, (current.totalPages - 1).coerceAtLeast(0))
        if (clamped == current.currentPageIndex) return

        speechController.onPageChanged()
        viewModelScope.launch {
            curriculumRepository.savePdfReadingPage(current.book, clamped)
        }
    }

    fun toggleAudioPlayback() {
        val current = _uiState.value as? PdfReaderUiState.Success ?: return
        viewModelScope.launch {
            val text = curriculumRepository.extractPdfPageTextIfReliable(
                pdfFilePath = current.book.pdfFilePath,
                pageIndex = current.currentPageIndex
            )
            val segments = splitArabicEducationalText(heading = null, body = text)
            speechController.playOrTogglePause(segments)
        }
    }

    fun stopAudioPlayback() {
        speechController.stop()
    }

    fun cycleSpeechRate() {
        val currentRate = speechController.state.value.speechRate
        val nextRate = when {
            currentRate < 0.9f -> 1.0f
            currentRate < 1.15f -> 1.25f
            else -> 0.75f
        }
        speechController.setSpeechRate(nextRate)
    }

    fun clearSpeechMessage() {
        speechController.clearStatusMessage()
    }

    override fun onCleared() {
        speechController.release()
        super.onCleared()
    }

    companion object {
        private const val MAX_CACHED_PAGES = 5

        fun factory(
            bookId: String,
            curriculumRepository: CurriculumRepository,
            speechController: LessonSpeechController
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return PdfReaderViewModel(bookId, curriculumRepository, speechController) as T
            }
        }
    }
}
