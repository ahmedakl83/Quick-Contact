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
        val DEFAULT_MESSAGE = stringPreferencesKey("default_message")
        val RECENT_NUMBERS_LIST = stringPreferencesKey("recent_numbers_list")
    }

    val lastCountryCode: Flow<String?> = context.dataStore.data.map { preferences ->
        preferences[LAST_COUNTRY_CODE]
    }

    val defaultMessage: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[DEFAULT_MESSAGE] ?: ""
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

    suspend fun saveDefaultMessage(message: String) {
        context.dataStore.edit { preferences ->
            preferences[DEFAULT_MESSAGE] = message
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
}
