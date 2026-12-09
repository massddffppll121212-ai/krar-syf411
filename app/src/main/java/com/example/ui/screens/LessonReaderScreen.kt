package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.CompletedStatusBadge
import com.example.ui.components.ErrorStateView
import com.example.ui.components.FloatingAudioControlPill
import com.example.ui.components.JumpToPageDialog
import com.example.ui.components.LoadingStateView
import com.example.ui.components.PinchZoomBookPageContainer
import com.example.ui.components.ProvenanceExpandableCard
import com.example.ui.components.ReaderFloatingBottomBar
import com.example.ui.components.ReaderFloatingTopBar
import com.example.ui.components.StagingNoticeBanner
import com.example.ui.viewmodel.LessonReaderUiState
import kotlin.math.abs

@Composable
fun LessonReaderScreen(
    uiState: LessonReaderUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onGoToPage: (Int) -> Unit,
    onMarkCompleted: () -> Unit,
    onIncreaseFont: () -> Unit,
    onDecreaseFont: () -> Unit,
    onToggleAudio: () -> Unit,
    onStopAudio: () -> Unit,
    onCycleSpeechRate: () -> Unit,
    onDismissAudioMessage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        when (uiState) {
            is LessonReaderUiState.Loading -> LoadingStateView()
            is LessonReaderUiState.Error -> ErrorStateView(
                message = uiState.messageAr,
                onRetry = onRetry
            )
            is LessonReaderUiState.Success -> LessonReaderImmersiveBody(
                state = uiState,
                onBackClick = onBackClick,
                onGoToPage = onGoToPage,
                onMarkCompleted = onMarkCompleted,
                onIncreaseFont = onIncreaseFont,
                onDecreaseFont = onDecreaseFont,
                onToggleAudio = onToggleAudio,
                onStopAudio = onStopAudio,
                onCycleSpeechRate = onCycleSpeechRate,
                onDismissAudioMessage = onDismissAudioMessage
            )
        }
    }
}

