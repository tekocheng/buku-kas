package id.kas.buku.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class TransactionType(val label: String) {
    INCOME("Pemasukan"),
    EXPENSE("Pengeluaran"),
}

enum class PaymentMethod(val label: String) {
    TUNAI("Tunai"),
    QRIS("QRIS"),
    TRANSFER("Transfer"),
}

enum class ExpenseCategory(val label: String) {
    BAHAN_OPERASIONAL("Bahan & stok"),
    LISTRIK_AIR("Listrik & air"),
    GAJI("Gaji / komisi"),
    PERAWATAN("Perawatan alat"),
    LAINNYA("Lainnya");

    companion object {
        fun fromBackupCode(code: String): ExpenseCategory? = when (code) {
            "SABUN_KIMIA" -> BAHAN_OPERASIONAL
            else -> entries.firstOrNull { it.name == code }
        }
    }
}

@Entity(
    tableName = "services",
    indices = [
        Index(value = ["exportUuid"], unique = true),
    ],
)
data class ServiceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val exportUuid: String = UUID.randomUUID().toString(),
    val name: String,
    val category: String,
    val priceRupiah: Long,
    val active: Boolean = true,
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["createdAtEpochMs"]),
        Index(value = ["plateNumber"]),
        Index(value = ["serviceId"]),
        Index(value = ["exportUuid"], unique = true),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val exportUuid: String = UUID.randomUUID().toString(),
    val type: TransactionType,
    val amountRupiah: Long,
    val paymentMethod: PaymentMethod,
    val serviceId: Long? = null,
    val serviceNameSnapshot: String,
    // Kept as plateNumber in DB & JSON for full backup compatibility with v1.0.
    val plateNumber: String? = null,
    val customerName: String? = null,
    val customerPhone: String? = null,
    val expenseCategory: ExpenseCategory? = null,
    val note: String = "",
    val createdAtEpochMs: Long,
)

data class PeriodTotals(
    val incomeRupiah: Long,
    val expenseRupiah: Long,
    val incomeCount: Int,
    val expenseCount: Int = 0,
) {
    val netProfitRupiah: Long get() = incomeRupiah - expenseRupiah
    val totalCount: Int get() = incomeCount + expenseCount
}
