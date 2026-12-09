package com.example.data.model

enum class ContentVerificationStatus(val labelAr: String) {
    STAGING_UNVERIFIED("منطقة تجريبية — غير معتمد رسمياً بعد"),
    VERIFIED_OFFICIAL("محتوى رسمي معتمد")
}

enum class SubjectCode(val raw: String) {
    QURAN("quran"),
    ISLAMIC("islamic"),
    ARABIC("arabic"),
    MATH("math"),
    SCIENCE("science"),
    SOCIAL("social"),
    OTHER("other");

    companion object {
        fun fromRaw(raw: String): SubjectCode =
            entries.firstOrNull { it.raw == raw } ?: OTHER
    }
}

enum class OfflinePackageStatus(val labelAr: String) {
    NOT_DOWNLOADED("غير منزّل للعمل دون إنترنت بعد"),
    CATALOG_STAGING_ONLY("فهرس هيكلي محلي فقط — تنزيل الكتاب الكامل قيد التجهيز"),
    DOWNLOADED_VERIFIED("محفوظ بالكامل للعمل دون إنترنت")
}

data class SourceProvenance(
    val sourceDocument: String,
    val bookEdition: String,
    val printedPageRef: String,
    val originalSourceText: String,
    val isOriginalSourceUnmodified: Boolean
)

data class AudioAvailability(
    val isEnabled: Boolean = false,
    val isHumanRecordedVerified: Boolean = false,
    val noticeAr: String = "الصوت التعليمي معطل حالياً حتى توفر عينة بشرية طبيعية ومعتمدة"
)

data class LessonPage(
    val pageIndex: Int,
    val headingAr: String,
    val bodyAr: String,
    val printedPageRef: String
)

data class CurriculumLesson(
    val stableId: String,
    val unitStableId: String,
    val bookStableId: String,
    val gradeNumber: Int,
    val lessonNumber: Int,
    val titleAr: String,
    val summaryAr: String,
    val verificationStatus: ContentVerificationStatus,
    val provenance: SourceProvenance,
    val audioAvailability: AudioAvailability,
    val pages: List<LessonPage>
)

data class CurriculumUnit(
    val stableId: String,
    val bookStableId: String,
    val unitNumber: Int,
    val titleAr: String,
    val verificationStatus: ContentVerificationStatus,
    val provenance: SourceProvenance,
    val lessons: List<CurriculumLesson>
)

data class SubjectBook(
    val stableId: String,
    val gradeNumber: Int,
    val subjectCode: SubjectCode,
    val titleAr: String,
    val semesterAr: String,
    val verificationStatus: ContentVerificationStatus,
    val provenance: SourceProvenance,
    val units: List<CurriculumUnit>
) {
    val totalLessonsCount: Int
        get() = units.sumOf { it.lessons.size }
}

data class GradeCurriculum(
    val stableId: String,
    val gradeNumber: Int,
    val titleAr: String,
    val shortLabelAr: String,
    val stageNoteAr: String,
    val books: List<SubjectBook>
)

data class CurriculumCatalog(
    val schemaVersion: Int,
    val catalogVersion: String,
    val noticeAr: String,
    val grades: List<GradeCurriculum>
)

enum class CoverSourceType {
    PDF_PAGE_1,
    USER_IMAGE
}

data class BookCoverInfo(
    val bookId: String,
    val coverImagePath: String,
    val coverWidth: Int,
    val coverHeight: Int,
    val sourceType: CoverSourceType,
    val updatedAtMillis: Long
)

data class ImportedPdfBook(
    val bookId: String,
    val gradeNumber: Int,
    val titleAr: String,
    val subjectCode: SubjectCode,
    val semesterAr: String,
    val pdfFilePath: String,
    val originalFileName: String,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val createdAtMillis: Long
)

data class ManagedBookItem(
    val bookId: String,
    val gradeNumber: Int,
    val titleAr: String,
    val subtitleAr: String,
    val isImportedPdf: Boolean,
    val subjectCode: SubjectCode,
    val coverInfo: BookCoverInfo?
)

