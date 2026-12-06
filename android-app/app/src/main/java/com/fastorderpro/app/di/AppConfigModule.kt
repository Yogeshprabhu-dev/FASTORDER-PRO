package com.fastorderpro.app.di

import android.content.Context
import com.fastorderpro.app.BuildConfig
import com.fastorderpro.core.designsystem.theme.ThemePreferenceStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppConfigModule {

    @Provides
    @Named("paymentBackendUrl")
    fun providePaymentBackendUrl(): String = BuildConfig.PAYMENT_BACKEND_URL

    @Provides
    @Singleton
    fun provideThemePreferenceStore(
        @ApplicationContext context: Context
    ): ThemePreferenceStore = ThemePreferenceStore(context)
}
