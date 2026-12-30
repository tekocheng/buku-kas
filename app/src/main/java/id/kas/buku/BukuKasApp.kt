package id.kas.buku

import android.app.Application
import id.kas.buku.cloud.DriveSyncScheduler
import id.kas.buku.data.AppDatabase
import id.kas.buku.data.BackupStorage
import id.kas.buku.data.ShopPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BukuKasApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val shopPrefs: ShopPrefs by lazy { ShopPrefs(this) }
    val backupStorage: BackupStorage by lazy { BackupStorage(this, database) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            database.seedDefaultServicesIfEmpty()
        }
        if (shopPrefs.profile.value.driveSyncEnabled) {
            DriveSyncScheduler.scheduleDailySync(this)
        }
    }

    fun markCloudDirty() {
        val current = shopPrefs.profile.value
        if (!current.cloudDirty) {
            shopPrefs.update { it.copy(cloudDirty = true) }
        }
        if (current.driveSyncEnabled) {
            DriveSyncScheduler.enqueueDebouncedSync(this)
        }
    }
}
