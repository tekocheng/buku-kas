package id.kas.buku.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import id.kas.buku.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

const val BACKUP_SCHEMA_VERSION = 1
const val MAX_BACKUP_BYTES = 20 * 1024 * 1024
const val MAX_TX_AMOUNT_RUPIAH = 999_999_999_999L
private const val ONE_HOUR_MS = 60L * 60L * 1000L
private const val ONE_YEAR_MS = 365L * 24L * 60L * 60L * 1000L

internal fun readUtf8Bounded(
    stream: InputStream,
    maxBytes: Int = MAX_BACKUP_BYTES,
    label: String = "File backup",
): String {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0
    while (true) {
        val read = stream.read(buffer)
        if (read == -1) break
        total += read
        if (total > maxBytes) {
            throw IllegalArgumentException("$label terlalu besar (maks ${maxBytes / (1024 * 1024)} MB).")
        }
        out.write(buffer, 0, read)
    }
    return out.toString(Charsets.UTF_8.name())
}

@Serializable
data class BackupShopProfileDto(
    val shopName: String,
    val address: String = "",
    val phone: String = "",
    val receiptFooter: String = "",
    val paperWidthMm: Int = 58,
)

@Serializable
data class BackupPayload(
    val schemaVersion: Int,
    val exportedAtEpochMs: Long,
    val services: List<BackupServiceDto>,
    val transactions: List<BackupTransactionDto>,
    val shopProfile: BackupShopProfileDto? = null,
)

@Serializable
data class BackupServiceDto(
    val exportUuid: String,
    val name: String,
    val category: String,
    val priceRupiah: Long,
    val active: Boolean = true,
    val sortOrder: Int = 0,
)

@Serializable
data class BackupTransactionDto(
    val exportUuid: String,
    val type: String,
    val amountRupiah: Long,
    val paymentMethod: String,
    val serviceUuid: String? = null,
    val serviceNameSnapshot: String,
    val plateNumber: String? = null,
    val customerName: String? = null,
    val customerPhone: String? = null,
    val expenseCategory: String? = null,
    val note: String = "",
    val createdAtEpochMs: Long,
)

data class RestoreResult(
    val servicesInserted: Int,
    val transactionsInserted: Int,
)

data class BackupPreview(
    val uri: Uri?,
    val rawJson: String?,
    val label: String,
    val serviceCount: Int,
    val transactionCount: Int,
    val fromDrive: Boolean = false,
)

enum class RestoreMode {
    MERGE,
    REPLACE,
}

enum class ExportFormat(val mimeType: String, val extension: String) {
    JSON("application/json", "json"),
    CSV("text/csv", "csv"),
}

object BackupCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeJson(
        services: List<ServiceEntity>,
        transactions: List<TransactionEntity>,
        exportedAtEpochMs: Long = System.currentTimeMillis(),
        shopProfile: ShopProfile? = null,
    ): String {
        val serviceUuidById = services.associate { it.id to it.exportUuid }
        val profileDto = shopProfile?.let {
            BackupShopProfileDto(
                shopName = it.shopName,
                address = it.address,
                phone = it.phone,
                receiptFooter = it.receiptFooter,
                paperWidthMm = if (it.paperWidthMm >= 80) 80 else 58,
            )
        }
        val payload = BackupPayload(
            schemaVersion = BACKUP_SCHEMA_VERSION,
            exportedAtEpochMs = exportedAtEpochMs,
            services = services.map {
                BackupServiceDto(
                    exportUuid = it.exportUuid,
                    name = it.name,
                    category = Formatters.normalizeCategory(it.category),
                    priceRupiah = it.priceRupiah,
                    active = it.active,
                    sortOrder = it.sortOrder,
                )
            },
            transactions = transactions.map {
                BackupTransactionDto(
                    exportUuid = it.exportUuid,
                    type = it.type.name,
                    amountRupiah = it.amountRupiah,
                    paymentMethod = it.paymentMethod.name,
                    serviceUuid = it.serviceId?.let(serviceUuidById::get),
                    serviceNameSnapshot = it.serviceNameSnapshot,
                    plateNumber = it.plateNumber,
                    customerName = it.customerName,
                    customerPhone = it.customerPhone,
                    expenseCategory = it.expenseCategory?.name,
                    note = it.note,
                    createdAtEpochMs = it.createdAtEpochMs,
                )
            },
            shopProfile = profileDto,
        )
        return json.encodeToString(payload)
    }

    fun decodeAndValidate(
        rawJson: String,
        nowMs: Long = System.currentTimeMillis(),
    ): BackupPayload {
        val payload = try {
            json.decodeFromString<BackupPayload>(rawJson)
        } catch (_: Exception) {
            throw IllegalArgumentException("Format file backup tidak valid.")
        }

        if (payload.schemaVersion != BACKUP_SCHEMA_VERSION) {
            throw IllegalArgumentException(
                "Versi backup (${payload.schemaVersion}) tidak didukung. Aplikasi mendukung versi $BACKUP_SCHEMA_VERSION.",
            )
        }

        payload.shopProfile?.let { sp ->
            require(sp.shopName.isNotBlank()) { "Nama usaha di profil backup tidak boleh kosong." }
        }

        val seenServiceUuids = HashSet<String>()
        for (svc in payload.services) {
            require(svc.exportUuid.isNotBlank()) { "UUID preset tidak boleh kosong." }
            require(seenServiceUuids.add(svc.exportUuid)) { "Ditemukan duplikat UUID preset di file backup." }
            require(svc.name.isNotBlank()) { "Nama preset tidak boleh kosong." }
            require(svc.category.isNotBlank()) { "Kategori preset tidak boleh kosong." }
            require(svc.priceRupiah in 0L..MAX_TX_AMOUNT_RUPIAH) { "Harga preset tidak valid." }
        }

        val seenTxUuids = HashSet<String>()
        var incomeSum = 0L
        var expenseSum = 0L
        val maxFutureMs = nowMs + ONE_YEAR_MS
        for (tx in payload.transactions) {
            require(tx.exportUuid.isNotBlank()) { "UUID transaksi tidak boleh kosong." }
            require(seenTxUuids.add(tx.exportUuid)) { "Ditemukan duplikat UUID transaksi di file backup." }
            require(TransactionType.entries.any { it.name == tx.type }) {
                "Tipe transaksi tidak dikenal: ${tx.type}"
            }
            require(PaymentMethod.entries.any { it.name == tx.paymentMethod }) {
                "Metode bayar tidak dikenal: ${tx.paymentMethod}"
            }
            require(tx.amountRupiah in 1L..MAX_TX_AMOUNT_RUPIAH) { "Nominal transaksi tidak valid." }
            require(tx.createdAtEpochMs in 1L..maxFutureMs) { "Waktu transaksi tidak valid." }
            require(tx.serviceNameSnapshot.isNotBlank()) { "Nama item transaksi tidak boleh kosong." }
            if (tx.type == TransactionType.INCOME.name) {
                require(tx.expenseCategory == null) { "Pemasukan tidak boleh memiliki kategori pengeluaran." }
                incomeSum = try {
                    Math.addExact(incomeSum, tx.amountRupiah)
                } catch (_: ArithmeticException) {
                    throw IllegalArgumentException("Total nominal pemasukan melampaui batas.")
                }
            } else {
                if (tx.expenseCategory != null) {
                    require(ExpenseCategory.fromBackupCode(tx.expenseCategory) != null) {
                        "Kategori pengeluaran tidak dikenal: ${tx.expenseCategory}"
                    }
                }
                expenseSum = try {
                    Math.addExact(expenseSum, tx.amountRupiah)
                } catch (_: ArithmeticException) {
                    throw IllegalArgumentException("Total nominal pengeluaran melampaui batas.")
                }
            }
        }

        return payload
    }

    fun encodeCsv(
        transactions: List<TransactionEntity>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val sb = StringBuilder()
        // UTF-8 BOM so Microsoft Excel reads Indonesian characters cleanly.
        sb.append('\uFEFF')
        sb.appendLine("Waktu,Tipe,Item,Kategori Pengeluaran,Metode Bayar,Nominal,Kode/Plat,Pelanggan,No WA,Catatan")
        for (tx in transactions) {
            val row = listOf(
                Formatters.csvCell(Formatters.formatIsoDateTime(tx.createdAtEpochMs, zoneId), guardFormula = false),
                Formatters.csvCell(tx.type.label),
                Formatters.csvCell(tx.serviceNameSnapshot),
                Formatters.csvCell(tx.expenseCategory?.label.orEmpty()),
                Formatters.csvCell(tx.paymentMethod.label),
                tx.amountRupiah.toString(),
                Formatters.csvCell(tx.plateNumber.orEmpty()),
                Formatters.csvCell(tx.customerName.orEmpty()),
                Formatters.csvCell(tx.customerPhone.orEmpty()),
                Formatters.csvCell(tx.note),
            )
            sb.appendLine(row.joinToString(","))
        }
        return sb.toString()
    }
}

