package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ManagedBookItem
import com.example.ui.components.BookCoverThumbnail
import com.example.ui.components.BrandTopBar
import com.example.ui.viewmodel.SettingsActiveSection
import com.example.ui.viewmodel.SettingsPasswordDialogMode
import com.example.ui.viewmodel.SettingsUiState

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onBackClick: () -> Unit,
    onReturnToSettingsMain: () -> Unit,
    onDeleteBooksOptionClick: () -> Unit,
    onChangePasswordOptionClick: () -> Unit,
    onOpenBookCoversClick: () -> Unit,
    onDismissPasswordDialog: () -> Unit,
    onSubmitCreatePassword: (String, String) -> Unit,
    onSubmitVerifyPassword: (String) -> Unit,
    onSubmitChangePassword: (String, String, String) -> Unit,
    onSelectBookForDeletion: (String) -> Unit,
    onRequestDeleteConfirmation: (ManagedBookItem) -> Unit,
    onConfirmDeleteBook: () -> Unit,
    onCancelDeleteConfirmation: () -> Unit,
    onSetCustomBookCover: (bookId: String, imageUri: android.net.Uri) -> Unit,
    onClearStatusMessage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingCoverBookId by remember { mutableStateOf<String?>(null) }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val targetBookId = pendingCoverBookId
        pendingCoverBookId = null
        if (uri != null && !targetBookId.isNullOrBlank()) {
            onSetCustomBookCover(targetBookId, uri)
        }
    }

    LaunchedEffect(uiState.statusMessageAr) {
        val msg = uiState.statusMessageAr
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onClearStatusMessage()
        }
    }

    BackHandler(enabled = uiState.activeSection != SettingsActiveSection.MAIN) {
        onReturnToSettingsMain()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (uiState.activeSection == SettingsActiveSection.DELETE_BOOKS && uiState.isDeleteUnlocked) {
                val selectedBook = uiState.managedBooks.firstOrNull {
                    it.bookId == uiState.selectedBookIdForDeletion
                }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(16.dp)
                    ) {
                        Button(
                            onClick = { selectedBook?.let(onRequestDeleteConfirmation) },
                            enabled = selectedBook != null && !uiState.isBusy,
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("request_delete_selected_book_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteForever,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (selectedBook != null) {
                                    "حذف «${selectedBook.titleAr}»"
                                } else {
                                    "اختر كتاباً للحذف"
                                }
                            )
                        }
                    }
                }
            }
        },
        topBar = {
            BrandTopBar(
                showBackButton = true,
                onBackClick = {
                    if (uiState.activeSection != SettingsActiveSection.MAIN) {
                        onReturnToSettingsMain()
                    } else {
                        onBackClick()
                    }
                },
                backTestTag = "settings_back_button"
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            when (uiState.activeSection) {
                SettingsActiveSection.MAIN -> SettingsMainSection(
                    isPasswordConfigured = uiState.isPasswordConfigured,
                    onDeleteBooksOptionClick = onDeleteBooksOptionClick,
                    onChangePasswordOptionClick = onChangePasswordOptionClick,
                    onOpenBookCoversClick = onOpenBookCoversClick
                )

                SettingsActiveSection.DELETE_BOOKS -> {
                    if (uiState.isDeleteUnlocked) {
                        DeleteBooksProtectedSection(
                            books = uiState.managedBooks,
                            selectedBookId = uiState.selectedBookIdForDeletion,
                            onSelectBook = onSelectBookForDeletion
                        )
                    } else {
                        SettingsMainSection(
                            isPasswordConfigured = uiState.isPasswordConfigured,
                            onDeleteBooksOptionClick = onDeleteBooksOptionClick,
                            onChangePasswordOptionClick = onChangePasswordOptionClick,
                            onOpenBookCoversClick = onOpenBookCoversClick
                        )
                    }
                }

                SettingsActiveSection.BOOK_COVERS -> BookCoversManagementSection(
                    books = uiState.managedBooks,
                    onPickCoverForBook = { bookId ->
                        pendingCoverBookId = bookId
                        coverPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )
            }
        }
    }

    when (uiState.passwordDialogMode) {
        SettingsPasswordDialogMode.CREATE_FOR_DELETE -> CreatePasswordDialog(
            errorMessage = uiState.passwordErrorAr,
            isBusy = uiState.isBusy,
            onConfirm = onSubmitCreatePassword,
            onDismiss = onDismissPasswordDialog
        )

        SettingsPasswordDialogMode.VERIFY_FOR_DELETE -> VerifyPasswordDialog(
            errorMessage = uiState.passwordErrorAr,
            isBusy = uiState.isBusy,
            onConfirm = onSubmitVerifyPassword,
            onDismiss = onDismissPasswordDialog
        )

        SettingsPasswordDialogMode.CHANGE_PASSWORD -> ChangePasswordDialog(
            errorMessage = uiState.passwordErrorAr,
            isBusy = uiState.isBusy,
            onConfirm = onSubmitChangePassword,
            onDismiss = onDismissPasswordDialog
        )

        SettingsPasswordDialogMode.NONE -> Unit
    }

    val pendingDeleteBook = uiState.bookPendingDeleteConfirmation
    if (pendingDeleteBook != null && uiState.isDeleteUnlocked) {
        ConfirmDeleteBookDialog(
            book = pendingDeleteBook,
            isBusy = uiState.isBusy,
            onConfirmDelete = onConfirmDeleteBook,
            onCancel = onCancelDeleteConfirmation
        )
    }
}

