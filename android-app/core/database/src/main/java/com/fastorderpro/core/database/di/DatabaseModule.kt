package com.fastorderpro.core.database.di

import android.content.Context
import androidx.room.Room
import com.fastorderpro.core.database.local.FastOrderDatabase
import com.fastorderpro.core.database.local.OrderHistoryDao
import com.fastorderpro.core.database.repository.CaptainProfileRepository
import com.fastorderpro.core.database.repository.FirestoreCaptainProfileRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DatabaseModule {

    @Binds
    @Singleton
    abstract fun bindCaptainProfileRepository(
        impl: FirestoreCaptainProfileRepository
    ): CaptainProfileRepository

    companion object {
        @Provides
        @Singleton
        fun provideFirebaseAuth(): FirebaseAuth = FirebaseAuth.getInstance()

        @Provides
        @Singleton
        fun provideFirebaseFirestore(): FirebaseFirestore = FirebaseFirestore.getInstance()

        @Provides
        @Singleton
        fun provideFastOrderDatabase(
            @ApplicationContext context: Context
        ): FastOrderDatabase = Room.databaseBuilder(
            context,
            FastOrderDatabase::class.java,
            "fastorder_pro.db"
        ).fallbackToDestructiveMigration(dropAllTables = true).build()

        @Provides
        fun provideOrderHistoryDao(db: FastOrderDatabase): OrderHistoryDao = db.orderHistoryDao()
    }
}
