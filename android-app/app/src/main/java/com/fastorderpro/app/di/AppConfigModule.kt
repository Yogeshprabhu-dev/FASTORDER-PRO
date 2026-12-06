package com.fastorderpro.app.di

import com.fastorderpro.app.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Named

@Module
@InstallIn(SingletonComponent::class)
object AppConfigModule {

    @Provides
    @Named("paymentBackendUrl")
    fun providePaymentBackendUrl(): String = BuildConfig.PAYMENT_BACKEND_URL
}