@Composable
private fun SettingsMainSection(
    isPasswordConfigured: Boolean,
    onDeleteBooksOptionClick: () -> Unit,
    onChangePasswordOptionClick: () -> Unit,
    onOpenBookCoversClick: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.testTag("settings_screen_title")
            )
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.book_management_section),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("section_book_management")
            )
        }

        item {
            SettingsActionCard(
                title = stringResource(R.string.delete_books_option),
                subtitle = if (isPasswordConfigured) {
                    "محمي بكلمة مرور — يتطلب التحقق قبل عرض قائمة الحذف"
                } else {
                    "يتطلب إنشاء كلمة مرور قبل السماح بحذف أي كتاب"
                },
                icon = Icons.Filled.DeleteForever,
                isDestructive = true,
                testTag = "settings_delete_books_option",
                onClick = onDeleteBooksOptionClick
            )
        }

        item {
            SettingsActionCard(
                title = stringResource(R.string.change_password_option),
                subtitle = if (isPasswordConfigured) {
                    "تحديث كلمة مرور حماية حذف الكتب بعد التحقق من الحالية"
                } else {
                    "إنشاء كلمة مرور لحماية حذف الكتب"
                },
                icon = Icons.Filled.Key,
                isDestructive = false,
                testTag = "settings_change_password_option",
                onClick = onChangePasswordOptionClick
            )
        }

        item {
            SettingsActionCard(
                title = stringResource(R.string.book_covers_option),
                subtitle = "إضافة أو تحديث صورة الغلاف الرسمية لكل كتاب وربطها بمعرّفه",
                icon = Icons.Filled.Image,
                isDestructive = false,
                testTag = "settings_book_covers_option",
                onClick = onOpenBookCoversClick
            )
        }
    }
}

