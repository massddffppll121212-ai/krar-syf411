package com.example

import android.app.Application
import android.content.Context
import com.example.audio.AndroidLessonSpeechController
import com.example.audio.LessonSpeechController
import com.example.data.curriculum.AndroidPdfBookStorageManager
import com.example.data.curriculum.AssetCurriculumDataSource
import com.example.data.curriculum.CurriculumRepository
import com.example.data.curriculum.DefaultCurriculumRepository
import com.example.data.curriculum.PdfBookStorageManager
import com.example.data.local.DataStoreGradePreferencesRepository
import com.example.data.local.GradePreferencesRepository
import com.example.data.local.db.AppDatabase
import com.example.data.security.BookDeletionSecurityRepository
import com.example.data.security.DataStoreBookDeletionSecurityRepository

interface AppContainer {
    val gradePreferencesRepository: GradePreferencesRepository
    val curriculumRepository: CurriculumRepository
    val bookDeletionSecurityRepository: BookDeletionSecurityRepository
    fun createLessonSpeechController(): LessonSpeechController
}

class DefaultAppContainer(context: Context) : AppContainer {
    private val appContext = context.applicationContext

    private val database: AppDatabase by lazy {
        AppDatabase.getInstance(appContext)
    }

    private val pdfBookStorageManager: PdfBookStorageManager by lazy {
        AndroidPdfBookStorageManager(appContext)
    }

    override val gradePreferencesRepository: GradePreferencesRepository by lazy {
        DataStoreGradePreferencesRepository(appContext)
    }

    override val bookDeletionSecurityRepository: BookDeletionSecurityRepository by lazy {
        DataStoreBookDeletionSecurityRepository(appContext)
    }

    override val curriculumRepository: CurriculumRepository by lazy {
        DefaultCurriculumRepository(
            dataSource = AssetCurriculumDataSource(appContext),
            readingProgressDao = database.readingProgressDao(),
            offlinePackageDao = database.offlinePackageDao(),
            importedBookDao = database.importedBookDao(),
            bookCoverDao = database.bookCoverDao(),
            hiddenCatalogBookDao = database.hiddenCatalogBookDao(),
            pdfBookStorageManager = pdfBookStorageManager,
            securityRepository = bookDeletionSecurityRepository
        )
    }

    override fun createLessonSpeechController(): LessonSpeechController {
        return AndroidLessonSpeechController(appContext)
    }
}

class YemenCurriculumApp : Application() {
    lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(this)
    }
}
