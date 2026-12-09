package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.curriculum.CurriculumRepository
import com.example.data.model.ManagedBookItem
import com.example.data.security.BookDeletionSecurityRepository
import com.example.data.security.PasswordActionResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SettingsPasswordDialogMode {
    NONE,
    CREATE_FOR_DELETE,
    VERIFY_FOR_DELETE,
    CHANGE_PASSWORD
}

enum class SettingsActiveSection {
    MAIN,
    DELETE_BOOKS,
    BOOK_COVERS
}

data class SettingsUiState(
    val activeSection: SettingsActiveSection = SettingsActiveSection.MAIN,
    val isPasswordConfigured: Boolean = false,
    val isDeleteUnlocked: Boolean = false,
    val passwordDialogMode: SettingsPasswordDialogMode = SettingsPasswordDialogMode.NONE,
    val passwordErrorAr: String? = null,
    val statusMessageAr: String? = null,
    val managedBooks: List<ManagedBookItem> = emptyList(),
    val selectedBookIdForDeletion: String? = null,
    val bookPendingDeleteConfirmation: ManagedBookItem? = null,
    val isBusy: Boolean = false
)

class SettingsViewModel(
    private val curriculumRepository: CurriculumRepository,
    private val securityRepository: BookDeletionSecurityRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    // Kept strictly in memory while the authenticated deletion session is open.
    private var activeSessionPassword: String? = null

    init {
        observeSettingsData()
    }

    private fun observeSettingsData() {
        viewModelScope.launch {
            val catalogFlow = flow {
                emit(curriculumRepository.getCatalog().getOrThrow())
            }

            combine(
                securityRepository.isPasswordConfiguredFlow,
                catalogFlow,
                curriculumRepository.observeAllImportedBooks(),
                curriculumRepository.observeAllCovers(),
                curriculumRepository.observeHiddenCatalogBookIds()
            ) { hasPassword, catalog, importedBooks, coversById, hiddenCatalogIds ->
                val importedItems = importedBooks.map { imported ->
                    ManagedBookItem(
                        bookId = imported.bookId,
                        gradeNumber = imported.gradeNumber,
                        titleAr = imported.titleAr,
                        subtitleAr = "الصف ${imported.gradeNumber} • كتاب PDF مستورد (${imported.pageCount} صفحة)",
                        isImportedPdf = true,
                        subjectCode = imported.subjectCode,
                        coverInfo = coversById[imported.bookId]
                    )
                }
                val catalogItems = catalog.grades.flatMap { grade ->
                    grade.books
                        .filterNot { it.stableId in hiddenCatalogIds }
                        .map { book ->
                            ManagedBookItem(
                                bookId = book.stableId,
                                gradeNumber = book.gradeNumber,
                                titleAr = book.titleAr,
                                subtitleAr = "${grade.titleAr} • كتاب المنهج الأساسي",
                                isImportedPdf = false,
                                subjectCode = book.subjectCode,
                                coverInfo = coversById[book.stableId]
                            )
                        }
                }
                hasPassword to (importedItems + catalogItems)
            }.catch { err ->
                _uiState.update {
                    it.copy(statusMessageAr = err.message ?: "تعذر تحميل قائمة الكتب")
                }
            }.collect { (hasPassword, books) ->
                _uiState.update { current ->
                    val selectedStillExists = books.any { it.bookId == current.selectedBookIdForDeletion }
                    current.copy(
                        isPasswordConfigured = hasPassword,
                        managedBooks = books,
                        selectedBookIdForDeletion = if (selectedStillExists) current.selectedBookIdForDeletion else null
                    )
                }
            }
        }
    }

    fun onDeleteBooksOptionClicked() {
        viewModelScope.launch {
            val configured = securityRepository.isPasswordConfigured()
            _uiState.update {
                it.copy(
                    isPasswordConfigured = configured,
                    passwordErrorAr = null,
                    passwordDialogMode = if (configured) {
                        SettingsPasswordDialogMode.VERIFY_FOR_DELETE
                    } else {
                        SettingsPasswordDialogMode.CREATE_FOR_DELETE
                    }
                )
            }
        }
    }

    fun onChangePasswordOptionClicked() {
        viewModelScope.launch {
            val configured = securityRepository.isPasswordConfigured()
            _uiState.update {
                it.copy(
                    isPasswordConfigured = configured,
                    passwordErrorAr = null,
                    passwordDialogMode = if (configured) {
                        SettingsPasswordDialogMode.CHANGE_PASSWORD
                    } else {
                        SettingsPasswordDialogMode.CREATE_FOR_DELETE
                    }
                )
            }
        }
    }

    fun onOpenBookCoversSection() {
        _uiState.update {
            it.copy(activeSection = SettingsActiveSection.BOOK_COVERS)
        }
    }

    fun dismissPasswordDialog() {
        _uiState.update {
            it.copy(
                passwordDialogMode = SettingsPasswordDialogMode.NONE,
                passwordErrorAr = null
            )
        }
    }

    fun submitCreatePassword(password: String, confirmPassword: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, passwordErrorAr = null) }
            when (val result = securityRepository.createPassword(password, confirmPassword)) {
                is PasswordActionResult.Success -> {
                    activeSessionPassword = password
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            isPasswordConfigured = true,
                            isDeleteUnlocked = true,
                            passwordDialogMode = SettingsPasswordDialogMode.NONE,
                            activeSection = SettingsActiveSection.DELETE_BOOKS,
                            passwordErrorAr = null,
                            statusMessageAr = "تم إنشاء كلمة المرور وتفعيل الحماية"
                        )
                    }
                }
                is PasswordActionResult.Error -> {
                    _uiState.update {
                        it.copy(isBusy = false, passwordErrorAr = result.messageAr)
                    }
                }
            }
        }
    }

    fun submitVerifyPassword(password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, passwordErrorAr = null) }
            val verified = securityRepository.verifyPassword(password)
            if (verified) {
                activeSessionPassword = password
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        isDeleteUnlocked = true,
                        passwordDialogMode = SettingsPasswordDialogMode.NONE,
                        activeSection = SettingsActiveSection.DELETE_BOOKS,
                        passwordErrorAr = null
                    )
                }
            } else {
                activeSessionPassword = null
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        isDeleteUnlocked = false,
                        passwordErrorAr = "كلمة المرور غير صحيحة"
                    )
                }
            }
        }
    }

    fun submitChangePassword(
        currentPassword: String,
        newPassword: String,
        confirmNewPassword: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, passwordErrorAr = null) }
            when (
                val result = securityRepository.changePassword(
                    currentPassword = currentPassword,
                    newPassword = newPassword,
                    confirmNewPassword = confirmNewPassword
                )
            ) {
                is PasswordActionResult.Success -> {
                    if (_uiState.value.isDeleteUnlocked) {
                        activeSessionPassword = newPassword
                    }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            passwordDialogMode = SettingsPasswordDialogMode.NONE,
                            passwordErrorAr = null,
                            statusMessageAr = "تم تغيير كلمة المرور بنجاح"
                        )
                    }
                }
                is PasswordActionResult.Error -> {
                    _uiState.update {
                        it.copy(isBusy = false, passwordErrorAr = result.messageAr)
                    }
                }
            }
        }
    }

    fun selectBookForDeletion(bookId: String) {
        if (!_uiState.value.isDeleteUnlocked) return
        _uiState.update {
            it.copy(selectedBookIdForDeletion = bookId)
        }
    }

    fun requestDeleteConfirmation(book: ManagedBookItem) {
        if (!_uiState.value.isDeleteUnlocked) return
        _uiState.update {
            it.copy(
                selectedBookIdForDeletion = book.bookId,
                bookPendingDeleteConfirmation = book
            )
        }
    }

    fun cancelDeleteConfirmation() {
        _uiState.update {
            it.copy(bookPendingDeleteConfirmation = null)
        }
    }

    fun confirmDeleteSelectedBook() {
        val state = _uiState.value
        val target = state.bookPendingDeleteConfirmation ?: return
        val sessionPassword = activeSessionPassword
        if (!state.isDeleteUnlocked || sessionPassword.isNullOrEmpty()) {
            _uiState.update {
                it.copy(
                    bookPendingDeleteConfirmation = null,
                    isDeleteUnlocked = false,
                    activeSection = SettingsActiveSection.MAIN,
                    statusMessageAr = "يجب التحقق من كلمة المرور أولاً قبل حذف أي كتاب"
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = curriculumRepository.deleteBookWithPassword(
                bookId = target.bookId,
                isImportedPdf = target.isImportedPdf,
                password = sessionPassword
            )
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            bookPendingDeleteConfirmation = null,
                            selectedBookIdForDeletion = null,
                            statusMessageAr = "تم حذف كتاب «${target.titleAr}» بنجاح"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            bookPendingDeleteConfirmation = null,
                            statusMessageAr = err.message ?: "تعذر حذف الكتاب"
                        )
                    }
                }
            )
        }
    }

    fun returnToSettingsMain() {
        activeSessionPassword = null
        _uiState.update {
            it.copy(
                activeSection = SettingsActiveSection.MAIN,
                isDeleteUnlocked = false,
                selectedBookIdForDeletion = null,
                bookPendingDeleteConfirmation = null
            )
        }
    }

    fun setCustomBookCover(bookId: String, imageUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            curriculumRepository.setCustomBookCover(bookId, imageUri).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessageAr = "تم تحديث صورة غلاف الكتاب بنجاح"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessageAr = err.message ?: "تعذر حفظ صورة الغلاف"
                        )
                    }
                }
            )
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessageAr = null) }
    }

    override fun onCleared() {
        activeSessionPassword = null
        super.onCleared()
    }

    companion object {
        fun factory(
            curriculumRepository: CurriculumRepository,
            securityRepository: BookDeletionSecurityRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SettingsViewModel(curriculumRepository, securityRepository) as T
            }
        }
    }
}
