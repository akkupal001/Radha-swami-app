package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PartyEntity::class,
        LedgerTransactionEntity::class,
        ProductEntity::class,
        BillEntity::class,
        StickyNoteEntity::class,
        DeviceSessionEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class KiranaDatabase : RoomDatabase() {
    abstract fun kiranaDao(): KiranaDao

    companion object {
        @Volatile
        private var INSTANCE: KiranaDatabase? = null

        fun getInstance(context: Context): KiranaDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    KiranaDatabase::class.java,
                    "radha_soami_kirana.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
