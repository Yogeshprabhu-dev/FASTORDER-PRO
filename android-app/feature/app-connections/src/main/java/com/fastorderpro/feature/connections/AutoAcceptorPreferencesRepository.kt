package com.fastorderpro.feature.connections

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fastorderpro.engine.acceptance.AutoAcceptorConfig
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

private val Context.connectionsDataStore: DataStore<Preferences> by preferencesDataStore(name = "fastorder_connections")

interface AutoAcceptorPreferencesRepository {
    fun observeConfig(): Flow<AutoAcceptorConfig>
    suspend fun saveConfig(config: AutoAcceptorConfig)
}

@Singleton
class DataStoreAutoAcceptorPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) : AutoAcceptorPreferencesRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val configKey = stringPreferencesKey("auto_acceptor_config")

    override fun observeConfig(): Flow<AutoAcceptorConfig> =
        context.connectionsDataStore.data.map { prefs ->
            val raw = prefs[configKey]
            if (raw.isNullOrBlank()) {
                AutoAcceptorConfig()
            } else {
                runCatching { json.decodeFromString<AutoAcceptorConfig>(raw) }
                    .getOrElse { AutoAcceptorConfig() }
            }
        }

    override suspend fun saveConfig(config: AutoAcceptorConfig) {
        context.connectionsDataStore.edit { prefs ->
            prefs[configKey] = json.encodeToString(config)
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AppConnectionsModule {
    @Binds
    @Singleton
    abstract fun bindAutoAcceptorPreferencesRepository(
        impl: DataStoreAutoAcceptorPreferencesRepository
    ): AutoAcceptorPreferencesRepository
}
