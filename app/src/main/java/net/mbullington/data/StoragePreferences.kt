package net.mbullington.data

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "storage_prefs")

class StoragePreferences(private val context: Context) {

    companion object {
        private val LIBRARY_URI = stringPreferencesKey("library_uri")
        private val LIBRARY_PATH = stringPreferencesKey("library_path")
    }

    val libraryUri: Flow<Uri?> = context.dataStore.data.map { prefs ->
        // First try file path, then fall back to URI
        prefs[LIBRARY_PATH]?.let { File(it).toUri() }
            ?: prefs[LIBRARY_URI]?.let { Uri.parse(it) }
    }

    val libraryPath: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[LIBRARY_PATH]
    }

    suspend fun setLibraryPath(path: String) {
        context.dataStore.edit { prefs ->
            prefs[LIBRARY_PATH] = path
            // Clear old URI if present
            prefs.remove(LIBRARY_URI)
        }
    }

    suspend fun setLibraryUri(uri: Uri) {
        // Take persistable permission for SAF URIs
        try {
            val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (e: Exception) {
            // May fail for file:// URIs, which is OK
        }

        context.dataStore.edit { prefs ->
            prefs[LIBRARY_URI] = uri.toString()
        }
    }

    suspend fun clearLibraryUri() {
        context.dataStore.edit { prefs ->
            prefs.remove(LIBRARY_URI)
            prefs.remove(LIBRARY_PATH)
        }
    }
}
