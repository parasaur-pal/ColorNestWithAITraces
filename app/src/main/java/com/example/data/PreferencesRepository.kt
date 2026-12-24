package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.colorNestDataStore by preferencesDataStore(name = "colornest_prefs")

data class AppPreferences(
    val autoStripWhiteBackground: Boolean = true,
    val storePreviewsOnlyLocally: Boolean = false,
    val darkModeEnabled: Boolean = false,
    val driveFolderId: String = "",
    val connectedGoogleEmail: String = "",
    val driveFolderReorgPromptHandled: Boolean = false,
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val AUTO_STRIP_BG = booleanPreferencesKey("auto_strip_bg")
        val STORE_PREVIEWS_ONLY = booleanPreferencesKey("store_previews_only")
        val DARK_MODE_ENABLED = booleanPreferencesKey("dark_mode_enabled")
        val DRIVE_FOLDER_ID = stringPreferencesKey("drive_folder_id")
        val CONNECTED_GOOGLE_EMAIL = stringPreferencesKey("connected_google_email")
        val DRIVE_FOLDER_REORG_PROMPT_HANDLED = booleanPreferencesKey("drive_folder_reorg_prompt_v1_handled")
    }

    val preferences: Flow<AppPreferences> = context.colorNestDataStore.data.map { prefs ->
        AppPreferences(
            autoStripWhiteBackground = prefs[Keys.AUTO_STRIP_BG] ?: true,
            storePreviewsOnlyLocally = prefs[Keys.STORE_PREVIEWS_ONLY] ?: false,
            darkModeEnabled = prefs[Keys.DARK_MODE_ENABLED] ?: false,
            driveFolderId = prefs[Keys.DRIVE_FOLDER_ID] ?: "",
            connectedGoogleEmail = prefs[Keys.CONNECTED_GOOGLE_EMAIL] ?: "",
            driveFolderReorgPromptHandled = prefs[Keys.DRIVE_FOLDER_REORG_PROMPT_HANDLED] ?: false,
        )
    }

    suspend fun getSnapshot(): AppPreferences = preferences.first()

    suspend fun setAutoStripWhiteBackground(enabled: Boolean) {
        context.colorNestDataStore.edit { it[Keys.AUTO_STRIP_BG] = enabled }
    }

    suspend fun setStorePreviewsOnlyLocally(enabled: Boolean) {
        context.colorNestDataStore.edit { it[Keys.STORE_PREVIEWS_ONLY] = enabled }
    }

    suspend fun setDarkModeEnabled(enabled: Boolean) {
        context.colorNestDataStore.edit { it[Keys.DARK_MODE_ENABLED] = enabled }
    }

    suspend fun setDriveFolderId(folderId: String) {
        context.colorNestDataStore.edit { it[Keys.DRIVE_FOLDER_ID] = folderId }
    }

    suspend fun setConnectedGoogleEmail(email: String) {
        context.colorNestDataStore.edit { it[Keys.CONNECTED_GOOGLE_EMAIL] = email }
    }

    suspend fun setDriveFolderReorgPromptHandled(handled: Boolean) {
        context.colorNestDataStore.edit { it[Keys.DRIVE_FOLDER_REORG_PROMPT_HANDLED] = handled }
    }
}
