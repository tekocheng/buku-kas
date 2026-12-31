package id.kas.buku.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ServiceDao {
    @Query("SELECT * FROM services WHERE active = 1 ORDER BY sortOrder ASC, id ASC")
    fun observeActive(): Flow<List<ServiceEntity>>

    @Query("SELECT * FROM services ORDER BY active DESC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<ServiceEntity>>

    @Query("SELECT * FROM services ORDER BY id ASC")
    suspend fun getAll(): List<ServiceEntity>

    @Query("SELECT id FROM services WHERE exportUuid = :uuid LIMIT 1")
    suspend fun getIdByUuid(uuid: String): Long?

    @Query("SELECT COUNT(*) FROM services")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(service: ServiceEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(service: ServiceEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(services: List<ServiceEntity>): List<Long>

    @Update
    suspend fun update(service: ServiceEntity)

    @Query("UPDATE services SET active = :active WHERE id = :id")
    suspend fun setActive(id: Long, active: Boolean)

    @Query("DELETE FROM services WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM services")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Query(
        "SELECT * FROM transactions " +
            "WHERE createdAtEpochMs >= :startMs AND createdAtEpochMs < :endMs " +
            "ORDER BY createdAtEpochMs DESC, id DESC",
    )
    fun observeInRange(startMs: Long, endMs: Long): Flow<List<TransactionEntity>>

    @Query(
        "SELECT COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amountRupiah ELSE 0 END), 0) AS incomeRupiah, " +
            "COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amountRupiah ELSE 0 END), 0) AS expenseRupiah, " +
            "COALESCE(SUM(CASE WHEN type = 'INCOME' THEN 1 ELSE 0 END), 0) AS incomeCount, " +
            "COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN 1 ELSE 0 END), 0) AS expenseCount " +
            "FROM transactions " +
            "WHERE createdAtEpochMs >= :startMs AND createdAtEpochMs < :endMs",
    )
    fun observeTotalsInRange(startMs: Long, endMs: Long): Flow<PeriodTotals>

    @Query(
        "SELECT plateNumber FROM transactions " +
            "WHERE plateNumber IS NOT NULL AND plateNumber != '' " +
            "GROUP BY plateNumber " +
            "ORDER BY MAX(createdAtEpochMs) DESC LIMIT 200",
    )
    fun observeRecentPlates(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun count(): Int

    @Query("SELECT * FROM transactions ORDER BY createdAtEpochMs ASC, id ASC")
    suspend fun getAllOrdered(): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(transactions: List<TransactionEntity>): List<Long>

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("UPDATE transactions SET serviceId = NULL WHERE serviceId = :serviceId")
    suspend fun clearServiceId(serviceId: Long)

    @Query("UPDATE transactions SET serviceId = NULL WHERE serviceId IS NOT NULL")
    suspend fun clearAllServiceIds()

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}
