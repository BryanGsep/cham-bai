package vn.chambai.feature.communitybank.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The registry URL is editable so:
 *   - Power users can fork the GitHub repo and point to their copy
 *   - Trường học can host their own private registry on internal infra
 *   - We can move the canonical repo without shipping a new APK
 *
 * Everything else (cache, imported packs) stays in DataStore beside it.
 */
class RegistryConfig(private val context: Context) {

    val rootUrlFlow: Flow<String> = context.communityDataStore.data.map { prefs ->
        prefs[ROOT_URL_KEY] ?: DEFAULT_ROOT_URL
    }

    val importedPackIdsFlow: Flow<Set<String>> = context.communityDataStore.data.map { prefs ->
        prefs[IMPORTED_PACK_IDS_KEY]
            ?.split(",")
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()
    }

    suspend fun setRootUrl(url: String) {
        context.communityDataStore.edit { it[ROOT_URL_KEY] = url.trim() }
    }

    suspend fun resetRootUrl() {
        context.communityDataStore.edit { it.remove(ROOT_URL_KEY) }
    }

    suspend fun markImported(packId: String) {
        context.communityDataStore.edit { prefs ->
            val current = prefs[IMPORTED_PACK_IDS_KEY]
                ?.split(",")?.filter { it.isNotBlank() }?.toMutableSet()
                ?: mutableSetOf()
            current.add(packId)
            prefs[IMPORTED_PACK_IDS_KEY] = current.joinToString(",")
        }
    }

    companion object {
        private val ROOT_URL_KEY = stringPreferencesKey("registry_root_url")
        private val IMPORTED_PACK_IDS_KEY = stringPreferencesKey("imported_pack_ids")

        // Once the GitHub repo is published, replace this with the raw URL of
        // the released branch's index.json. For now we ship a placeholder
        // that fails gracefully so the UI can show the contribute screen.
        const val DEFAULT_ROOT_URL =
            "https://raw.githubusercontent.com/chambai-vn/community-bank/main/"
    }
}

private val Context.communityDataStore by preferencesDataStore("community_bank_prefs")
