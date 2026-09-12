package com.example.quickcontact

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class PreferenceManager(private val context: Context) {

    companion object {
        val LAST_COUNTRY_CODE = stringPreferencesKey("last_country_code")
        val DEFAULT_COUNTRY_CODE = stringPreferencesKey("default_country_code")
        val APP_THEME = stringPreferencesKey("app_theme")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val RECENT_NUMBERS_LIST = stringPreferencesKey("recent_numbers_list")
    }

    val lastCountryCode: Flow<String?> = context.dataStore.data.map { preferences ->
        preferences[LAST_COUNTRY_CODE]
    }

    val defaultCountryCode: Flow<String?> = context.dataStore.data.map { preferences ->
        preferences[DEFAULT_COUNTRY_CODE]
    }

    val appTheme: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[APP_THEME] ?: "system"
    }

    val appLanguage: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[APP_LANGUAGE] ?: "system"
    }

    val recentNumbers: Flow<List<String>> = context.dataStore.data.map { preferences ->
        val raw = preferences[RECENT_NUMBERS_LIST] ?: ""
        if (raw.isEmpty()) emptyList() else raw.split(",")
    }

    suspend fun saveLastCountryCode(code: String) {
        context.dataStore.edit { preferences ->
            preferences[LAST_COUNTRY_CODE] = code
        }
    }

    suspend fun saveDefaultCountryCode(code: String) {
        context.dataStore.edit { preferences ->
            preferences[DEFAULT_COUNTRY_CODE] = code
        }
    }

    suspend fun saveTheme(theme: String) {
        context.dataStore.edit { preferences ->
            preferences[APP_THEME] = theme
        }
    }

    suspend fun saveLanguage(language: String) {
        context.dataStore.edit { preferences ->
            preferences[APP_LANGUAGE] = language
        }
    }

    suspend fun addRecentNumber(number: String) {
        if (number.isBlank()) return
        context.dataStore.edit { preferences ->
            val raw = preferences[RECENT_NUMBERS_LIST] ?: ""
            val currentList = if (raw.isEmpty()) mutableListOf() else raw.split(",").toMutableList()
            
            // Remove if already exists to move it to top
            currentList.remove(number)
            // Add to top
            currentList.add(0, number)
            
            // Limit to 10
            val limitedList = if (currentList.size > 10) currentList.take(10) else currentList
            
            preferences[RECENT_NUMBERS_LIST] = limitedList.joinToString(",")
        }
    }

    suspend fun removeRecentNumber(number: String) {
        context.dataStore.edit { preferences ->
            val raw = preferences[RECENT_NUMBERS_LIST] ?: ""
            if (raw.isNotEmpty()) {
                val currentList = raw.split(",").toMutableList()
                currentList.remove(number)
                preferences[RECENT_NUMBERS_LIST] = currentList.joinToString(",")
            }
        }
    }

    suspend fun updateRecentNumber(oldNumber: String, newNumber: String) {
        if (newNumber.isBlank()) return
        context.dataStore.edit { preferences ->
            val raw = preferences[RECENT_NUMBERS_LIST] ?: ""
            if (raw.isNotEmpty()) {
                val currentList = raw.split(",").toMutableList()
                val index = currentList.indexOf(oldNumber)
                if (index != -1) {
                    currentList[index] = newNumber
                    preferences[RECENT_NUMBERS_LIST] = currentList.distinct().joinToString(",")
                }
            }
        }
    }

    suspend fun clearRecentNumbers() {
        context.dataStore.edit { preferences ->
            preferences[RECENT_NUMBERS_LIST] = ""
        }
    }
}
