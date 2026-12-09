package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.yemenPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "yemen_curriculum_preferences"
)

data class UserPreferences(
    val selectedGradeNumber: Int?,
    val readerFontScale: Float
)

sealed interface PreferencesLoadState {
    data object Loading : PreferencesLoadState
    data class Ready(val preferences: UserPreferences) : PreferencesLoadState
}

interface GradePreferencesRepository {
    val preferencesState: Flow<PreferencesLoadState>
    suspend fun saveSelectedGrade(gradeNumber: Int)
    suspend fun clearSelectedGrade()
    suspend fun saveReaderFontScale(scale: Float)
}

class DataStoreGradePreferencesRepository(
    private val context: Context
) : GradePreferencesRepository {

    private object Keys {
        val SELECTED_GRADE = intPreferencesKey("selected_grade_number")
        val READER_FONT_SCALE = floatPreferencesKey("reader_font_scale")
    }

    override val preferencesState: Flow<PreferencesLoadState> =
        context.yemenPrefsDataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { prefs ->
                val rawGrade = prefs[Keys.SELECTED_GRADE]
                val validGrade = rawGrade?.takeIf { it in 1..6 }
                val scale = (prefs[Keys.READER_FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.5f)
                PreferencesLoadState.Ready(
                    UserPreferences(
                        selectedGradeNumber = validGrade,
                        readerFontScale = scale
                    )
                )
            }

    override suspend fun saveSelectedGrade(gradeNumber: Int) {
        require(gradeNumber in 1..6) { "الصف المسموح من 1 إلى 6 فقط" }
        context.yemenPrefsDataStore.edit { prefs ->
            prefs[Keys.SELECTED_GRADE] = gradeNumber
        }
    }

    override suspend fun clearSelectedGrade() {
        context.yemenPrefsDataStore.edit { prefs ->
            prefs.remove(Keys.SELECTED_GRADE)
        }
    }

    override suspend fun saveReaderFontScale(scale: Float) {
        val clamped = scale.coerceIn(0.85f, 1.5f)
        context.yemenPrefsDataStore.edit { prefs ->
            prefs[Keys.READER_FONT_SCALE] = clamped
        }
    }
}
