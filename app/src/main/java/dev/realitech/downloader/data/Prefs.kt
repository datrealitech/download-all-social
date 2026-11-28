package dev.realitech.downloader.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("settings")

class Prefs(private val context: Context) {
    private fun flag(key: Preferences.Key<Boolean>): Flow<Boolean> =
        context.store.data.map { it[key] ?: false }.distinctUntilChanged()

    val onboarded = flag(ONBOARDED)
    /** Last entitlement Play Billing confirmed, so Premium survives being offline. */
    val premiumCached = flag(PREMIUM)
    val debugPremium = flag(DEBUG_PREMIUM)
    val privateDefault = flag(PRIVATE_DEFAULT)
    val lastEngineUpdate: Flow<Long> = context.store.data.map { it[ENGINE_UPDATE] ?: 0L }

    suspend fun setOnboarded() = set(ONBOARDED, true)
    suspend fun setPremiumCached(v: Boolean) = set(PREMIUM, v)
    suspend fun setDebugPremium(v: Boolean) = set(DEBUG_PREMIUM, v)
    suspend fun setPrivateDefault(v: Boolean) = set(PRIVATE_DEFAULT, v)
    suspend fun setLastEngineUpdate(t: Long) {
        context.store.edit { it[ENGINE_UPDATE] = t }
    }

    private suspend fun set(key: Preferences.Key<Boolean>, v: Boolean) {
        context.store.edit { it[key] = v }
    }

    private companion object {
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val PREMIUM = booleanPreferencesKey("premium")
        val DEBUG_PREMIUM = booleanPreferencesKey("debug_premium")
        val PRIVATE_DEFAULT = booleanPreferencesKey("private_default")
        val ENGINE_UPDATE = longPreferencesKey("engine_update")
    }
}
