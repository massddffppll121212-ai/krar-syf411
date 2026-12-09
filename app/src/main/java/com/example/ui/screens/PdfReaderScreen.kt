package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.ErrorStateView
import com.example.ui.components.FloatingAudioControlPill
import com.example.ui.components.JumpToPageDialog
import com.example.ui.components.LoadingStateView
import com.example.ui.components.PinchZoomBookPageContainer
import com.example.ui.components.ReaderFloatingBottomBar
import com.example.ui.components.ReaderFloatingTopBar
import com.example.ui.components.toArabicIndicDigits
import com.example.ui.viewmodel.PdfReaderUiState
import kotlin.math.abs

@Composable
fun PdfReaderScreen(
    uiState: PdfReaderUiState,
    onBackClick: () -> Unit,
    onGoToPage: (Int) -> Unit,
    onRequestPageBitmap: (Int) -> Unit,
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
            is PdfReaderUiState.Loading -> LoadingStateView()
            is PdfReaderUiState.Error -> ErrorStateView(
                message = uiState.messageAr,
                onRetry = onBackClick
            )
            is PdfReaderUiState.Success -> PdfReaderImmersiveBody(
                state = uiState,
                onBackClick = onBackClick,
                onGoToPage = onGoToPage,
                onRequestPageBitmap = onRequestPageBitmap,
                onToggleAudio = onToggleAudio,
                onStopAudio = onStopAudio,
                onCycleSpeechRate = onCycleSpeechRate,
                onDismissAudioMessage = onDismissAudioMessage
            )
        }
    }
}

@Composable
private fun PdfReaderImmersiveBody(
    state: PdfReaderUiState.Success,
    onBackClick: () -> Unit,
    onGoToPage: (Int) -> Unit,
    onRequestPageBitmap: (Int) -> Unit,
    onToggleAudio: () -> Unit,
    onStopAudio: () -> Unit,
    onCycleSpeechRate: () -> Unit,
    onDismissAudioMessage: () -> Unit
) {
    var controlsVisible by rememberSaveable { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val pagerState = rememberPagerState(
        initialPage = state.currentPageIndex.coerceIn(0, state.totalPages - 1),
        pageCount = { state.totalPages.coerceAtLeast(1) }
    )

    // Synchronize ViewModel currentPageIndex -> Pager (when changed via Jump/Buttons/Restore)
    LaunchedEffect(state.currentPageIndex) {
        val target = state.currentPageIndex.coerceIn(0, (state.totalPages - 1).coerceAtLeast(0))
        if (pagerState.currentPage != target) {
            if (abs(pagerState.currentPage - target) > 3) {
                pagerState.scrollToPage(target)
            } else {
                pagerState.animateScrollToPage(target)
            }
        }
    }

    // Synchronize Pager settledPage -> ViewModel (user swiped horizontally) & reset zoom
    LaunchedEffect(pagerState.settledPage) {
        zoomScale = 1f
        panOffset = Offset.Zero
        if (pagerState.settledPage != state.currentPageIndex) {
            onGoToPage(pagerState.settledPage)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = zoomScale <= 1.02f,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxSize()
                .testTag("pdf_book_pager")
        ) { pageIdx ->
            LaunchedEffect(pageIdx, state.book.pdfFilePath) {
                onRequestPageBitmap(pageIdx)
            }

            val isCurrent = pageIdx == pagerState.currentPage
            val activeZoom = if (isCurrent) zoomScale else 1f
            val activePan = if (isCurrent) panOffset else Offset.Zero
            val bitmap = state.pageBitmaps[pageIdx]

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
                if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "صفحة ${(pageIdx + 1).toArabicIndicDigits()} من ${state.book.titleAr}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 2.dp, vertical = 4.dp)
                    )
                } else {
                    CircularProgressIndicator()
                }
            }
        }

        // Sleek floating audio button over the book page (moves below top bar when controls open)
        val audioTopOffset by animateDpAsState(
            targetValue = if (controlsVisible) 80.dp else 12.dp,
            label = "pdf_audio_top_offset"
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
                .padding(top = audioTopOffset, start = 12.dp, end = 12.dp)
        )

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            ReaderFloatingTopBar(
                title = state.book.titleAr,
                currentPageIndex = pagerState.currentPage,
                totalPages = state.totalPages,
                backTestTag = "pdf_reader_back_button",
                isZoomed = zoomScale > 1.02f,
                onBackClick = onBackClick,
                onPageIndicatorClick = { showJumpDialog = true },
                onResetZoom = {
                    zoomScale = 1f
                    panOffset = Offset.Zero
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
                totalPages = state.totalPages,
                onPrevPage = { onGoToPage((pagerState.currentPage - 1).coerceAtLeast(0)) },
                onNextPage = {
                    onGoToPage((pagerState.currentPage + 1).coerceAtMost(state.totalPages - 1))
                },
                onOpenJumpDialog = { showJumpDialog = true }
            )
        }

        if (showJumpDialog) {
            JumpToPageDialog(
                currentPageIndex = pagerState.currentPage,
                totalPages = state.totalPages,
                onJumpToPage = { target -> onGoToPage(target) },
                onDismiss = { showJumpDialog = false }
            )
        }
    }
}
