package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface KiranaDao {
    // Parties
    @Query("SELECT * FROM parties ORDER BY name ASC")
    fun observeAllParties(): Flow<List<PartyEntity>>

    @Query("SELECT * FROM parties")
    suspend fun getAllPartiesOnce(): List<PartyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertParty(party: PartyEntity): Long

    @Update
    suspend fun updateParty(party: PartyEntity)

    @Delete
    suspend fun deleteParty(party: PartyEntity)

    // Transactions
    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    fun observeAllTransactions(): Flow<List<LedgerTransactionEntity>>

    @Query("SELECT * FROM transactions WHERE partyId = :partyId ORDER BY timestamp DESC")
    fun observeTransactionsForParty(partyId: Long): Flow<List<LedgerTransactionEntity>>

    @Query("SELECT * FROM transactions")
    suspend fun getAllTransactionsOnce(): List<LedgerTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(tx: LedgerTransactionEntity): Long

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransactionById(id: Long)

    // Products
    @Query("SELECT * FROM products ORDER BY name ASC")
    fun observeAllProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products")
    suspend fun getAllProductsOnce(): List<ProductEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(product: ProductEntity): Long

    @Update
    suspend fun updateProduct(product: ProductEntity)

    @Delete
    suspend fun deleteProduct(product: ProductEntity)

    @Query("UPDATE products SET stockQty = MAX(0.0, stockQty + :delta), updatedAt = :timestamp WHERE id = :productId")
    suspend fun adjustStock(productId: Long, delta: Double, timestamp: Long = System.currentTimeMillis())

    // Bills
    @Query("SELECT * FROM bills ORDER BY timestamp DESC")
    fun observeAllBills(): Flow<List<BillEntity>>

    @Query("SELECT * FROM bills")
    suspend fun getAllBillsOnce(): List<BillEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBill(bill: BillEntity): Long

    // Sticky Notes
    @Query("SELECT * FROM sticky_notes ORDER BY updatedAt DESC")
    fun observeAllStickyNotes(): Flow<List<StickyNoteEntity>>

    @Query("SELECT * FROM sticky_notes")
    suspend fun getAllStickyNotesOnce(): List<StickyNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStickyNote(note: StickyNoteEntity): Long

    @Update
    suspend fun updateStickyNote(note: StickyNoteEntity)

    @Delete
    suspend fun deleteStickyNote(note: StickyNoteEntity)

    // Device Sessions (max 3 concurrent)
    @Query("SELECT * FROM device_sessions ORDER BY loggedInAt ASC")
    fun observeDeviceSessions(): Flow<List<DeviceSessionEntity>>

    @Query("SELECT * FROM device_sessions ORDER BY loggedInAt ASC")
    suspend fun getDeviceSessionsOnce(): List<DeviceSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeviceSession(session: DeviceSessionEntity)

    @Query("DELETE FROM device_sessions WHERE deviceId = :deviceId")
    suspend fun deleteDeviceSession(deviceId: String)

    @Query("UPDATE device_sessions SET lastSyncAt = :syncTime WHERE isCurrentDevice = 1")
    suspend fun updateCurrentDeviceSync(syncTime: Long)

    @Query("UPDATE device_sessions SET isCurrentDevice = 0")
    suspend fun clearCurrentDeviceFlags()

    // Atomic Bill Creation + Stock Deduction + Optional Customer Udhar Entry
    @Transaction
    suspend fun createBillAtomically(
        bill: BillEntity,
        lineItems: List<BillLineItem>,
        addToCustomerUdhar: Boolean
    ): Long {
        val billId = insertBill(bill)
        val now = bill.timestamp
        for (item in lineItems) {
            if (item.productId != null) {
                adjustStock(item.productId, -item.quantity, now)
            }
        }
        if (addToCustomerUdhar && bill.customerId != null && bill.grandTotal > 0.0) {
            insertTransaction(
                LedgerTransactionEntity(
                    partyId = bill.customerId,
                    type = TransactionType.UDHAR.name,
                    amount = bill.grandTotal,
                    note = "${bill.billType} Bill #${bill.billNumber} (${lineItems.size} items)",
                    billNumber = bill.billNumber,
                    timestamp = now
                )
            )
        }
        return billId
    }

    // Clear & Restore Backup
    @Query("DELETE FROM parties")
    suspend fun clearParties()

    @Query("DELETE FROM transactions")
    suspend fun clearTransactions()

    @Query("DELETE FROM products")
    suspend fun clearProducts()

    @Query("DELETE FROM bills")
    suspend fun clearBills()

    @Query("DELETE FROM sticky_notes")
    suspend fun clearStickyNotes()

    @Transaction
    suspend fun restoreFromBackup(
        parties: List<PartyEntity>,
        transactions: List<LedgerTransactionEntity>,
        products: List<ProductEntity>,
        bills: List<BillEntity>,
        stickyNotes: List<StickyNoteEntity>
    ) {
        clearTransactions()
        clearBills()
        clearParties()
        clearProducts()
        clearStickyNotes()
        parties.forEach { insertParty(it) }
        transactions.forEach { insertTransaction(it) }
        products.forEach { insertProduct(it) }
        bills.forEach { insertBill(it) }
        stickyNotes.forEach { insertStickyNote(it) }
    }
}
