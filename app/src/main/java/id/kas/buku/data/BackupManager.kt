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
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

const val BACKUP_SCHEMA_VERSION = 1

@Serializable
data class BackupPayload(
    val schemaVersion: Int,
    val exportedAtEpochMs: Long,
    val services: List<BackupServiceDto>,
    val transactions: List<BackupTransactionDto>,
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
    ): String {
        val serviceUuidById = services.associate { it.id to it.exportUuid }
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
        )
        return json.encodeToString(payload)
    }

    fun decodeAndValidate(rawJson: String): BackupPayload {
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

        val seenServiceUuids = HashSet<String>()
        for (svc in payload.services) {
            require(svc.exportUuid.isNotBlank()) { "UUID preset tidak boleh kosong." }
            require(seenServiceUuids.add(svc.exportUuid)) { "Ditemukan duplikat UUID preset di file backup." }
            require(svc.name.isNotBlank()) { "Nama preset tidak boleh kosong." }
            require(svc.category.isNotBlank()) { "Kategori preset tidak boleh kosong." }
            require(svc.priceRupiah >= 0L) { "Harga preset tidak valid." }
        }

        val seenTxUuids = HashSet<String>()
        for (tx in payload.transactions) {
            require(tx.exportUuid.isNotBlank()) { "UUID transaksi tidak boleh kosong." }
            require(seenTxUuids.add(tx.exportUuid)) { "Ditemukan duplikat UUID transaksi di file backup." }
            require(TransactionType.entries.any { it.name == tx.type }) {
                "Tipe transaksi tidak dikenal: ${tx.type}"
            }
            require(PaymentMethod.entries.any { it.name == tx.paymentMethod }) {
                "Metode bayar tidak dikenal: ${tx.paymentMethod}"
            }
            require(tx.amountRupiah > 0L) { "Nominal transaksi harus lebih dari 0." }
            require(tx.createdAtEpochMs > 0L) { "Waktu transaksi tidak valid." }
            require(tx.serviceNameSnapshot.isNotBlank()) { "Nama item transaksi tidak boleh kosong." }
            if (tx.expenseCategory != null) {
                require(ExpenseCategory.fromBackupCode(tx.expenseCategory) != null) {
                    "Kategori pengeluaran tidak dikenal: ${tx.expenseCategory}"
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
) {
    suspend fun exportJson(uri: Uri): Int = withContext(Dispatchers.IO) {
        val services = database.serviceDao().getAll()
        val transactions = database.transactionDao().getAllOrdered()
        writeUtf8(uri, BackupCodec.encodeJson(services, transactions))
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
            ExportFormat.JSON -> BackupCodec.encodeJson(services, transactions)
            ExportFormat.CSV -> BackupCodec.encodeCsv(transactions)
        }
        val exportDir = File(context.cacheDir, "exports").apply {
            if (exists()) listFiles()?.forEach { it.delete() } else mkdirs()
        }
        val prefix = if (format == ExportFormat.JSON) "buku-kas" else "laporan-kas"
        val file = File(exportDir, "$prefix-${LocalDate.now()}.${format.extension}")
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

    fun inspectJsonString(raw: String, label: String, uri: Uri? = null): BackupPreview {
        val payload = BackupCodec.decodeAndValidate(raw)
        return BackupPreview(
            uri = uri,
            rawJson = if (uri == null) raw else null,
            label = label,
            serviceCount = payload.services.size,
            transactionCount = payload.transactions.size,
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

        database.withTransaction {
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
                    name = dto.name.trim(),
                    category = Formatters.normalizeCategory(dto.category),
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
                    serviceNameSnapshot = dto.serviceNameSnapshot.trim(),
                    plateNumber = Formatters.normalizeReference(dto.plateNumber),
                    customerName = dto.customerName?.trim()?.takeIf { it.isNotEmpty() },
                    customerPhone = dto.customerPhone?.trim()?.takeIf { it.isNotEmpty() },
                    expenseCategory = dto.expenseCategory?.let(ExpenseCategory::fromBackupCode),
                    note = dto.note.trim(),
                    createdAtEpochMs = dto.createdAtEpochMs,
                )
            }

            val txInserted = txDao.insertAllIgnore(txEntities).count { it != -1L }
            RestoreResult(servicesInserted = servicesInserted, transactionsInserted = txInserted)
        }
    }

    private fun writeUtf8(uri: Uri, content: String) {
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IllegalStateException("Gagal membuka lokasi penyimpanan.")
        stream.use { it.write(content.toByteArray(Charsets.UTF_8)) }
    }

    private fun readUtf8(uri: Uri): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Gagal membaca file backup.")
        return stream.use { it.bufferedReader(Charsets.UTF_8).readText() }
    }
}
