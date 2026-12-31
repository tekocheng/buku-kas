package id.kas.buku

import android.app.Application
import androidx.room.withTransaction
import id.kas.buku.cloud.DriveSyncScheduler
import id.kas.buku.data.AppDatabase
import id.kas.buku.data.BackupStorage
import id.kas.buku.data.BusinessTemplate
import id.kas.buku.data.BusinessTemplates
import id.kas.buku.data.ShopPrefs
import id.kas.buku.updater.AppUpdater
import id.kas.buku.updater.UpdateInfo
import id.kas.buku.util.BluetoothThermalPrinter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class BukuKasApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val shopPrefs: ShopPrefs by lazy { ShopPrefs(this) }
    val backupStorage: BackupStorage by lazy { BackupStorage(this, database, shopPrefs) }

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _availableUpdate = MutableStateFlow<UpdateInfo?>(null)
    val availableUpdate: StateFlow<UpdateInfo?> = _availableUpdate.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        if (shopPrefs.profile.value.driveSyncEnabled) {
            DriveSyncScheduler.scheduleDailySync(this)
        }
    }

    fun markCloudDirty() {
        shopPrefs.update {
            it.copy(cloudDirty = true, dataRevision = it.dataRevision + 1L)
        }
        if (shopPrefs.profile.value.driveSyncEnabled) {
            DriveSyncScheduler.enqueueDebouncedSync(this)
        }
    }

    fun clearCloudDirty() {
        shopPrefs.update {
            it.copy(cloudDirty = false, lastCloudError = "")
        }
    }

    suspend fun markSetupCompletedIfExistingUser() {
        val current = shopPrefs.profile.value
        if (current.setupCompleted) return
        val hasExistingProfile = current.shopName != "Buku Kas" ||
            current.address.isNotBlank() ||
            current.phone.isNotBlank() ||
            current.lastBackupEpochMs > 0L ||
            current.driveSyncEnabled
        val hasExistingTx = if (hasExistingProfile) {
            false
        } else {
            withContext(Dispatchers.IO) { database.transactionDao().count() > 0 }
        }
        if (hasExistingProfile || hasExistingTx) {
            shopPrefs.update { it.copy(setupCompleted = true) }
        }
    }

    suspend fun completeSetup(
        shopName: String,
        address: String,
        phone: String,
        template: BusinessTemplate?,
        paperWidthMm: Int,
    ) {
        val templateChanged = template != null && template.id != BusinessTemplates.DEFAULT_UMUM.id
        if (templateChanged && template != null) {
            database.withTransaction {
                database.transactionDao().clearAllServiceIds()
                database.serviceDao().deleteAll()
                database.serviceDao().insertAllIgnore(BusinessTemplates.toEntities(template))
            }
        }
        shopPrefs.update {
            it.copy(
                shopName = shopName.take(80),
                address = address.take(200),
                phone = phone.take(30),
                paperWidthMm = if (paperWidthMm >= 80) 80 else 58,
                setupCompleted = true,
            )
        }
        if (templateChanged) {
            markCloudDirty()
        }
    }

    fun skipSetup() {
        shopPrefs.update { it.copy(setupCompleted = true) }
    }

    fun reopenSetupWizard() {
        shopPrefs.update { it.copy(setupCompleted = false) }
    }

    suspend fun checkUpdateIfDue() {
        val now = System.currentTimeMillis()
        val last = shopPrefs.profile.value.lastUpdateCheckEpochMs
        if (last > 0L && now - last < AppUpdater.CHECK_INTERVAL_MS) return
        shopPrefs.update { it.copy(lastUpdateCheckEpochMs = now) }
        val result = AppUpdater.checkForUpdate(AppUpdater.currentVersionName(this))
        result.onSuccess { info ->
            _availableUpdate.value = info
        }
    }

    fun updateAvailableCache(info: UpdateInfo?) {
        _availableUpdate.value = info
    }

    suspend fun printReceipt(
        printerAddress: String,
        receiptText: String,
        cutPaper: Boolean,
    ): Result<Unit> = appScope.async {
        BluetoothThermalPrinter.printText(
            context = this@BukuKasApp,
            printerAddress = printerAddress,
            receiptText = receiptText,
            cutPaper = cutPaper,
        )
    }.await()
}