@Composable
private fun SettingsActionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isDestructive: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val accentColor = if (isDestructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }
    val iconBg = if (isDestructive) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }

    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = iconBg,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DeleteBooksProtectedSection(
    books: List<ManagedBookItem>,
    selectedBookId: String?,
    onSelectBook: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
    ) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "تم التحقق من كلمة المرور. حدد الكتاب المطلوب ثم اضغط «حذف الكتاب المحدد» للتأكيد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.testTag("delete_books_unlocked_banner")
                )
            }
        }

        if (books.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "لا توجد كتب متاحة للحذف حالياً.",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("delete_books_list")
            ) {
                items(
                    items = books,
                    key = { it.bookId }
                ) { book ->
                    val isSelected = book.bookId == selectedBookId
                    Card(
                        onClick = { onSelectBook(book.bookId) },
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.outline
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_book_item_${book.bookId}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { onSelectBook(book.bookId) },
                                modifier = Modifier.testTag("select_delete_radio_${book.bookId}")
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            BookCoverThumbnail(
                                bookId = book.bookId,
                                bookTitle = book.titleAr,
                                subjectCode = book.subjectCode,
                                coverInfo = book.coverInfo,
                                coverWidth = 48.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = book.titleAr,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = book.subtitleAr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookCoversManagementSection(
    books: List<ManagedBookItem>,
    onPickCoverForBook: (String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
    ) {
        item {
            Text(
                text = stringResource(R.string.book_covers_option),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "كل صورة غلاف تُحفظ وتُربط بمعرّف الكتاب الخاص بها فقط دون اختلاط.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(
            items = books,
            key = { "cover_${it.bookId}" }
        ) { book ->
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BookCoverThumbnail(
                        bookId = book.bookId,
                        bookTitle = book.titleAr,
                        subjectCode = book.subjectCode,
                        coverInfo = book.coverInfo,
                        coverWidth = 54.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = book.titleAr,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = book.subtitleAr,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { onPickCoverForBook(book.bookId) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("set_cover_button_${book.bookId}")
                    ) {
                        Text("تعيين غلاف")
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatePasswordDialog(
    errorMessage: String?,
    isBusy: Boolean,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        modifier = Modifier.testTag("create_password_dialog"),
        title = { Text("إنشاء كلمة مرور لحماية الحذف") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "لم يتم تعيين كلمة مرور بعد. أنشئ كلمة مرور (٤ أحرف أو أرقام على الأقل) لحماية حذف الكتب.",
                    style = MaterialTheme.typography.bodySmall
                )
                PasswordOutlinedField(
                    value = password,
                    onValueChange = { password = it },
                    label = "كلمة المرور الجديدة",
                    showPassword = showPassword,
                    onToggleVisibility = { showPassword = !showPassword },
                    testTag = "create_password_input"
                )
                PasswordOutlinedField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = "تأكيد كلمة المرور",
                    showPassword = showPassword,
                    onToggleVisibility = { showPassword = !showPassword },
                    testTag = "create_password_confirm_input"
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("password_error_text")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(password, confirmPassword) },
                enabled = !isBusy,
                modifier = Modifier.testTag("submit_create_password_button")
            ) {
                Text("حفظ والدخول")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
                modifier = Modifier.testTag("cancel_password_dialog_button")
            ) {
                Text(stringResource(R.string.cancel_action))
            }
        }
    )
}

@Composable
private fun VerifyPasswordDialog(
    errorMessage: String?,
    isBusy: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        modifier = Modifier.testTag("verify_password_dialog"),
        title = { Text("أدخل كلمة المرور") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "أدخل كلمة مرور حماية الكتب للوصول إلى قائمة الحذف.",
                    style = MaterialTheme.typography.bodySmall
                )
                PasswordOutlinedField(
                    value = password,
                    onValueChange = { password = it },
                    label = "كلمة المرور",
                    showPassword = showPassword,
                    onToggleVisibility = { showPassword = !showPassword },
                    testTag = "verify_password_input"
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("password_error_text")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(password) },
                enabled = !isBusy,
                modifier = Modifier.testTag("submit_verify_password_button")
            ) {
                Text("تحقق ودخول")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
                modifier = Modifier.testTag("cancel_password_dialog_button")
            ) {
                Text(stringResource(R.string.cancel_action))
            }
        }
    )
}

@Composable
private fun ChangePasswordDialog(
    errorMessage: String?,
    isBusy: Boolean,
    onConfirm: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmNewPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        modifier = Modifier.testTag("change_password_dialog"),
        title = { Text("تغيير كلمة المرور") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PasswordOutlinedField(
                    value = currentPassword,
                    onValueChange = { currentPassword = it },
                    label = "كلمة المرور الحالية",
                    showPassword = showPassword,
                    onToggleVisibility = { showPassword = !showPassword },
                    testTag = "current_password_input"
                )
                PasswordOutlinedField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = "كلمة المرور الجديدة",
                    showPassword = showPassword,
                    onToggleVisibility = { showPassword = !showPassword },
                    testTag = "new_password_input"
                )
                PasswordOutlinedField(
                    value = confirmNewPassword,
                    onValueChange = { confirmNewPassword = it },
                    label = "تأكيد كلمة المرور الجديدة",
                    showPassword = showPassword,
                    onToggleVisibility = { showPassword = !showPassword },
                    testTag = "confirm_new_password_input"
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("password_error_text")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(currentPassword, newPassword, confirmNewPassword) },
                enabled = !isBusy,
                modifier = Modifier.testTag("submit_change_password_button")
            ) {
                Text("تحديث كلمة المرور")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
                modifier = Modifier.testTag("cancel_password_dialog_button")
            ) {
                Text(stringResource(R.string.cancel_action))
            }
        }
    )
}

@Composable
private fun PasswordOutlinedField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    showPassword: Boolean,
    onToggleVisibility: () -> Unit,
    testTag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = onToggleVisibility) {
                Icon(
                    imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (showPassword) "إخفاء كلمة المرور" else "إظهار كلمة المرور"
                )
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}

@Composable
private fun ConfirmDeleteBookDialog(
    book: ManagedBookItem,
    isBusy: Boolean,
    onConfirmDelete: () -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isBusy) onCancel() },
        modifier = Modifier.testTag("confirm_delete_dialog"),
        title = {
            Text(
                text = "تأكيد حذف الكتاب",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "هل أنت متأكد من حذف كتاب «${book.titleAr}»؟",
                style = MaterialTheme.typography.bodyLarge
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_delete_button")
            ) {
                Text(stringResource(R.string.confirm_delete_action))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                enabled = !isBusy,
                modifier = Modifier.testTag("cancel_delete_button")
            ) {
                Text(stringResource(R.string.cancel_action))
            }
        }
    )
}
