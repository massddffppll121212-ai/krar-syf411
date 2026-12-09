package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BookCoverInfo
import com.example.data.model.ImportedPdfBook
import com.example.data.model.SubjectBook
import com.example.data.model.SubjectCode
import com.example.ui.components.BookCoverThumbnail
import com.example.ui.components.BrandTopBar
import com.example.ui.components.ChangeGradeButton
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.StagingNoticeBanner
import com.example.ui.components.toArabicIndicDigits
import com.example.ui.viewmodel.GradeHomeUiState
import com.example.ui.viewmodel.PdfImportDialogState

@Composable
fun GradeHomeScreen(
    uiState: GradeHomeUiState,
    importState: PdfImportDialogState,
    onRetry: () -> Unit,
    onChangeGradeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onBookClick: (String) -> Unit,
    onImportedBookClick: (String) -> Unit,
    onPdfUriPicked: (android.net.Uri) -> Unit,
    onConfirmPdfImport: (titleAr: String, gradeNumber: Int, subjectCode: SubjectCode) -> Unit,
    onCancelPdfImport: () -> Unit,
    onClearImportFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onPdfUriPicked(uri)
        }
    }

    LaunchedEffect(importState.successMessageAr) {
        val msg = importState.successMessageAr
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onClearImportFeedback()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            BrandTopBar(
                trailingContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onSettingsClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.settings_title),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        ChangeGradeButton(onClick = onChangeGradeClick)
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            when (uiState) {
                is GradeHomeUiState.Loading -> LoadingStateView()
                is GradeHomeUiState.Error -> ErrorStateView(
                    message = uiState.messageAr,
                    onRetry = onRetry
                )
                is GradeHomeUiState.Success -> GradeHomeContent(
                    state = uiState,
                    onBookClick = onBookClick,
                    onImportedBookClick = onImportedBookClick,
                    onRequestImportPdf = {
                        pdfPickerLauncher.launch(arrayOf("application/pdf"))
                    }
                )
            }
        }
    }

    if (importState.uri != null) {
        ImportPdfBookDialog(
            importState = importState,
            onConfirm = onConfirmPdfImport,
            onDismiss = onCancelPdfImport
        )
    }
}

@Composable
private fun GradeHomeContent(
    state: GradeHomeUiState.Success,
    onBookClick: (String) -> Unit,
    onImportedBookClick: (String) -> Unit,
    onRequestImportPdf: () -> Unit
) {
    val grade = state.gradeCurriculum

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val columns = if (maxWidth >= 680.dp) 2 else 1

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .testTag("grade_home_grid")
        ) {
            item(span = { GridItemSpan(columns) }) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = grade.titleAr,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.testTag("active_grade_title")
                        )
                        Text(
                            text = grade.stageNoteAr,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            item(span = { GridItemSpan(columns) }) {
                ImportPdfBookSlotCard(onClick = onRequestImportPdf)
            }

            item(span = { GridItemSpan(columns) }) {
                StagingNoticeBanner(
                    body = state.catalogNoticeAr
                )
            }

            item(span = { GridItemSpan(columns) }) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.offline_status_pending),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (state.importedBooks.isNotEmpty()) {
                item(span = { GridItemSpan(columns) }) {
                    Text(
                        text = "الكتب المدرسية المستوردة (${state.importedBooks.size.toArabicIndicDigits()})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(
                    items = state.importedBooks,
                    key = { "imported_${it.bookId}" }
                ) { importedBook ->
                    ImportedPdfBookCard(
                        book = importedBook,
                        coverInfo = state.coverByBookId[importedBook.bookId],
                        onClick = { onImportedBookClick(importedBook.bookId) }
                    )
                }
            }

            item(span = { GridItemSpan(columns) }) {
                Text(
                    text = "المواد الدراسية (${grade.books.size.toArabicIndicDigits()})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(
                items = grade.books,
                key = { it.stableId }
            ) { book ->
                val completedLessons = book.units
                    .flatMap { it.lessons }
                    .count { lesson -> state.progressByLessonId[lesson.stableId]?.isCompleted == true }

                SubjectBookCard(
                    book = book,
                    coverInfo = state.coverByBookId[book.stableId],
                    completedLessons = completedLessons,
                    onClick = { onBookClick(book.stableId) }
                )
            }
        }
    }
}

