package com.example.data.curriculum

import android.content.Context
import com.example.data.model.AudioAvailability
import com.example.data.model.ContentVerificationStatus
import com.example.data.model.CurriculumCatalog
import com.example.data.model.CurriculumLesson
import com.example.data.model.CurriculumUnit
import com.example.data.model.GradeCurriculum
import com.example.data.model.LessonPage
import com.example.data.model.SourceProvenance
import com.example.data.model.SubjectBook
import com.example.data.model.SubjectCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

interface CurriculumDataSource {
    suspend fun loadCatalog(): CurriculumCatalog
}

class AssetCurriculumDataSource(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val assetPath: String = DEFAULT_ASSET_PATH
) : CurriculumDataSource {

    override suspend fun loadCatalog(): CurriculumCatalog = withContext(ioDispatcher) {
        val rawJson = context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use {
            it.readText()
        }
        parseCatalogJson(rawJson)
    }

    internal fun parseCatalogJson(rawJson: String): CurriculumCatalog {
        val root = JSONObject(rawJson)
        val gradesArray = root.getJSONArray("grades")
        val grades = buildList {
            for (i in 0 until gradesArray.length()) {
                add(parseGrade(gradesArray.getJSONObject(i)))
            }
        }
        return CurriculumCatalog(
            schemaVersion = root.getInt("schemaVersion"),
            catalogVersion = root.getString("catalogVersion"),
            noticeAr = root.getString("noticeAr"),
            grades = grades.sortedBy { it.gradeNumber }
        )
    }

    private fun parseGrade(obj: JSONObject): GradeCurriculum {
        val gradeNumber = obj.getInt("gradeNumber")
        val booksArray = obj.getJSONArray("books")
        val books = buildList {
            for (i in 0 until booksArray.length()) {
                add(parseBook(booksArray.getJSONObject(i), gradeNumber))
            }
        }
        return GradeCurriculum(
            stableId = obj.getString("stableId"),
            gradeNumber = gradeNumber,
            titleAr = obj.getString("titleAr"),
            shortLabelAr = obj.getString("shortLabelAr"),
            stageNoteAr = obj.getString("stageNoteAr"),
            books = books
        )
    }

    private fun parseBook(obj: JSONObject, gradeNumber: Int): SubjectBook {
        val bookStableId = obj.getString("stableId")
        val unitsArray = obj.getJSONArray("units")
        val units = buildList {
            for (i in 0 until unitsArray.length()) {
                add(parseUnit(unitsArray.getJSONObject(i), bookStableId, gradeNumber))
            }
        }
        return SubjectBook(
            stableId = bookStableId,
            gradeNumber = gradeNumber,
            subjectCode = SubjectCode.fromRaw(obj.getString("subjectCode")),
            titleAr = obj.getString("titleAr"),
            semesterAr = obj.getString("semesterAr"),
            verificationStatus = parseStatus(obj.getString("verificationStatus")),
            provenance = parseProvenance(obj.getJSONObject("provenance")),
            units = units
        )
    }

    private fun parseUnit(
        obj: JSONObject,
        bookStableId: String,
        gradeNumber: Int
    ): CurriculumUnit {
        val unitStableId = obj.getString("stableId")
        val lessonsArray = obj.getJSONArray("lessons")
        val lessons = buildList {
            for (i in 0 until lessonsArray.length()) {
                add(
                    parseLesson(
                        obj = lessonsArray.getJSONObject(i),
                        unitStableId = unitStableId,
                        bookStableId = bookStableId,
                        gradeNumber = gradeNumber
                    )
                )
            }
        }
        return CurriculumUnit(
            stableId = unitStableId,
            bookStableId = bookStableId,
            unitNumber = obj.getInt("unitNumber"),
            titleAr = obj.getString("titleAr"),
            verificationStatus = parseStatus(obj.getString("verificationStatus")),
            provenance = parseProvenance(obj.getJSONObject("provenance")),
            lessons = lessons
        )
    }

    private fun parseLesson(
        obj: JSONObject,
        unitStableId: String,
        bookStableId: String,
        gradeNumber: Int
    ): CurriculumLesson {
        val pagesArray: JSONArray = obj.getJSONArray("pages")
        val pages = buildList {
            for (i in 0 until pagesArray.length()) {
                val p = pagesArray.getJSONObject(i)
                add(
                    LessonPage(
                        pageIndex = p.getInt("pageIndex"),
                        headingAr = p.getString("headingAr"),
                        bodyAr = p.getString("bodyAr"),
                        printedPageRef = p.getString("printedPageRef")
                    )
                )
            }
        }.sortedBy { it.pageIndex }

        val audioEnabled = obj.optBoolean("audioEnabled", false)
        val audioVerified = obj.optBoolean("audioHumanVerified", false)

        return CurriculumLesson(
            stableId = obj.getString("stableId"),
            unitStableId = unitStableId,
            bookStableId = bookStableId,
            gradeNumber = gradeNumber,
            lessonNumber = obj.getInt("lessonNumber"),
            titleAr = obj.getString("titleAr"),
            summaryAr = obj.getString("summaryAr"),
            verificationStatus = parseStatus(obj.getString("verificationStatus")),
            provenance = parseProvenance(obj.getJSONObject("provenance")),
            audioAvailability = AudioAvailability(
                isEnabled = audioEnabled && audioVerified,
                isHumanRecordedVerified = audioVerified
            ),
            pages = pages
        )
    }

    private fun parseProvenance(obj: JSONObject): SourceProvenance {
        return SourceProvenance(
            sourceDocument = obj.getString("sourceDocument"),
            bookEdition = obj.getString("bookEdition"),
            printedPageRef = obj.getString("printedPageRef"),
            originalSourceText = obj.getString("originalSourceText"),
            isOriginalSourceUnmodified = obj.optBoolean("isOriginalSourceUnmodified", true)
        )
    }

    private fun parseStatus(raw: String): ContentVerificationStatus {
        return when (raw) {
            "VERIFIED_OFFICIAL" -> ContentVerificationStatus.VERIFIED_OFFICIAL
            else -> ContentVerificationStatus.STAGING_UNVERIFIED
        }
    }

    companion object {
        const val DEFAULT_ASSET_PATH = "curriculum/yemen_basic_staging_v1.json"
    }
}
