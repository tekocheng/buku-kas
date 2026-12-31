package id.kas.buku.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.UUID

class EnumConverters {
    @TypeConverter
    fun fromTransactionType(value: TransactionType): String = value.name

    @TypeConverter
    fun toTransactionType(value: String): TransactionType = TransactionType.valueOf(value)

    @TypeConverter
    fun fromPaymentMethod(value: PaymentMethod): String = value.name

    @TypeConverter
    fun toPaymentMethod(value: String): PaymentMethod = PaymentMethod.valueOf(value)

    @TypeConverter
    fun fromExpenseCategory(value: ExpenseCategory?): String? = value?.name

    @TypeConverter
    fun toExpenseCategory(value: String?): ExpenseCategory? =
        value?.let { ExpenseCategory.fromBackupCode(it) ?: ExpenseCategory.LAINNYA }
}

@Database(
    entities = [ServiceEntity::class, TransactionEntity::class],
    version = 2,
    exportSchema = true,
)
@TypeConverters(EnumConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun serviceDao(): ServiceDao
    abstract fun transactionDao(): TransactionDao

    companion object {
        private const val DB_NAME = "buku_kas.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_serviceId` ON `transactions` (`serviceId`)")
            }
        }

        private val SEED_CALLBACK = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                BusinessTemplates.DEFAULT_UMUM.items.forEachIndexed { idx, item ->
                    val values = ContentValues().apply {
                        put("exportUuid", UUID.randomUUID().toString())
                        put("name", item.name)
                        put("category", item.category)
                        put("priceRupiah", item.priceRupiah)
                        put("active", 1)
                        put("sortOrder", idx + 1)
                    }
                    db.insert("services", SQLiteDatabase.CONFLICT_IGNORE, values)
                }
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DB_NAME,
            )
                .addMigrations(MIGRATION_1_2)
                .addCallback(SEED_CALLBACK)
                .build()
    }
}
