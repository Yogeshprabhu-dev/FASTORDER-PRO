package com.fastorderpro.feature.filters

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.engine.decision.PlatformFilterConfig
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.filterDataStore: DataStore<Preferences> by preferencesDataStore(name = "fastorder_filters")

interface FilterPreferencesRepository {
    fun observeAllConfigs(): Flow<Map<DriverPlatform, PlatformFilterConfig>>
    suspend fun savePlatformConfig(config: PlatformFilterConfig)
    suspend fun resetPlatformToDefault(platform: DriverPlatform)
}

@Singleton
class DataStoreFilterPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) : FilterPreferencesRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun observeAllConfigs(): Flow<Map<DriverPlatform, PlatformFilterConfig>> =
        context.filterDataStore.data.map { prefs ->
            DriverPlatform.entries.associateWith { platform ->
                val raw = prefs[keyFor(platform)]
                if (raw.isNullOrBlank()) {
                    PlatformFilterConfig(platform = platform)
                } else {
                    runCatching { json.decodeFromString<PlatformFilterConfig>(raw) }
                        .getOrElse { PlatformFilterConfig(platform = platform) }
                }
            }
        }

    override suspend fun savePlatformConfig(config: PlatformFilterConfig) {
        context.filterDataStore.edit { prefs ->
            prefs[keyFor(config.platform)] = json.encodeToString(config)
        }
    }

    override suspend fun resetPlatformToDefault(platform: DriverPlatform) {
        context.filterDataStore.edit { prefs ->
            prefs.remove(keyFor(platform))
        }
    }

    private fun keyFor(platform: DriverPlatform) =
        stringPreferencesKey("filter_config_${platform.id}")
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SmartFiltersModule {
    @Binds
    @Singleton
    abstract fun bindFilterPreferencesRepository(
        impl: DataStoreFilterPreferencesRepository
    ): FilterPreferencesRepository
}