@Composable
private fun LessonReaderImmersiveBody(
    state: LessonReaderUiState.Success,
    onBackClick: () -> Unit,
    onGoToPage: (Int) -> Unit,
    onMarkCompleted: () -> Unit,
    onIncreaseFont: () -> Unit,
    onDecreaseFont: () -> Unit,
    onToggleAudio: () -> Unit,
    onStopAudio: () -> Unit,
    onCycleSpeechRate: () -> Unit,
    onDismissAudioMessage: () -> Unit
) {
    val totalPages = state.lesson.pages.size.coerceAtLeast(1)
    var controlsVisible by rememberSaveable { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var showProvenanceDialog by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val pagerState = rememberPagerState(
        initialPage = state.currentPageIndex.coerceIn(0, totalPages - 1),
        pageCount = { totalPages }
    )

    // Synchronize ViewModel currentPageIndex -> Pager
    LaunchedEffect(state.currentPageIndex) {
        val target = state.currentPageIndex.coerceIn(0, totalPages - 1)
        if (pagerState.currentPage != target) {
            if (abs(pagerState.currentPage - target) > 3) {
                pagerState.scrollToPage(target)
            } else {
                pagerState.animateScrollToPage(target)
            }
        }
    }

    // Synchronize Pager settledPage -> ViewModel & reset zoom
    LaunchedEffect(pagerState.settledPage) {
        zoomScale = 1f
        panOffset = Offset.Zero
        if (pagerState.settledPage != state.currentPageIndex) {
            onGoToPage(pagerState.settledPage)
        }
    }

    val scaledBodySize = (19f * state.fontScale).sp
    val scaledLineHeight = (33f * state.fontScale).sp

    Box(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = zoomScale <= 1.02f,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxSize()
                .testTag("lesson_book_pager")
        ) { pageIdx ->
            val page = state.lesson.pages.getOrNull(pageIdx)
            val isCurrent = pageIdx == pagerState.currentPage
            val activeZoom = if (isCurrent) zoomScale else 1f
            val activePan = if (isCurrent) panOffset else Offset.Zero

            PinchZoomBookPageContainer(
                pageIndex = pageIdx,
                zoomScale = activeZoom,
                panOffset = activePan,
                onTransformChange = { newScale, newOffset ->
                    if (isCurrent) {
                        zoomScale = newScale
                        panOffset = newOffset
                    }
                },
                onResetZoom = {
                    zoomScale = 1f
                    panOffset = Offset.Zero
                },
                onTapPage = {
                    controlsVisible = !controlsVisible
                }
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    if (page != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(
                                    state = rememberScrollState(),
                                    enabled = activeZoom <= 1.02f
                                )
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .padding(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = 56.dp,
                                    bottom = 24.dp
                                ),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = state.lesson.titleAr,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (state.isCompleted) {
                                        CompletedStatusBadge()
                                    }
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(
                                            text = page.printedPageRef,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            )

                            Text(
                                text = page.headingAr,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Text(
                                text = page.bodyAr,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = scaledBodySize,
                                    lineHeight = scaledLineHeight
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag(
                                    if (isCurrent) "lesson_page_body" else "lesson_page_body_$pageIdx"
                                )
                            )

                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }
            }
        }

        val audioTopOffset by animateDpAsState(
            targetValue = if (controlsVisible) 80.dp else 12.dp,
            label = "lesson_audio_top_offset"
        )
        FloatingAudioControlPill(
            speechState = state.speechState,
            onPlayPause = onToggleAudio,
            onStop = onStopAudio,
            onCycleRate = onCycleSpeechRate,
            onDismissMessage = onDismissAudioMessage,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(top = audioTopOffset, start = 14.dp, end = 14.dp)
        )

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            ReaderFloatingTopBar(
                title = state.lesson.titleAr,
                currentPageIndex = pagerState.currentPage,
                totalPages = totalPages,
                backTestTag = "reader_back_button",
                isZoomed = zoomScale > 1.02f,
                onBackClick = onBackClick,
                onPageIndicatorClick = { showJumpDialog = true },
                onResetZoom = {
                    zoomScale = 1f
                    panOffset = Offset.Zero
                },
                trailingActions = {
                    IconButton(
                        onClick = onDecreaseFont,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("font_decrease_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TextDecrease,
                            contentDescription = stringResource(R.string.font_decrease_desc),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onIncreaseFont,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("font_increase_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TextIncrease,
                            contentDescription = stringResource(R.string.font_increase_desc),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { showProvenanceDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("lesson_provenance_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = stringResource(R.string.book_info_desc),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            ReaderFloatingBottomBar(
                currentPageIndex = pagerState.currentPage,
                totalPages = totalPages,
                onPrevPage = { onGoToPage((pagerState.currentPage - 1).coerceAtLeast(0)) },
                onNextPage = {
                    onGoToPage((pagerState.currentPage + 1).coerceAtMost(totalPages - 1))
                },
                onOpenJumpDialog = { showJumpDialog = true },
                isCompleted = state.isCompleted,
                onMarkCompleted = onMarkCompleted
            )
        }

        if (showJumpDialog) {
            JumpToPageDialog(
                currentPageIndex = pagerState.currentPage,
                totalPages = totalPages,
                onJumpToPage = { target -> onGoToPage(target) },
                onDismiss = { showJumpDialog = false }
            )
        }

        if (showProvenanceDialog) {
            AlertDialog(
                onDismissRequest = { showProvenanceDialog = false },
                modifier = Modifier.testTag("lesson_provenance_dialog"),
                title = {
                    Text(
                        text = stringResource(R.string.book_info_desc),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        StagingNoticeBanner()
                        ProvenanceExpandableCard(
                            stableId = state.lesson.stableId,
                            status = state.lesson.verificationStatus,
                            provenance = state.lesson.provenance,
                            toggleTestTag = "lesson_provenance_toggle"
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { showProvenanceDialog = false },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("إغلاق")
                    }
                }
            )
        }
    }
}
