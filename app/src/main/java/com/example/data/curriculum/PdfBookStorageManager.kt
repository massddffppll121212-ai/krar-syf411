package com.example.data.curriculum

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class ImportedPdfCopyResult(
    val pdfFilePath: String,
    val originalFileName: String,
    val fileSizeBytes: Long,
    val pageCount: Int
)

data class SavedCoverResult(
    val coverImagePath: String,
    val width: Int,
    val height: Int
)

interface PdfBookStorageManager {
    suspend fun getDisplayName(uri: Uri): String
    suspend fun copyPdfToAppStorage(uri: Uri, bookId: String): ImportedPdfCopyResult
    suspend fun extractPdfCover(pdfFilePath: String, bookId: String): SavedCoverResult?
    suspend fun saveCustomCoverFromUri(uri: Uri, bookId: String): SavedCoverResult
    suspend fun renderPdfPage(pdfFilePath: String, pageIndex: Int, targetWidthPx: Int = 1080): Bitmap
    suspend fun extractPageTextIfReliable(pdfFilePath: String, pageIndex: Int): String?
    suspend fun deleteBookFiles(pdfFilePath: String?, coverImagePath: String?)
}

class AndroidPdfBookStorageManager(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : PdfBookStorageManager {

    private val pdfRenderMutex = kotlinx.coroutines.sync.Mutex()

    private val booksDir: File
        get() = File(context.filesDir, "imported_books").apply { mkdirs() }

    private val coversDir: File
        get() = File(context.filesDir, "book_covers").apply { mkdirs() }

    private fun safeFileName(bookId: String): String {
        return bookId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
    }

    private fun confinedFile(baseDir: File, fileName: String): File {
        val baseCanonical = baseDir.canonicalFile
        val candidate = File(baseCanonical, fileName).canonicalFile
        require(candidate.path.startsWith(baseCanonical.path + File.separator)) {
            "مسار الملف غير صالح"
        }
        return candidate
    }

    override suspend fun getDisplayName(uri: Uri): String = withContext(ioDispatcher) {
        var displayName: String? = null
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            displayName = cursor.getString(idx)
                        }
                    }
                }
        }
        val rawName = displayName
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "كتاب_مدرسي.pdf"
        rawName.ifBlank { "كتاب_مدرسي.pdf" }
    }

    override suspend fun copyPdfToAppStorage(
        uri: Uri,
        bookId: String
    ): ImportedPdfCopyResult = withContext(ioDispatcher) {
        val originalName = getDisplayName(uri)
        val safeId = safeFileName(bookId)
        val targetFile = confinedFile(booksDir, "$safeId.pdf")

        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(targetFile).use { output ->
                input.copyTo(output)
            }
        } ?: error("تعذر فتح ملف PDF المحدد")

        if (!targetFile.exists() || targetFile.length() == 0L) {
            targetFile.delete()
            error("ملف PDF المحدد فارغ أو غير قابل للقراءة")
        }

        val pageCount = runCatching {
            ParcelFileDescriptor.open(targetFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount
                }
            }
        }.getOrElse {
            targetFile.delete()
            throw IllegalStateException("الملف المختار ليس ملف PDF صالحاً أو أنه محمي ولا يمكن فتحه")
        }

        if (pageCount <= 0) {
            targetFile.delete()
            error("ملف PDF لا يحتوي على أي صفحات")
        }

        ImportedPdfCopyResult(
            pdfFilePath = targetFile.absolutePath,
            originalFileName = originalName,
            fileSizeBytes = targetFile.length(),
            pageCount = pageCount
        )
    }

    override suspend fun extractPdfCover(
        pdfFilePath: String,
        bookId: String
    ): SavedCoverResult? = withContext(ioDispatcher) {
        val pdfFile = File(pdfFilePath)
        if (!pdfFile.exists() || !pdfFile.canRead()) return@withContext null

        pdfRenderMutex.withLock {
            runCatching {
                ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (renderer.pageCount <= 0) return@runCatching null
                        renderer.openPage(0).use { page ->
                            val pageWidth = page.width.coerceAtLeast(1)
                            val pageHeight = page.height.coerceAtLeast(1)
                            val targetWidth = 480
                            val targetHeight = ((targetWidth.toFloat() / pageWidth.toFloat()) * pageHeight)
                                .toInt()
                                .coerceIn(160, 1200)

                            val bitmap = Bitmap.createBitmap(
                                targetWidth,
                                targetHeight,
                                Bitmap.Config.ARGB_8888
                            )
                            try {
                                val canvas = Canvas(bitmap)
                                canvas.drawColor(Color.WHITE)
                                page.render(
                                    bitmap,
                                    null,
                                    null,
                                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                                )
                                saveBitmapAsCover(bitmap, bookId)
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }.getOrNull()
        }
    }

    override suspend fun saveCustomCoverFromUri(
        uri: Uri,
        bookId: String
    ): SavedCoverResult = withContext(ioDispatcher) {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        } ?: error("تعذر قراءة الصورة المختارة")

        val rawWidth = boundsOptions.outWidth
        val rawHeight = boundsOptions.outHeight
        if (rawWidth <= 0 || rawHeight <= 0) {
            error("الصورة المختارة غير صالحة")
        }

        val maxDim = 720
        var sampleSize = 1
        while (rawWidth / sampleSize > maxDim * 2 || rawHeight / sampleSize > maxDim * 2) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: error("تعذر معالجة الصورة المختارة")

        try {
            val scale = minOf(
                1f,
                maxDim.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
            )
            val finalBitmap = if (scale < 1f) {
                val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            } else {
                decoded
            }
            try {
                saveBitmapAsCover(finalBitmap, bookId)
            } finally {
                if (finalBitmap !== decoded) {
                    finalBitmap.recycle()
                }
            }
        } finally {
            decoded.recycle()
        }
    }

    private fun saveBitmapAsCover(bitmap: Bitmap, bookId: String): SavedCoverResult {
        val safeId = safeFileName(bookId)
        val coverFile = confinedFile(coversDir, "$safeId.png")
        FileOutputStream(coverFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        return SavedCoverResult(
            coverImagePath = coverFile.absolutePath,
            width = bitmap.width,
            height = bitmap.height
        )
    }

    override suspend fun renderPdfPage(
        pdfFilePath: String,
        pageIndex: Int,
        targetWidthPx: Int
    ): Bitmap = withContext(ioDispatcher) {
        val pdfFile = File(pdfFilePath)
        require(pdfFile.exists() && pdfFile.canRead()) { "ملف PDF غير موجود على الجهاز" }

        pdfRenderMutex.withLock {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    require(renderer.pageCount > 0) { "ملف PDF لا يحتوي على صفحات" }
                    val safeIndex = pageIndex.coerceIn(0, renderer.pageCount - 1)
                    renderer.openPage(safeIndex).use { page ->
                        val pageWidth = page.width.coerceAtLeast(1)
                        val pageHeight = page.height.coerceAtLeast(1)
                        val clampedWidth = targetWidthPx.coerceIn(480, 1800)
                        val targetHeight = ((clampedWidth.toFloat() / pageWidth.toFloat()) * pageHeight)
                            .toInt()
                            .coerceIn(200, 3200)

                        val bitmap = Bitmap.createBitmap(
                            clampedWidth,
                            targetHeight,
                            Bitmap.Config.ARGB_8888
                        )
                        val canvas = Canvas(bitmap)
                        canvas.drawColor(Color.WHITE)
                        page.render(
                            bitmap,
                            null,
                            null,
                            PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                        )
                        bitmap
                    }
                }
            }
        }
    }

    override suspend fun extractPageTextIfReliable(
        pdfFilePath: String,
        pageIndex: Int
    ): String? = withContext(ioDispatcher) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return@withContext null
        }
        val pdfFile = File(pdfFilePath)
        if (!pdfFile.exists() || !pdfFile.canRead()) return@withContext null

        pdfRenderMutex.withLock {
            runCatching {
                ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (pageIndex !in 0 until renderer.pageCount) return@runCatching null
                        renderer.openPage(pageIndex).use { page ->
                            val extracted = page.textContents
                                .joinToString("\n") { it.text }
                                .trim()
                            // Verify the extracted text contains real readable words (not empty/scanned/garbled)
                            val letterCount = extracted.count { it.isLetter() }
                            val hasPresentationForms = extracted.any { ch ->
                                ch in '\uFB50'..'\uFDFF' || ch in '\uFE70'..'\uFEFF'
                            }
                            if (letterCount >= 12 && !hasPresentationForms) {
                                extracted
                            } else {
                                null
                            }
                        }
                    }
                }
            }.getOrNull()
        }
    }

    override suspend fun deleteBookFiles(
        pdfFilePath: String?,
        coverImagePath: String?
    ) = withContext(ioDispatcher) {
        pdfFilePath?.let { path ->
            runCatching {
                val target = File(path).canonicalFile
                if (target.path.startsWith(booksDir.canonicalFile.path + File.separator)) {
                    target.delete()
                }
            }
        }
        coverImagePath?.let { path ->
            runCatching {
                val target = File(path).canonicalFile
                if (target.path.startsWith(coversDir.canonicalFile.path + File.separator)) {
                    target.delete()
                }
            }
        }
        Unit
    }
}
