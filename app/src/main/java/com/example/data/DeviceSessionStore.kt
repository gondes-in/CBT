package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.UUID

private val Context.cbtDataStore: DataStore<Preferences> by preferencesDataStore(name = "cbt_tsamaco_prefs")

class DeviceSessionStore(context: Context) {
    private val appContext = context.applicationContext
    private val keyDeviceId = stringPreferencesKey("device_session_id")
    private val keyLastStudentName = stringPreferencesKey("last_student_name")
    private val keyLastStudentMadrasah = stringPreferencesKey("last_student_madrasah")
    private val keyLastMapelId = stringPreferencesKey("last_student_mapel_id")
    private val keySupervisedMapelId = stringPreferencesKey("pengawas_supervised_mapel_id")
    private val keyPembimbingMadrasah = stringPreferencesKey("pembimbing_madrasah_filter")
    private val keyThemeMode = stringPreferencesKey("app_theme_mode")

    private val safePrefsFlow: Flow<Preferences> = appContext.cbtDataStore.data
        .catch { err ->
            if (err is IOException) {
                emit(emptyPreferences())
            } else {
                emit(emptyPreferences())
            }
        }

    val themeModeFlow: Flow<ThemeMode> = safePrefsFlow.map { prefs ->
        when (prefs[keyThemeMode]) {
            ThemeMode.LIGHT.name -> ThemeMode.LIGHT
            ThemeMode.DARK.name -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        try {
            appContext.cbtDataStore.edit { it[keyThemeMode] = mode.name }
        } catch (_: Exception) {
            // Keep in-memory theme state responsive even if disk write fails
        }
    }

    suspend fun getOrCreateDeviceId(): String {
        val prefs = safePrefsFlow.first()
        val existing = prefs[keyDeviceId]
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString()
        runCatching {
            appContext.cbtDataStore.edit { it[keyDeviceId] = generated }
        }
        return generated
    }

    data class SavedStudentIdentity(
        val nama: String,
        val asalMadrasah: String,
        val mapelId: String,
    )

    suspend fun getLastIdentity(): SavedStudentIdentity {
        val prefs = safePrefsFlow.first()
        return SavedStudentIdentity(
            nama = prefs[keyLastStudentName].orEmpty(),
            asalMadrasah = prefs[keyLastStudentMadrasah].orEmpty(),
            mapelId = prefs[keyLastMapelId].orEmpty(),
        )
    }

    suspend fun saveLastIdentity(name: String, asalMadrasah: String, mapelId: String) {
        runCatching {
            appContext.cbtDataStore.edit {
                it[keyLastStudentName] = name.trim()
                it[keyLastStudentMadrasah] = asalMadrasah.trim()
                it[keyLastMapelId] = mapelId.trim()
            }
        }
    }

    suspend fun getSupervisedMapelId(): String {
        val prefs = safePrefsFlow.first()
        return prefs[keySupervisedMapelId].orEmpty()
    }

    suspend fun saveSupervisedMapelId(mapelId: String) {
        runCatching {
            appContext.cbtDataStore.edit {
                it[keySupervisedMapelId] = mapelId.trim()
            }
        }
    }

    suspend fun getPembimbingMadrasah(): String {
        val prefs = safePrefsFlow.first()
        return prefs[keyPembimbingMadrasah].orEmpty()
    }

    suspend fun savePembimbingMadrasah(madrasah: String) {
        runCatching {
            appContext.cbtDataStore.edit {
                it[keyPembimbingMadrasah] = madrasah.trim()
            }
        }
    }
}