@Composable
private fun ImportPdfBookSlotCard(
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("import_pdf_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.UploadFile,
                        contentDescription = stringResource(R.string.import_pdf_title),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.import_pdf_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.import_pdf_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FilledTonalButton(
                onClick = onClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("import_pdf_button")
            ) {
                Text(
                    text = "استيراد",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun ImportedPdfBookCard(
    book: ImportedPdfBook,
    coverInfo: BookCoverInfo?,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("book_card_${book.bookId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BookCoverThumbnail(
                bookId = book.bookId,
                bookTitle = book.titleAr,
                subjectCode = book.subjectCode,
                coverInfo = coverInfo
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = book.titleAr,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "محفوظ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Text(
                    text = "كتاب PDF • ${book.pageCount.toArabicIndicDigits()} صفحة",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "فتح الكتاب",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun SubjectBookCard(
    book: SubjectBook,
    coverInfo: BookCoverInfo?,
    completedLessons: Int,
    onClick: () -> Unit
) {
    val unitsCount = book.units.size.toArabicIndicDigits()
    val totalLessons = book.totalLessonsCount.toArabicIndicDigits()
    val completedAr = completedLessons.toArabicIndicDigits()

    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("book_card_${book.stableId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BookCoverThumbnail(
                bookId = book.stableId,
                bookTitle = book.titleAr,
                subjectCode = book.subjectCode,
                coverInfo = coverInfo
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = book.titleAr,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "تجريبي",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = "$unitsCount وحدات • $totalLessons دروس (مكتمل: $completedAr)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "فتح المادة",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ImportPdfBookDialog(
    importState: PdfImportDialogState,
    onConfirm: (titleAr: String, gradeNumber: Int, subjectCode: SubjectCode) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(importState.uri) { mutableStateOf(importState.suggestedTitle) }
    var selectedGrade by remember(importState.uri) { mutableIntStateOf(importState.targetGradeNumber) }
    var selectedSubject by remember(importState.uri) { mutableStateOf(importState.subjectCode) }

    val subjects = listOf(
        SubjectCode.QURAN to "القرآن",
        SubjectCode.ISLAMIC to "الإسلامية",
        SubjectCode.ARABIC to "العربية",
        SubjectCode.MATH to "الرياضيات",
        SubjectCode.SCIENCE to "العلوم",
        SubjectCode.SOCIAL to "الاجتماعيات",
        SubjectCode.OTHER to "عام"
    )

    AlertDialog(
        onDismissRequest = { if (!importState.isImporting) onDismiss() },
        modifier = Modifier.testTag("import_pdf_dialog"),
        title = {
            Text(
                text = "حفظ كتاب PDF في التطبيق",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("اسم الكتاب") },
                    singleLine = true,
                    enabled = !importState.isImporting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_pdf_title_input")
                )

                Text(
                    text = "الصف الدراسي",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (1..6).forEach { grade ->
                        FilterChip(
                            selected = selectedGrade == grade,
                            onClick = { selectedGrade = grade },
                            enabled = !importState.isImporting,
                            label = { Text("الصف ${grade.toArabicIndicDigits()}") }
                        )
                    }
                }

                Text(
                    text = "تصنيف المادة (للغلاف الاحتياطي)",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    subjects.forEach { (code, label) ->
                        FilterChip(
                            selected = selectedSubject == code,
                            onClick = { selectedSubject = code },
                            enabled = !importState.isImporting,
                            label = { Text(label) }
                        )
                    }
                }

                if (!importState.errorMessageAr.isNullOrBlank()) {
                    Text(
                        text = importState.errorMessageAr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (importState.isImporting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Text(
                            text = "جارٍ حفظ الكتاب واستخراج الغلاف…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, selectedGrade, selectedSubject) },
                enabled = !importState.isImporting,
                modifier = Modifier.testTag("confirm_import_pdf_button")
            ) {
                Text("حفظ الكتاب")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !importState.isImporting,
                modifier = Modifier.testTag("cancel_import_pdf_button")
            ) {
                Text(stringResource(R.string.cancel_action))
            }
        }
    )
}
