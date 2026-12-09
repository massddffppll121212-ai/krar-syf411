package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ContentVerificationStatus
import com.example.data.model.SourceProvenance
import com.example.data.model.SubjectCode
import com.example.ui.theme.StagingBannerBg
import com.example.ui.theme.StagingBannerBorder
import com.example.ui.theme.StagingBannerText
import com.example.ui.theme.SubjectArabicBg
import com.example.ui.theme.SubjectArabicInk
import com.example.ui.theme.SubjectIslamicBg
import com.example.ui.theme.SubjectIslamicInk
import com.example.ui.theme.SubjectMathBg
import com.example.ui.theme.SubjectMathInk
import com.example.ui.theme.SubjectQuranBg
import com.example.ui.theme.SubjectQuranInk
import com.example.ui.theme.SubjectScienceBg
import com.example.ui.theme.SubjectScienceInk
import com.example.ui.theme.SubjectSocialBg
import com.example.ui.theme.SubjectSocialInk

data class SubjectVisualStyle(
    val containerColor: Color,
    val contentColor: Color,
    val icon: ImageVector
)

fun subjectVisualStyle(code: SubjectCode): SubjectVisualStyle = when (code) {
    SubjectCode.QURAN -> SubjectVisualStyle(
        containerColor = SubjectQuranBg,
        contentColor = SubjectQuranInk,
        icon = Icons.Filled.AutoStories
    )
    SubjectCode.ISLAMIC -> SubjectVisualStyle(
        containerColor = SubjectIslamicBg,
        contentColor = SubjectIslamicInk,
        icon = Icons.Outlined.VerifiedUser
    )
    SubjectCode.ARABIC -> SubjectVisualStyle(
        containerColor = SubjectArabicBg,
        contentColor = SubjectArabicInk,
        icon = Icons.AutoMirrored.Filled.MenuBook
    )
    SubjectCode.MATH -> SubjectVisualStyle(
        containerColor = SubjectMathBg,
        contentColor = SubjectMathInk,
        icon = Icons.Filled.Calculate
    )
    SubjectCode.SCIENCE -> SubjectVisualStyle(
        containerColor = SubjectScienceBg,
        contentColor = SubjectScienceInk,
        icon = Icons.Filled.Science
    )
    SubjectCode.SOCIAL -> SubjectVisualStyle(
        containerColor = SubjectSocialBg,
        contentColor = SubjectSocialInk,
        icon = Icons.Filled.Public
    )
    SubjectCode.OTHER -> SubjectVisualStyle(
        containerColor = SubjectIslamicBg,
        contentColor = SubjectIslamicInk,
        icon = Icons.AutoMirrored.Filled.MenuBook
    )
}

fun Int.toArabicIndicDigits(): String {
    val map = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    return toString().map { ch ->
        if (ch in '0'..'9') map[ch - '0'] else ch
    }.joinToString("")
}

@Composable
fun BrandTopBar(
    modifier: Modifier = Modifier,
    showBackButton: Boolean = false,
    onBackClick: (() -> Unit)? = null,
    backTestTag: String = "back_button",
    trailingContent: @Composable (() -> Unit)? = null
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (showBackButton && onBackClick != null) {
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
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Column {
                    Text(
                        text = stringResource(R.string.brand_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.brand_subtitle),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailingContent()
            }
        }
    }
}

@Composable
fun ChangeGradeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("change_grade_button")
    ) {
        Icon(
            imageVector = Icons.Filled.SwapHoriz,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.change_grade_action),
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
fun StagingNoticeBanner(
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.staging_banner_title),
    body: String = stringResource(R.string.staging_banner_body)
) {
    Surface(
        color = StagingBannerBg,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, StagingBannerBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = StagingBannerBorder,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = StagingBannerText,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = StagingBannerText
                )
            }
        }
    }
}

@Composable
fun AudioDisabledNoticeStrip(
    noticeText: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.VolumeOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = noticeText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ProvenanceExpandableCard(
    stableId: String,
    status: ContentVerificationStatus,
    provenance: SourceProvenance,
    toggleTestTag: String,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        onClick = { expanded = !expanded },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .testTag(toggleTestTag)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.provenance_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "إخفاء التفاصيل" else "عرض التفاصيل",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProvenanceRow(
                        label = stringResource(R.string.provenance_status_label),
                        value = status.labelAr
                    )
                    ProvenanceRow(
                        label = stringResource(R.string.provenance_stable_id_label),
                        value = stableId
                    )
                    ProvenanceRow(
                        label = stringResource(R.string.provenance_source_label),
                        value = provenance.sourceDocument
                    )
                    ProvenanceRow(
                        label = stringResource(R.string.provenance_edition_label),
                        value = provenance.bookEdition
                    )
                    ProvenanceRow(
                        label = stringResource(R.string.provenance_page_label),
                        value = provenance.printedPageRef
                    )
                    ProvenanceRow(
                        label = stringResource(R.string.provenance_raw_source_label),
                        value = provenance.originalSourceText
                    )
                }
            }
        }
    }
}

@Composable
private fun ProvenanceRow(
    label: String,
    value: String
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun LoadingStateView(
    message: String = stringResource(R.string.loading_message),
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun ErrorStateView(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(max = 420.dp)
                .padding(24.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("retry_button")
            ) {
                Text(
                    text = stringResource(R.string.retry_action),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
fun CompletedStatusBadge(
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.lesson_completed_badge),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    }
}

@Composable
fun BookCoverThumbnail(
    bookId: String,
    bookTitle: String,
    subjectCode: SubjectCode,
    coverInfo: com.example.data.model.BookCoverInfo?,
    modifier: Modifier = Modifier,
    coverWidth: androidx.compose.ui.unit.Dp = 64.dp
) {
    val visual = subjectVisualStyle(subjectCode)
    val coverPath = coverInfo?.coverImagePath
    val updatedAt = coverInfo?.updatedAtMillis ?: 0L

    val loadedBitmap by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(
        initialValue = null,
        key1 = bookId,
        key2 = coverPath,
        key3 = updatedAt
    ) {
        value = if (!coverPath.isNullOrBlank()) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val file = java.io.File(coverPath)
                    if (file.exists() && file.canRead()) {
                        android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                    } else {
                        null
                    }
                }.getOrNull()
            }
        } else {
            null
        }
    }

    val bitmap = loadedBitmap
    if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
        val rawAspect = bitmap.width.toFloat() / bitmap.height.toFloat()
        val safeAspect = rawAspect.coerceIn(0.55f, 1.35f)
        Surface(
            shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shadowElevation = 2.dp,
            modifier = modifier
                .width(coverWidth)
                .aspectRatio(safeAspect)
                .testTag("book_cover_image_$bookId")
        ) {
            androidx.compose.foundation.Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "غلاف كتاب $bookTitle",
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        // Elegant book-cover fallback placeholder (distinct from generic green PDF icon)
        Surface(
            color = visual.containerColor,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, visual.contentColor.copy(alpha = 0.25f)),
            shadowElevation = 1.dp,
            modifier = modifier
                .width(coverWidth)
                .height(coverWidth * 1.32f)
                .testTag("book_cover_fallback_$bookId")
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = visual.contentColor.copy(alpha = 0.85f),
                    modifier = Modifier
                        .width(6.dp)
                        .fillMaxHeight()
                ) {}
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = "غلاف مبدئي لكتاب $bookTitle",
                        tint = visual.contentColor,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = bookTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = visual.contentColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

