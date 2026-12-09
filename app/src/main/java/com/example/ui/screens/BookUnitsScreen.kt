package com.example.ui.screens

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
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.db.ReadingProgressEntity
import com.example.data.model.CurriculumLesson
import com.example.data.model.CurriculumUnit
import com.example.ui.components.BookCoverThumbnail
import com.example.ui.components.BrandTopBar
import com.example.ui.components.CompletedStatusBadge
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.ProvenanceExpandableCard
import com.example.ui.components.StagingNoticeBanner
import com.example.ui.components.subjectVisualStyle
import com.example.ui.components.toArabicIndicDigits
import com.example.ui.viewmodel.BookUnitsUiState

@Composable
fun BookUnitsScreen(
    uiState: BookUnitsUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onLessonClick: (String) -> Unit,
    onPickCoverUri: (android.net.Uri) -> Unit,
    onClearCoverMessage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickCoverUri(uri)
        }
    }

    val coverMsg = (uiState as? BookUnitsUiState.Success)?.coverMessageAr
    LaunchedEffect(coverMsg) {
        if (!coverMsg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(coverMsg)
            onClearCoverMessage()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            BrandTopBar(
                showBackButton = true,
                onBackClick = onBackClick,
                backTestTag = "book_back_button"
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
            when (uiState) {
                is BookUnitsUiState.Loading -> LoadingStateView()
                is BookUnitsUiState.Error -> ErrorStateView(
                    message = uiState.messageAr,
                    onRetry = onRetry
                )
                is BookUnitsUiState.Success -> BookUnitsContent(
                    state = uiState,
                    onLessonClick = onLessonClick,
                    onRequestChangeCover = {
                        coverPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun BookUnitsContent(
    state: BookUnitsUiState.Success,
    onLessonClick: (String) -> Unit,
    onRequestChangeCover: () -> Unit
) {
    val book = state.book
    val visual = subjectVisualStyle(book.subjectCode)

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxSize()
    ) {
        item {
            Surface(
                color = visual.containerColor,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BookCoverThumbnail(
                            bookId = book.stableId,
                            bookTitle = book.titleAr,
                            subjectCode = book.subjectCode,
                            coverInfo = state.coverInfo,
                            coverWidth = 68.dp
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = book.titleAr,
                                style = MaterialTheme.typography.headlineMedium,
                                color = visual.contentColor
                            )
                            Text(
                                text = book.semesterAr,
                                style = MaterialTheme.typography.bodyMedium,
                                color = visual.contentColor
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onRequestChangeCover,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pick_book_cover_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Image,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.set_cover_action),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        item {
            StagingNoticeBanner()
        }

        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.offline_status_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = state.offlineStatus.labelAr,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            ProvenanceExpandableCard(
                stableId = book.stableId,
                status = book.verificationStatus,
                provenance = book.provenance,
                toggleTestTag = "book_provenance_toggle"
            )
        }

        items(
            items = book.units,
            key = { it.stableId }
        ) { unit ->
            UnitSection(
                unit = unit,
                progressByLessonId = state.progressByLessonId,
                onLessonClick = onLessonClick
            )
        }
    }
}

@Composable
private fun UnitSection(
    unit: CurriculumUnit,
    progressByLessonId: Map<String, ReadingProgressEntity>,
    onLessonClick: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = unit.titleAr,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary
        )
        unit.lessons.forEach { lesson ->
            LessonItemCard(
                lesson = lesson,
                progress = progressByLessonId[lesson.stableId],
                onClick = { onLessonClick(lesson.stableId) }
            )
        }
    }
}

@Composable
private fun LessonItemCard(
    lesson: CurriculumLesson,
    progress: ReadingProgressEntity?,
    onClick: () -> Unit
) {
    val isCompleted = progress?.isCompleted == true
    val pageText = if (progress != null && !isCompleted) {
        "متابعة: صفحة ${(progress.currentPageIndex + 1).toArabicIndicDigits()} من ${lesson.pages.size.toArabicIndicDigits()}"
    } else {
        "${lesson.pages.size.toArabicIndicDigits()} صفحات • ${lesson.provenance.printedPageRef}"
    }

    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lesson_card_${lesson.stableId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = lesson.titleAr,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isCompleted) {
                        CompletedStatusBadge()
                    }
                }
                Text(
                    text = lesson.summaryAr,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = pageText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "فتح الدرس",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
