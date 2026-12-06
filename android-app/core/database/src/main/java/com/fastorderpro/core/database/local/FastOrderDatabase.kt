package com.fastorderpro.core.database.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        OrderHistoryEntity::class,
        ManualEarningsEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class FastOrderDatabase : RoomDatabase() {
    abstract fun orderHistoryDao(): OrderHistoryDao
}
