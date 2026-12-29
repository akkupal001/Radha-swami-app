package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PartyEntity::class,
        LedgerTransactionEntity::class,
        ProductEntity::class,
        BillEntity::class,
        StickyNoteEntity::class,
        DeviceSessionEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class KiranaDatabase : RoomDatabase() {
    abstract fun kiranaDao(): KiranaDao

    companion object {
        @Volatile
        private var INSTANCE: KiranaDatabase? = null

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE parties ADD COLUMN cloudId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE parties ADD COLUMN customerUid TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE parties SET cloudId = 'p-mig-' || id WHERE cloudId = ''")

                db.execSQL("ALTER TABLE transactions ADD COLUMN cloudId TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE transactions SET cloudId = 'tx-mig-' || id WHERE cloudId = ''")

                db.execSQL("ALTER TABLE products ADD COLUMN cloudId TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE products SET cloudId = 'pr-mig-' || id WHERE cloudId = ''")

                db.execSQL("ALTER TABLE bills ADD COLUMN cloudId TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE bills SET cloudId = 'b-mig-' || id WHERE cloudId = ''")

                db.execSQL("ALTER TABLE sticky_notes ADD COLUMN cloudId TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE sticky_notes SET cloudId = 'n-mig-' || id WHERE cloudId = ''")

                db.execSQL("ALTER TABLE device_sessions ADD COLUMN email TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): KiranaDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    KiranaDatabase::class.java,
                    "radha_soami_kirana.db"
                )
                    .addMigrations(MIGRATION_4_5)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
