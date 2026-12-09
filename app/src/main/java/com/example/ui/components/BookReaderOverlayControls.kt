package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.SpeechPlaybackState
import com.example.audio.SpeechStatus

fun clampZoomPanOffset(
    scale: Float,
    rawOffset: Offset,
    containerSize: IntSize
): Offset {
    if (scale <= 1.01f || containerSize.width <= 0 || containerSize.height <= 0) {
        return Offset.Zero
    }
    val maxX = ((containerSize.width * (scale - 1f)) / 2f).coerceAtLeast(0f)
    val maxY = ((containerSize.height * (scale - 1f)) / 2f).coerceAtLeast(0f)
    return Offset(
        x = rawOffset.x.coerceIn(-maxX, maxX),
        y = rawOffset.y.coerceIn(-maxY, maxY)
    )
}

/**
 * Conflict-free gesture container for reading book pages:
 * - Two-finger pinch zooms smoothly between 1x and 3.5x.
 * - Single-finger drag pans when zoomed in (> 1.02x) with clamped boundaries so the page never disappears.
 * - Single-finger drag at 1x zoom passes untouched to the surrounding HorizontalPager / VerticalScroll.
 * - Single tap toggles floating reading controls; double tap toggles 2x / 1x zoom.
 */
@Composable
fun PinchZoomBookPageContainer(
    pageIndex: Int,
    zoomScale: Float,
    panOffset: Offset,
    onTransformChange: (Float, Offset) -> Unit,
    onResetZoom: () -> Unit,
    onTapPage: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val currentZoom by rememberUpdatedState(zoomScale)
    val currentOffset by rememberUpdatedState(panOffset)
    val currentTransformCallback by rememberUpdatedState(onTransformChange)
    val currentResetCallback by rememberUpdatedState(onResetZoom)
    val currentTapCallback by rememberUpdatedState(onTapPage)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(pageIndex) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }
                        val pressedCount = pressedChanges.size

                        if (pressedCount >= 2) {
                            val zoomFactor = event.calculateZoom()
                            val panDelta = event.calculatePan()
                            val nextScale = (currentZoom * zoomFactor).coerceIn(1f, 3.5f)
                            if (nextScale <= 1.01f) {
                                currentTransformCallback(1f, Offset.Zero)
                            } else {
                                val clamped = clampZoomPanOffset(
                                    scale = nextScale,
                                    rawOffset = currentOffset + panDelta,
                                    containerSize = containerSize
                                )
                                currentTransformCallback(nextScale, clamped)
                            }
                            event.changes.forEach { it.consume() }
                        } else if (pressedCount == 1 && currentZoom > 1.02f) {
                            val panDelta = event.calculatePan()
                            if (panDelta != Offset.Zero) {
                                val clamped = clampZoomPanOffset(
                                    scale = currentZoom,
                                    rawOffset = currentOffset + panDelta,
                                    containerSize = containerSize
                                )
                                currentTransformCallback(currentZoom, clamped)
                            }
                            event.changes.forEach { change ->
                                if (change.positionChanged()) {
                                    change.consume()
                                }
                            }
                        }
                    } while (pressedChanges.isNotEmpty())
                }
            }
            .pointerInput(pageIndex) {
                detectTapGestures(
                    onTap = { currentTapCallback() },
                    onDoubleTap = {
                        if (currentZoom > 1.02f) {
                            currentResetCallback()
                        } else {
                            currentTransformCallback(2.0f, Offset.Zero)
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("reader_page_surface_$pageIndex")
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                },
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

@Composable
fun FloatingAudioControlPill(
    speechState: SpeechPlaybackState,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onCycleRate: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPlaying = speechState.status == SpeechStatus.PLAYING
    val isPaused = speechState.status == SpeechStatus.PAUSED
    val isActive = isPlaying || isPaused

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            shape = RoundedCornerShape(26.dp),
            tonalElevation = 3.dp,
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("audio_play_pause_button")
                ) {
                    Icon(
                        imageVector = when {
                            isPlaying -> Icons.Filled.Pause
                            isPaused -> Icons.Filled.PlayArrow
                            else -> Icons.AutoMirrored.Filled.VolumeUp
                        },
                        contentDescription = when {
                            isPlaying -> stringResource(R.string.audio_pause_desc)
                            isPaused -> stringResource(R.string.audio_resume_desc)
                            else -> stringResource(R.string.audio_play_desc)
                        },
                        tint = if (isActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }

                AnimatedVisibility(visible = isActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (speechState.totalSegments > 0) {
                            Text(
                                text = "${(speechState.currentSegmentIndex + 1).toArabicIndicDigits()}/${speechState.totalSegments.toArabicIndicDigits()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }

                        TextButton(
                            onClick = onCycleRate,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("audio_speed_button")
                        ) {
                            Text(
                                text = formatSpeechRateLabel(speechState.speechRate),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        IconButton(
                            onClick = onStop,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("audio_stop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stop,
                                contentDescription = stringResource(R.string.audio_stop_desc),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        val noticeMessage = speechState.statusMessageAr
        AnimatedVisibility(
            visible = !noticeMessage.isNullOrBlank(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            if (!noticeMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .widthIn(max = 320.dp)
                        .testTag("audio_unavailable_notice")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VolumeOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = noticeMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismissMessage,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dismiss_audio_notice_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "إغلاق التنبيه",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatSpeechRateLabel(rate: Float): String = when {
    rate < 0.9f -> "٠.٧٥x"
    rate > 1.1f -> "١.٢٥x"
    else -> "١x"
}

@Composable
fun ReaderFloatingTopBar(
    title: String,
    currentPageIndex: Int,
    totalPages: Int,
    backTestTag: String,
    isZoomed: Boolean,
    onBackClick: () -> Unit,
    onPageIndicatorClick: () -> Unit,
    onResetZoom: () -> Unit,
    modifier: Modifier = Modifier,
    trailingActions: (@Composable RowScope.() -> Unit)? = null
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(22.dp),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("reader_floating_top_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(backTestTag)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back_action),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (isZoomed) {
                    IconButton(
                        onClick = onResetZoom,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reset_zoom_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FitScreen,
                            contentDescription = stringResource(R.string.reset_zoom_action),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                trailingActions?.invoke(this)

                Surface(
                    onClick = onPageIndicatorClick,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("reader_page_indicator")
                ) {
                    Text(
                        text = "${(currentPageIndex + 1).toArabicIndicDigits()} / ${totalPages.toArabicIndicDigits()}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ReaderFloatingBottomBar(
    currentPageIndex: Int,
    totalPages: Int,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onOpenJumpDialog: () -> Unit,
    modifier: Modifier = Modifier,
    isCompleted: Boolean? = null,
    onMarkCompleted: (() -> Unit)? = null
) {
    val safeTotal = totalPages.coerceAtLeast(1)
    val hasPrev = currentPageIndex > 0
    val hasNext = currentPageIndex < safeTotal - 1
    val progressFraction = (currentPageIndex + 1).toFloat() / safeTotal.toFloat()

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(22.dp),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("reader_floating_bottom_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LinearProgressIndicator(
                progress = { progressFraction },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Secondary subtle Prev/Next icons (swiping is primary)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onPrevPage,
                        enabled = hasPrev,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("prev_page_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.lesson_prev_page)
                        )
                    }

                    TextButton(
                        onClick = onOpenJumpDialog,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("jump_to_page_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "صفحة ${(currentPageIndex + 1).toArabicIndicDigits()} من ${safeTotal.toArabicIndicDigits()}",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    IconButton(
                        onClick = onNextPage,
                        enabled = hasNext,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("next_page_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.lesson_next_page)
                        )
                    }
                }

                if (isCompleted != null && onMarkCompleted != null && (!hasNext || isCompleted)) {
                    FilledTonalButton(
                        onClick = onMarkCompleted,
                        enabled = !isCompleted,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("complete_lesson_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isCompleted) {
                                stringResource(R.string.lesson_completed_badge)
                            } else {
                                stringResource(R.string.lesson_complete_action)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun JumpToPageDialog(
    currentPageIndex: Int,
    totalPages: Int,
    onJumpToPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val safeTotal = totalPages.coerceAtLeast(1)
    var inputText by remember(currentPageIndex) {
        mutableStateOf((currentPageIndex + 1).toString())
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("jump_to_page_dialog"),
        title = {
            Text(
                text = stringResource(R.string.jump_to_page_action),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "أدخل رقم الصفحة من ١ إلى ${safeTotal.toArabicIndicDigits()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { updated ->
                        inputText = updated
                        errorMessage = null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("رقم الصفحة") },
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg ->
                        { Text(msg, color = MaterialTheme.colorScheme.error) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("jump_to_page_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val normalized = normalizeDigitsToAscii(inputText.trim())
                    val pageNum = normalized.toIntOrNull()
                    if (pageNum == null || pageNum !in 1..safeTotal) {
                        errorMessage = "يرجى إدخال رقم بين ١ و ${safeTotal.toArabicIndicDigits()}"
                    } else {
                        onJumpToPage(pageNum - 1)
                        onDismiss()
                    }
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("jump_to_page_confirm")
            ) {
                Text(stringResource(R.string.jump_to_page_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(stringResource(R.string.cancel_action))
            }
        }
    )
}

private fun normalizeDigitsToAscii(raw: String): String {
    val sb = StringBuilder(raw.length)
    for (ch in raw) {
        when (ch) {
            in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
            in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}
