package id.kas.buku.data

import android.content.Context
import id.kas.buku.updater.UpdateChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ShopProfile(
    val shopName: String = "Buku Kas",
    val address: String = "",
    val phone: String = "",
    val receiptFooter: String = "Terima kasih atas transaksi Anda.",
    val printerAddress: String = "",
    val printerName: String = "",
    val paperWidthMm: Int = 58,
    val autoCutPaper: Boolean = false,
    val lastBackupEpochMs: Long = 0L,
    val driveSyncEnabled: Boolean = false,
    val lastCloudSyncEpochMs: Long = 0L,
    val lastCloudError: String = "",
    val cloudDirty: Boolean = false,
    val dataRevision: Long = 0L,
    val setupCompleted: Boolean = false,
    val lastUpdateCheckEpochMs: Long = 0L,
    val updateCiChannel: Boolean = false,
) {
    val lineWidthChars: Int get() = if (paperWidthMm >= 80) 48 else 32
    val updateChannel: UpdateChannel get() = if (updateCiChannel) UpdateChannel.CI else UpdateChannel.STABLE

    fun isBackupOverdue(nowMs: Long = System.currentTimeMillis()): Boolean {
        val newest = maxOf(lastBackupEpochMs, lastCloudSyncEpochMs)
        if (newest <= 0L) return true
        val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
        return (nowMs - newest) > sevenDaysMs
    }
}

class ShopPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("shop_prefs", Context.MODE_PRIVATE)
    private val _profile = MutableStateFlow(read())
    val profile: StateFlow<ShopProfile> = _profile.asStateFlow()

    @Synchronized
    fun update(transform: (ShopProfile) -> ShopProfile) {
        val next = transform(_profile.value)
        prefs.edit()
            .putString(KEY_NAME, next.shopName.trim().ifEmpty { "Buku Kas" })
            .putString(KEY_ADDRESS, next.address.trim())
            .putString(KEY_PHONE, next.phone.trim())
            .putString(KEY_FOOTER, next.receiptFooter.trim())
            .putString(KEY_PRINTER_ADDR, next.printerAddress)
            .putString(KEY_PRINTER_NAME, next.printerName)
            .putInt(KEY_PAPER_WIDTH, if (next.paperWidthMm >= 80) 80 else 58)
            .putBoolean(KEY_AUTO_CUT, next.autoCutPaper)
            .putLong(KEY_LAST_BACKUP, next.lastBackupEpochMs.coerceAtLeast(0L))
            .putBoolean(KEY_DRIVE_ENABLED, next.driveSyncEnabled)
            .putLong(KEY_LAST_CLOUD_SYNC, next.lastCloudSyncEpochMs.coerceAtLeast(0L))
            .putString(KEY_LAST_CLOUD_ERROR, next.lastCloudError.trim())
            .putBoolean(KEY_CLOUD_DIRTY, next.cloudDirty)
            .putLong(KEY_DATA_REVISION, next.dataRevision.coerceAtLeast(0L))
            .putBoolean(KEY_SETUP_COMPLETED, next.setupCompleted)
            .putLong(KEY_LAST_UPDATE_CHECK, next.lastUpdateCheckEpochMs.coerceAtLeast(0L))
            .putBoolean(KEY_UPDATE_CI_CHANNEL, next.updateCiChannel)
            .apply()
        _profile.value = read()
    }

    private fun read(): ShopProfile = ShopProfile(
        shopName = prefs.getString(KEY_NAME, "Buku Kas").orEmpty().ifBlank { "Buku Kas" },
        address = prefs.getString(KEY_ADDRESS, "").orEmpty(),
        phone = prefs.getString(KEY_PHONE, "").orEmpty(),
        receiptFooter = prefs.getString(KEY_FOOTER, "Terima kasih atas transaksi Anda.").orEmpty(),
        printerAddress = prefs.getString(KEY_PRINTER_ADDR, "").orEmpty(),
        printerName = prefs.getString(KEY_PRINTER_NAME, "").orEmpty(),
        paperWidthMm = if (prefs.getInt(KEY_PAPER_WIDTH, 58) >= 80) 80 else 58,
        autoCutPaper = prefs.getBoolean(KEY_AUTO_CUT, false),
        lastBackupEpochMs = prefs.getLong(KEY_LAST_BACKUP, 0L),
        driveSyncEnabled = prefs.getBoolean(KEY_DRIVE_ENABLED, false),
        lastCloudSyncEpochMs = prefs.getLong(KEY_LAST_CLOUD_SYNC, 0L),
        lastCloudError = prefs.getString(KEY_LAST_CLOUD_ERROR, "").orEmpty(),
        cloudDirty = prefs.getBoolean(KEY_CLOUD_DIRTY, false),
        dataRevision = prefs.getLong(KEY_DATA_REVISION, 0L),
        setupCompleted = prefs.getBoolean(KEY_SETUP_COMPLETED, false),
        lastUpdateCheckEpochMs = prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L),
        updateCiChannel = prefs.getBoolean(KEY_UPDATE_CI_CHANNEL, false),
    )

    private companion object {
        const val KEY_NAME = "shop_name"
        const val KEY_ADDRESS = "shop_address"
        const val KEY_PHONE = "shop_phone"
        const val KEY_FOOTER = "receipt_footer"
        const val KEY_PRINTER_ADDR = "printer_address"
        const val KEY_PRINTER_NAME = "printer_name"
        const val KEY_PAPER_WIDTH = "paper_width_mm"
        const val KEY_AUTO_CUT = "auto_cut_paper"
        const val KEY_LAST_BACKUP = "last_backup_epoch_ms"
        const val KEY_DRIVE_ENABLED = "drive_sync_enabled"
        const val KEY_LAST_CLOUD_SYNC = "last_cloud_sync_epoch_ms"
        const val KEY_LAST_CLOUD_ERROR = "last_cloud_error"
        const val KEY_CLOUD_DIRTY = "cloud_dirty"
        const val KEY_DATA_REVISION = "data_revision"
        const val KEY_SETUP_COMPLETED = "setup_completed"
        const val KEY_LAST_UPDATE_CHECK = "last_update_check_epoch_ms"
        const val KEY_UPDATE_CI_CHANNEL = "update_ci_channel"
    }
}