class BackupStorage(
    private val context: Context,
    private val database: AppDatabase,
    private val shopPrefs: ShopPrefs? = null,
) {
    private val stampFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss", Locale.US)

    suspend fun exportJson(uri: Uri): Int = withContext(Dispatchers.IO) {
        val services = database.serviceDao().getAll()
        val transactions = database.transactionDao().getAllOrdered()
        writeUtf8(uri, BackupCodec.encodeJson(services, transactions, shopProfile = shopPrefs?.profile?.value))
        transactions.size
    }

    suspend fun exportCsv(uri: Uri): Int = withContext(Dispatchers.IO) {
        val transactions = database.transactionDao().getAllOrdered()
        writeUtf8(uri, BackupCodec.encodeCsv(transactions))
        transactions.size
    }

    suspend fun prepareCloudShareIntent(format: ExportFormat): Pair<Intent, Int> = withContext(Dispatchers.IO) {
        val services = database.serviceDao().getAll()
        val transactions = database.transactionDao().getAllOrdered()
        val content = when (format) {
            ExportFormat.JSON -> BackupCodec.encodeJson(services, transactions, shopProfile = shopPrefs?.profile?.value)
            ExportFormat.CSV -> BackupCodec.encodeCsv(transactions)
        }
        val nowMs = System.currentTimeMillis()
        val exportDir = File(context.cacheDir, "exports").apply {
            if (exists()) {
                // Only prune stale exports so an in-flight share target can finish reading its URI.
                listFiles()?.filter { nowMs - it.lastModified() > ONE_HOUR_MS }?.forEach { it.delete() }
            } else {
                mkdirs()
            }
        }
        val prefix = if (format == ExportFormat.JSON) "buku-kas" else "laporan-kas"
        val stamp = LocalDateTime.now().format(stampFormatter)
        val file = File(exportDir, "$prefix-$stamp.${format.extension}")
        file.writeText(content, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Intent.createChooser(sendIntent, "Simpan ke Drive / Bagikan") to transactions.size
    }

    suspend fun inspectBackup(uri: Uri): BackupPreview = withContext(Dispatchers.IO) {
        val raw = readUtf8(uri)
        inspectJsonString(raw = raw, label = "File lokal", uri = uri)
    }

    fun inspectJsonString(
        raw: String,
        label: String,
        uri: Uri? = null,
        fromDrive: Boolean = false,
    ): BackupPreview {
        val payload = BackupCodec.decodeAndValidate(raw)
        return BackupPreview(
            uri = uri,
            rawJson = if (uri == null) raw else null,
            label = label,
            serviceCount = payload.services.size,
            transactionCount = payload.transactions.size,
            fromDrive = fromDrive,
        )
    }

    suspend fun importPreview(preview: BackupPreview, mode: RestoreMode): RestoreResult = withContext(Dispatchers.IO) {
        val raw = preview.rawJson ?: preview.uri?.let(::readUtf8)
            ?: throw IllegalStateException("Sumber backup tidak ditemukan.")
        importJsonString(raw, mode)
    }

    suspend fun importJson(uri: Uri, mode: RestoreMode): RestoreResult = withContext(Dispatchers.IO) {
        importJsonString(readUtf8(uri), mode)
    }

    suspend fun importJsonString(raw: String, mode: RestoreMode): RestoreResult = withContext(Dispatchers.IO) {
        val payload = BackupCodec.decodeAndValidate(raw)

        val result = database.withTransaction {
            val serviceDao = database.serviceDao()
            val txDao = database.transactionDao()

            if (mode == RestoreMode.REPLACE) {
                txDao.deleteAll()
                serviceDao.deleteAll()
            }

            var servicesInserted = 0
            val uuidToId = mutableMapOf<String, Long>()
            for (dto in payload.services) {
                val entity = ServiceEntity(
                    exportUuid = dto.exportUuid,
                    name = dto.name.trim().take(100),
                    category = Formatters.normalizeCategory(dto.category).take(40),
                    priceRupiah = dto.priceRupiah,
                    active = dto.active,
                    sortOrder = dto.sortOrder,
                )
                val insertedId = serviceDao.insertIgnore(entity)
                if (insertedId != -1L) {
                    servicesInserted++
                    uuidToId[dto.exportUuid] = insertedId
                } else {
                    serviceDao.getIdByUuid(dto.exportUuid)?.let { uuidToId[dto.exportUuid] = it }
                }
            }

            val txEntities = payload.transactions.map { dto ->
                val resolvedServiceId = dto.serviceUuid?.let { svcUuid ->
                    uuidToId[svcUuid] ?: serviceDao.getIdByUuid(svcUuid)
                }
                TransactionEntity(
                    exportUuid = dto.exportUuid,
                    type = TransactionType.valueOf(dto.type),
                    amountRupiah = dto.amountRupiah,
                    paymentMethod = PaymentMethod.valueOf(dto.paymentMethod),
                    serviceId = resolvedServiceId,
                    serviceNameSnapshot = dto.serviceNameSnapshot.trim().take(120),
                    plateNumber = Formatters.normalizeReference(dto.plateNumber)?.take(60),
                    customerName = dto.customerName?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
                    customerPhone = dto.customerPhone?.trim()?.take(24)?.takeIf { it.isNotEmpty() },
                    expenseCategory = dto.expenseCategory?.let(ExpenseCategory::fromBackupCode),
                    note = dto.note.trim().take(300),
                    createdAtEpochMs = dto.createdAtEpochMs,
                )
            }

            val txInserted = txDao.insertAllIgnore(txEntities).count { it != -1L }
            RestoreResult(servicesInserted = servicesInserted, transactionsInserted = txInserted)
        }

        if (mode == RestoreMode.REPLACE && payload.shopProfile != null) {
            val sp = payload.shopProfile
            shopPrefs?.update {
                it.copy(
                    shopName = sp.shopName.trim().take(80).ifEmpty { "Buku Kas" },
                    address = sp.address.trim().take(200),
                    phone = sp.phone.trim().take(30),
                    receiptFooter = sp.receiptFooter.trim().take(200),
                    paperWidthMm = if (sp.paperWidthMm >= 80) 80 else 58,
                )
            }
        }

        result
    }

    private fun writeUtf8(uri: Uri, content: String) {
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IllegalStateException("Gagal membuka lokasi penyimpanan.")
        stream.use { it.write(content.toByteArray(Charsets.UTF_8)) }
    }

    private fun readUtf8(uri: Uri): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Gagal membaca file backup.")
        return stream.use { readUtf8Bounded(it, label = "File backup") }
    }
}
