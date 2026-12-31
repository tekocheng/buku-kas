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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.IOException

class BukuKasApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val shopPrefs: ShopPrefs by lazy { ShopPrefs(this) }
    val backupStorage: BackupStorage by lazy { BackupStorage(this, database, shopPrefs) }

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val printMutex = Mutex()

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

    private suspend fun hasExistingUserData(): Boolean {
        val current = shopPrefs.profile.value
        val hasExistingProfile = current.shopName != "Buku Kas" ||
            current.address.isNotBlank() ||
            current.phone.isNotBlank() ||
            current.lastBackupEpochMs > 0L ||
            current.driveSyncEnabled
        if (hasExistingProfile) return true
        return withContext(Dispatchers.IO) {
            if (database.transactionDao().count() > 0) return@withContext true
            val defaultItems = BusinessTemplates.DEFAULT_UMUM.items.associate { it.name to it.priceRupiah }
            val services = database.serviceDao().getAll()
            services.size != defaultItems.size || services.any { defaultItems[it.name] != it.priceRupiah }
        }
    }

    suspend fun markSetupCompletedIfExistingUser() {
        if (shopPrefs.profile.value.setupCompleted) return
        if (hasExistingUserData()) {
            shopPrefs.update { it.copy(setupCompleted = true) }
        }
    }

    suspend fun completeSetup(
        shopName: String,
        address: String,
        phone: String,
        template: BusinessTemplate?,
        paperWidthMm: Int,
        replacePresets: Boolean,
    ) {
        if (replacePresets && template != null) {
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
        markCloudDirty()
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
        if (last > 0L && now >= last && now - last < AppUpdater.CHECK_INTERVAL_MS) return
        val result = AppUpdater.checkForUpdate(AppUpdater.currentVersionName(this))
        result.onSuccess { info ->
            shopPrefs.update { it.copy(lastUpdateCheckEpochMs = now) }
            _availableUpdate.value = info
        }.onFailure { err ->
            // Back off only on rate limits so offline launches retry on next app open.
            if (err.message?.contains("Batas cek GitHub", ignoreCase = true) == true) {
                shopPrefs.update { it.copy(lastUpdateCheckEpochMs = now) }
            }
        }
    }

    fun updateAvailableCache(info: UpdateInfo?) {
        _availableUpdate.value = info
    }

    suspend fun printReceipt(
        printerAddress: String,
        receiptText: String,
        cutPaper: Boolean,
    ): Result<Unit> {
        if (!printMutex.tryLock()) {
            return Result.failure(IOException("Sedang mencetak nota lain. Tunggu sebentar."))
        }
        return try {
            appScope.async {
                BluetoothThermalPrinter.printText(
                    context = this@BukuKasApp,
                    printerAddress = printerAddress,
                    receiptText = receiptText,
                    cutPaper = cutPaper,
                )
            }.await()
        } finally {
            printMutex.unlock()
        }
    }
}
