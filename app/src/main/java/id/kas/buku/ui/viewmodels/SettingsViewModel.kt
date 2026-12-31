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
import id.kas.buku.updater.UpdateInfo
import id.kas.buku.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class SettingsStatus(
    val busy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
)

data class UpdateUiState(
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val info: UpdateInfo? = null,
    val downloadedApk: File? = null,
    val upToDate: Boolean = false,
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
    private val onEnqueueFollowUpSync: () -> Unit = {},
    private val onCancelDriveSync: () -> Unit = {},
    val currentVersion: String = "1.0.1",
    private val onCheckUpdate: suspend () -> Result<UpdateInfo?> = { Result.success(null) },
    private val onDownloadUpdate: suspend (UpdateInfo, (Long, Long) -> Unit) -> Result<File> =
        { _, _ -> Result.failure(IllegalStateException("Updater belum tersedia.")) },
    private val onUpdateFound: (UpdateInfo?) -> Unit = {},
    private val onReopenSetupWizard: () -> Unit = {},
    availableUpdateFlow: StateFlow<UpdateInfo?>? = null,
) : ViewModel() {
    private val serviceDao = database.serviceDao()
    private val txDao = database.transactionDao()

    val profile: StateFlow<ShopProfile> = shopPrefs.profile
    val allServices: StateFlow<List<ServiceEntity>> = serviceDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _status = MutableStateFlow(SettingsStatus())
    val status: StateFlow<SettingsStatus> = _status.asStateFlow()

    private val _updateState = MutableStateFlow(UpdateUiState())
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private val _pendingInstallApk = MutableStateFlow<File?>(null)
    val pendingInstallApk: StateFlow<File?> = _pendingInstallApk.asStateFlow()

    private val _pendingBackup = MutableStateFlow<BackupPreview?>(null)
    val pendingBackup: StateFlow<BackupPreview?> = _pendingBackup.asStateFlow()

    private val _driveBackups = MutableStateFlow<List<DriveFileEntry>?>(null)
    val driveBackups: StateFlow<List<DriveFileEntry>?> = _driveBackups.asStateFlow()

    private val _pendingShareIntent = MutableStateFlow<Intent?>(null)
    val pendingShareIntent: StateFlow<Intent?> = _pendingShareIntent.asStateFlow()

    init {
        availableUpdateFlow?.let { flow ->
            viewModelScope.launch {
                flow.collect { info ->
                    if (info != null && _updateState.value.info == null && !_updateState.value.checking) {
                        _updateState.update { it.copy(info = info, upToDate = false) }
                    }
                }
            }
        }
    }

    fun checkForUpdate() {
        val current = _updateState.value
        if (current.checking || current.downloading) return
        _updateState.update {
            it.copy(checking = true, upToDate = false, message = null, isError = false)
        }
        viewModelScope.launch {
            try {
                onCheckUpdate()
                    .onSuccess { info ->
                        shopPrefs.update { it.copy(lastUpdateCheckEpochMs = System.currentTimeMillis()) }
                        onUpdateFound(info)
                        _updateState.update {
                            it.copy(
                                checking = false,
                                info = info,
                                downloadedApk = if (info?.tagName == it.info?.tagName) it.downloadedApk else null,
                                upToDate = info == null,
                                message = if (info == null) "Aplikasi sudah versi terbaru (v$currentVersion)." else null,
                                isError = false,
                            )
                        }
                    }
                    .onFailure { err ->
                        _updateState.update {
                            it.copy(
                                checking = false,
                                message = err.message ?: "Gagal memeriksa pembaruan.",
                                isError = true,
                            )
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun downloadOrInstallUpdate() {
        val current = _updateState.value
        if (current.downloading || current.checking) return
        val existingApk = current.downloadedApk
        if (existingApk != null && existingApk.isFile) {
            _pendingInstallApk.value = existingApk
            return
        }
        val info = current.info ?: return
        _updateState.update {
            it.copy(
                downloading = true,
                downloadedBytes = 0L,
                totalBytes = info.apkSizeBytes,
                message = "Mengunduh pembaruan...",
                isError = false,
            )
        }
        viewModelScope.launch {
            try {
                onDownloadUpdate(info) { downloaded, total ->
                    _updateState.update {
                        it.copy(downloadedBytes = downloaded, totalBytes = total)
                    }
                }.onSuccess { apkFile ->
                    _updateState.update {
                        it.copy(
                            downloading = false,
                            downloadedApk = apkFile,
                            message = "APK terverifikasi SHA-256. Membuka pemasang...",
                            isError = false,
                        )
                    }
                    _pendingInstallApk.value = apkFile
                }.onFailure { err ->
                    _updateState.update {
                        it.copy(
                            downloading = false,
                            message = err.message ?: "Gagal mengunduh pembaruan.",
                            isError = true,
                        )
                    }
                }
            } catch (e: CancellationException) {
                _updateState.update { it.copy(downloading = false, message = null) }
                throw e
            }
        }
    }

    fun consumePendingInstallApk() {
        _pendingInstallApk.value = null
    }

    fun showUpdateMessage(message: String, isError: Boolean = false) {
        _updateState.update { it.copy(message = message, isError = isError) }
    }

    fun reopenSetupWizard() {
        onReopenSetupWizard()
    }

    fun saveShopProfile(name: String, address: String, phone: String, footer: String) {
        shopPrefs.update {
            it.copy(
                shopName = name.take(80),
                address = address.take(200),
                phone = phone.take(30),
                receiptFooter = footer.take(200),
            )
        }
        onDataChanged()
        _status.value = SettingsStatus(message = "Profil usaha disimpan.")
    }

    fun savePrinter(name: String, address: String, paperWidthMm: Int) {
        val widthChanged = shopPrefs.profile.value.paperWidthMm != if (paperWidthMm >= 80) 80 else 58
        shopPrefs.update {
            it.copy(printerName = name, printerAddress = address, paperWidthMm = paperWidthMm)
        }
        if (widthChanged) {
            onDataChanged()
        }
        _status.value = SettingsStatus(message = "Pengaturan printer disimpan.")
    }

    fun setPaperWidth(widthMm: Int) {
        val normalized = if (widthMm >= 80) 80 else 58
        if (shopPrefs.profile.value.paperWidthMm == normalized) return
        shopPrefs.update { it.copy(paperWidthMm = normalized) }
        onDataChanged()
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
        if (_status.value.busy) return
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
                val fileName = "buku-kas-${Formatters.formatFileStamp()}.json"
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
            if (!startProfile.driveSyncEnabled) {
                onScheduleDriveSync()
            }
            if (shopPrefs.profile.value.cloudDirty) {
                onEnqueueFollowUpSync()
            }
            if (kept != null) {
                "Sync Google Drive selesai ($kept snapshot harian tersimpan)."
            } else {
                "Sync Google Drive selesai."
            }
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
