package id.kas.buku.ui.viewmodels

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import id.kas.buku.data.AppDatabase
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsStatus(
    val busy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
)

class SettingsViewModel(
    private val database: AppDatabase,
    private val shopPrefs: ShopPrefs,
    private val backupStorage: BackupStorage,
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

    fun saveShopProfile(name: String, address: String, phone: String, footer: String) {
        shopPrefs.update {
            it.copy(shopName = name, address = address, phone = phone, receiptFooter = footer)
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
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return "Nama preset wajib diisi."
        val normalizedCategory = Formatters.normalizeCategory(categoryRaw)
        val price = Formatters.parseRupiahDigits(priceRaw) ?: return "Harga tidak valid."
        if (price < 0L) return "Harga tidak boleh negatif."

        viewModelScope.launch {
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
            _status.value = SettingsStatus(message = "Preset disimpan.")
        }
        return null
    }

    fun toggleServiceActive(service: ServiceEntity) {
        viewModelScope.launch {
            serviceDao.setActive(service.id, !service.active)
        }
    }

    fun deleteService(service: ServiceEntity) {
        viewModelScope.launch {
            database.withTransaction {
                // Keep historical transaction names intact via serviceNameSnapshot.
                txDao.clearServiceId(service.id)
                serviceDao.deleteById(service.id)
            }
            _status.value = SettingsStatus(message = "Preset \"${service.name}\" dihapus. Riwayat lama tetap aman.")
        }
    }

    fun applyTemplate(template: BusinessTemplate, replaceAll: Boolean) {
        runIoTask {
            database.withTransaction {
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

    fun shareBackupToCloud(context: Context, format: ExportFormat) {
        runIoTask {
            val (chooser, count) = backupStorage.prepareCloudShareIntent(format)
            try {
                context.startActivity(chooser)
                "Pilih Google Drive / aplikasi cloud ($count transaksi). Konfirmasi upload di aplikasi tujuan."
            } catch (_: ActivityNotFoundException) {
                throw IllegalStateException("Tidak ada aplikasi tujuan untuk menerima file backup.")
            }
        }
    }

    fun inspectBackup(uri: Uri) {
        _status.value = SettingsStatus(busy = true)
        viewModelScope.launch {
            try {
                _pendingBackup.value = backupStorage.inspectBackup(uri)
                _status.value = SettingsStatus()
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

    fun importJson(uri: Uri, mode: RestoreMode) {
        runIoTask {
            val res = backupStorage.importJson(uri, mode)
            "Restore selesai: +${res.servicesInserted} preset, +${res.transactionsInserted} transaksi."
        }
    }

    fun showMessage(message: String, isError: Boolean = false) {
        _status.value = SettingsStatus(message = message, isError = isError)
    }

    fun clearMessage() {
        _status.value = SettingsStatus()
    }

    private fun runIoTask(block: suspend () -> String) {
        _status.value = SettingsStatus(busy = true)
        viewModelScope.launch {
            try {
                _status.value = SettingsStatus(message = block())
            } catch (e: Exception) {
                _status.value = SettingsStatus(
                    message = e.message ?: "Terjadi kesalahan saat memproses file.",
                    isError = true,
                )
            }
        }
    }
}
