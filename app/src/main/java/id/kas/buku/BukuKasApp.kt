package id.kas.buku

import android.app.Application
import id.kas.buku.cloud.DriveSyncScheduler
import id.kas.buku.data.AppDatabase
import id.kas.buku.data.BackupStorage
import id.kas.buku.data.ShopPrefs
import id.kas.buku.util.BluetoothThermalPrinter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

class BukuKasApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val shopPrefs: ShopPrefs by lazy { ShopPrefs(this) }
    val backupStorage: BackupStorage by lazy { BackupStorage(this, database, shopPrefs) }

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
