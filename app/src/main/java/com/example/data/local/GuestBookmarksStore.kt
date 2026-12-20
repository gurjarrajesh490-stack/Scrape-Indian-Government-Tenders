package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.guestBookmarksDataStore by preferencesDataStore(name = "guest_bookmarks_store")

/**
 * Device-local DataStore fallback for guest users browsing without signing in.
 * When a user signs in with Google, bookmarks sync directly to Firestore.
 */
class GuestBookmarksStore(private val context: Context) {
    private val savedIdsKey = stringSetPreferencesKey("guest_saved_tender_ids")

    val savedTenderIds: Flow<Set<String>> = context.guestBookmarksDataStore.data.map { prefs ->
        prefs[savedIdsKey] ?: emptySet()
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
