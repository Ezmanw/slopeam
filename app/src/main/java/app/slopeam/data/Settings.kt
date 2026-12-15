package app.slopeam.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

class Settings(private val context: Context) {
    private val swearingKey = booleanPreferencesKey("swearing")
    private val maxSlopKey = booleanPreferencesKey("max_slop_unlocked")

    /** Off by default so the Play Store build stays clean. */
    val swearing: Flow<Boolean> = context.dataStore.data.map { it[swearingKey] ?: false }
    val maxSlopUnlocked: Flow<Boolean> = context.dataStore.data.map { it[maxSlopKey] ?: false }

    suspend fun setSwearing(on: Boolean) = context.dataStore.edit { it[swearingKey] = on }
    suspend fun unlockMaxSlop() = context.dataStore.edit { it[maxSlopKey] = true }
}
