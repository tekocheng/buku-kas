package id.kas.buku.ui.viewmodels

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import id.kas.buku.cloud.DriveFileEntry
import id.kas.buku.cloud.DriveRestClient
import id.kas.buku.data.AppDatabase
import id.kas.buku.data.BackupCodec
import id.kas.buku.data.BackupPreview
import id.kas.buku.data.BackupStorage
import id.kas.buku.data.BusinessTemplate
import id.kas.buku.data.BusinessTemplates
import id.kas.buku.data.ExportFormat
import id.kas.buku.data.RestoreMode
import id.kas.buku.data.ServiceEntity
import id.kas.buku.data.ShopPrefs
import id.kas.buku.data.ShopProfile
import id.kas.buku.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SettingsStatus(
    val busy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
)

class SettingsViewModel(
    private val database: AppDatabase,
    private val shopPrefs: ShopPrefs,
    private val backupStorage: BackupStorage,
    private val onDataChanged: () -> Unit = {},
    private val onClearCloudDirty: () -> Unit = {},
    private val onScheduleDriveSync: () -> Unit = {},
    private val onCancelDriveSync: () -> Unit = {},
) : ViewModel() {
    private val serviceDao = database.serviceDao()
    private val txDao = database.transactionDao()

    val profile: StateFlow<ShopProfile> = shopPrefs.profile
    val allServices: StateFlow<List<ServiceEntity>> = serviceDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _status = MutableStateFlow(SettingsStatus())
    val status: StateFlow<SettingsStatus> = _status.asStateFlow()

    private val _pendingBackup = MutableStateFlow<BackupPreview?>(null)
    val pendingBackup: StateFlow<BackupPreview?> = _pendingBackup.asStateFlow()

    private val _driveBackups = MutableStateFlow<List<DriveFileEntry>?>(null)
    val driveBackups: StateFlow<List<DriveFileEntry>?> = _driveBackups.asStateFlow()

    private val _pendingShareIntent = MutableStateFlow<Intent?>(null)
    val pendingShareIntent: StateFlow<Intent?> = _pendingShareIntent.asStateFlow()

    private val stampFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss", Locale.US)

    fun saveShopProfile(name: String, address: String, phone: String, footer: String) {
        shopPrefs.update {
            it.copy(
                shopName = name.take(80),
                address = address.take(200),
                phone = phone.take(30),
                receiptFooter = footer.take(200),
            )
        }
        _status.value = SettingsStatus(message = "Profil usaha disimpan.")
    }

    fun savePrinter(name: String, address: String, paperWidthMm: Int) {
        shopPrefs.update {
            it.copy(printerName = name, printerAddress = address, paperWidthMm = paperWidthMm)
        }
        _status.value = SettingsStatus(message = "Pengaturan printer disimpan.")
    }

    fun setPaperWidth(widthMm: Int) {
        shopPrefs.update { it.copy(paperWidthMm = widthMm) }
    }

    fun setAutoCutPaper(enabled: Boolean) {
        shopPrefs.update { it.copy(autoCutPaper = enabled) }
    }

    fun clearPrinter() {
        shopPrefs.update { it.copy(printerName = "", printerAddress = "") }
        _status.value = SettingsStatus(message = "Printer dilepas.")
    }

    fun saveService(
        existing: ServiceEntity?,
        name: String,
        categoryRaw: String,
        priceRaw: String,
    ): String? {
        if (_status.value.busy) return "Sedang memproses operasi lain."
        val trimmedName = name.trim().take(100)
        if (trimmedName.isEmpty()) return "Nama preset wajib diisi."
        val normalizedCategory = Formatters.normalizeCategory(categoryRaw).take(40)
        val price = Formatters.parseRupiahDigits(priceRaw) ?: return "Harga tidak valid."
        if (price < 0L) return "Harga tidak boleh negatif."

        runIoTask {
            if (existing == null) {
                serviceDao.insert(
                    ServiceEntity(
                        name = trimmedName,
                        category = normalizedCategory,
                        priceRupiah = price,
                        active = true,
                        sortOrder = 99,
                    ),
                )
            } else {
                serviceDao.update(
                    existing.copy(
                        name = trimmedName,
                        category = normalizedCategory,
                        priceRupiah = price,
                    ),
                )
            }
            onDataChanged()
            "Preset disimpan."
        }
        return null
    }

    fun toggleServiceActive(service: ServiceEntity) {
        viewModelScope.launch {
            try {
                serviceDao.setActive(service.id, !service.active)
                onDataChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _status.value = SettingsStatus(message = e.message ?: "Gagal mengubah status preset.", isError = true)
            }
        }
    }

    fun deleteService(service: ServiceEntity) {
        runIoTask {
            database.withTransaction {
                // Keep historical transaction names intact via serviceNameSnapshot.
                txDao.clearServiceId(service.id)
                serviceDao.deleteById(service.id)
            }
            onDataChanged()
            "Preset \"${service.name}\" dihapus. Riwayat lama tetap aman."
        }
    }

    fun applyTemplate(template: BusinessTemplate, replaceAll: Boolean) {
        runIoTask {
            val msg = database.withTransaction {
                if (replaceAll) {
                    txDao.clearAllServiceIds()
                    serviceDao.deleteAll()
                    val entities = BusinessTemplates.toEntities(template)
                    serviceDao.insertAllIgnore(entities)
                    "Template ${template.label} diterapkan (${entities.size} preset)."
                } else {
                    val existingNames = serviceDao.getAll()
                        .map { it.name.trim().lowercase() }
                        .toHashSet()
                    val toInsert = BusinessTemplates.toEntities(template)
                        .filter { existingNames.add(it.name.trim().lowercase()) }
                    if (toInsert.isNotEmpty()) {
                        serviceDao.insertAllIgnore(toInsert)
                    }
                    "Ditambahkan ${toInsert.size} preset baru dari template ${template.label}."
                }
            }
            onDataChanged()
            msg
        }
    }

    fun exportJson(uri: Uri) {
        runIoTask {
            val count = backupStorage.exportJson(uri)
            shopPrefs.update { it.copy(lastBackupEpochMs = System.currentTimeMillis()) }
            "Backup JSON selesai ($count transaksi)."
        }
    }

    fun exportCsv(uri: Uri) {
        runIoTask {
            val count = backupStorage.exportCsv(uri)
            "Ekspor CSV selesai ($count transaksi)."
        }
    }

    fun shareBackupToCloud(format: ExportFormat) {
        runIoTask {
            val (chooser, count) = backupStorage.prepareCloudShareIntent(format)
            _pendingShareIntent.value = chooser
            "Pilih Google Drive / aplikasi cloud ($count transaksi). Konfirmasi upload di aplikasi tujuan."
        }
    }

    fun consumeShareIntent() {
        _pendingShareIntent.value = null
    }

    fun inspectBackup(uri: Uri) {
        if (_status.value.busy) return
        _status.value = SettingsStatus(busy = true)
        viewModelScope.launch {
            try {
                _pendingBackup.value = backupStorage.inspectBackup(uri)
                _status.value = SettingsStatus()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _status.value = SettingsStatus(
                    message = e.message ?: "Format file backup tidak valid.",
                    isError = true,
                )
            }
        }
    }

    fun dismissPendingBackup() {
        _pendingBackup.value = null
    }

    fun importPreview(preview: BackupPreview, mode: RestoreMode) {
        runIoTask {
            val res = backupStorage.importPreview(preview, mode)
            if (preview.fromDrive && mode == RestoreMode.REPLACE) {
                // Restoring a Drive snapshot directly should not re-upload it over newer snapshots.
                onClearCloudDirty()
            } else {
                onDataChanged()
            }
            "Restore selesai: +${res.servicesInserted} preset, +${res.transactionsInserted} transaksi."
        }
    }

    fun syncNowToDrive(accessToken: String) {
        runIoTask {
            val startProfile = shopPrefs.profile.value
            val revisionAtStart = startProfile.dataRevision
            val kept = withContext(Dispatchers.IO) {
                val services = serviceDao.getAll()
                val transactions = txDao.getAllOrdered()
                val json = BackupCodec.encodeJson(services, transactions, shopProfile = startProfile)
                val fileName = "buku-kas-${LocalDateTime.now().format(stampFormatter)}.json"
                DriveRestClient.uploadSnapshotAndRotate(accessToken, fileName, json)
            }
            shopPrefs.update {
                it.copy(
                    driveSyncEnabled = true,
                    lastCloudSyncEpochMs = System.currentTimeMillis(),
                    lastCloudError = "",
                    cloudDirty = it.dataRevision != revisionAtStart,
                )
            }
            onScheduleDriveSync()
            "Sync Google Drive selesai ($kept snapshot harian tersimpan)."
        }
    }

    fun disableDriveSync() {
        onCancelDriveSync()
        shopPrefs.update { it.copy(driveSyncEnabled = false, lastCloudError = "") }
        _status.value = SettingsStatus(message = "Sync otomatis Google Drive dimatikan.")
    }

    fun loadDriveBackups(accessToken: String) {
        if (_status.value.busy) return
        _status.value = SettingsStatus(busy = true)
        viewModelScope.launch {
            try {
                val files = withContext(Dispatchers.IO) { DriveRestClient.listBackups(accessToken) }
                _driveBackups.value = files
                _status.value = SettingsStatus()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _status.value = SettingsStatus(
                    message = e.message ?: "Gagal membaca daftar backup Drive.",
                    isError = true,
                )
            }
        }
    }

    fun dismissDriveBackups() {
        _driveBackups.value = null
    }

    fun downloadDriveBackupForRestore(accessToken: String, entry: DriveFileEntry) {
        if (_status.value.busy) return
        _driveBackups.value = null
        _status.value = SettingsStatus(busy = true)
        viewModelScope.launch {
            try {
                val preview = withContext(Dispatchers.IO) {
                    val raw = DriveRestClient.downloadBackup(accessToken, entry.id)
                    backupStorage.inspectJsonString(raw, label = "Drive: ${entry.name}", fromDrive = true)
                }
                _pendingBackup.value = preview
                _status.value = SettingsStatus()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _status.value = SettingsStatus(
                    message = e.message ?: "Gagal mengunduh backup dari Google Drive.",
                    isError = true,
                )
            }
        }
    }

    fun showMessage(message: String, isError: Boolean = false) {
        _status.value = SettingsStatus(message = message, isError = isError)
    }

    fun clearMessage() {
        _status.value = SettingsStatus()
    }

    private fun runIoTask(block: suspend () -> String) {
        if (_status.value.busy) return
        _status.value = SettingsStatus(busy = true)
        viewModelScope.launch {
            try {
                _status.value = SettingsStatus(message = block())
            } catch (e: CancellationException) {
                _status.value = SettingsStatus()
                throw e
            } catch (e: Exception) {
                _status.value = SettingsStatus(
                    message = e.message ?: "Terjadi kesalahan saat memproses file.",
                    isError = true,
                )
            }
        }
    }
}
