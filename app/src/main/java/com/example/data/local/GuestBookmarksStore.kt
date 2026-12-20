package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.guestBookmarksDataStore by preferencesDataStore(name = "guest_bookmarks_store")

/**
 * Device-local DataStore for guest bookmarks and persistent user filter preferences
 * (such as the maximum tender value ceiling).
 */
class GuestBookmarksStore(private val context: Context) {
    private val savedIdsKey = stringSetPreferencesKey("guest_saved_tender_ids")
    private val maxTenderValueKey = doublePreferencesKey("max_tender_value_inr")

    val savedTenderIds: Flow<Set<String>> = context.guestBookmarksDataStore.data.map { prefs ->
        prefs[savedIdsKey] ?: emptySet()
    }

    val maxTenderValueLimit: Flow<Double?> = context.guestBookmarksDataStore.data.map { prefs ->
        prefs[maxTenderValueKey]?.takeIf { it > 0.0 }
    }

    suspend fun setMaxTenderValueLimit(valueInr: Double?) {
        context.guestBookmarksDataStore.edit { prefs ->
            if (valueInr == null || valueInr <= 0.0) {
                prefs.remove(maxTenderValueKey)
            } else {
                prefs[maxTenderValueKey] = valueInr
            }
        }
    }

    suspend fun toggle(tenderId: String): Boolean {
        var added = false
        context.guestBookmarksDataStore.edit { prefs ->
            val current = prefs[savedIdsKey]?.toMutableSet() ?: mutableSetOf()
            if (current.contains(tenderId)) {
                current.remove(tenderId)
                added = false
            } else {
                current.add(tenderId)
                added = true
            }
            prefs[savedIdsKey] = current
        }
        return added
    }

    suspend fun clear() {
        context.guestBookmarksDataStore.edit { prefs ->
            prefs.remove(savedIdsKey)
        }
    }
}
