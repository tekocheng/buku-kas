package id.kas.buku.cloud

import android.app.PendingIntent
import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import id.kas.buku.BukuKasApp
import id.kas.buku.data.BackupCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class DriveTokenResult {
    data class Token(val accessToken: String) : DriveTokenResult()
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveTokenResult()
    data class Failure(val message: String) : DriveTokenResult()
}

object DriveAuth {
    private const val SCOPE_DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"

    private fun buildRequest(): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(SCOPE_DRIVE_APPDATA)))
            .build()

    suspend fun requestToken(context: Context): DriveTokenResult = withContext(Dispatchers.IO) {
        try {
            val result = Tasks.await(
                Identity.getAuthorizationClient(context).authorize(buildRequest()),
            )
            when {
                result.hasResolution() && result.pendingIntent != null ->
                    DriveTokenResult.NeedsConsent(result.pendingIntent!!)
                !result.accessToken.isNullOrBlank() ->
                    DriveTokenResult.Token(result.accessToken!!)
                else ->
                    DriveTokenResult.Failure("Token Google Drive tidak tersedia.")
            }
        } catch (e: Exception) {
            DriveTokenResult.Failure(
                "Gagal login Google Drive. Pastikan package & SHA-1 OAuth terdaftar.",
            )
        }
    }

    fun extractTokenFromIntent(context: Context, intent: android.content.Intent?): Result<String> =
        runCatching {
            val result = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(intent)
            result.accessToken?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Token Google Drive kosong.")
        }
}

object DriveSyncScheduler {
    private const val UNIQUE_ONE_TIME = "buku_kas_drive_sync_once"
    private const val UNIQUE_DAILY = "buku_kas_drive_sync_daily"

    private val networkConstraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun enqueueDebouncedSync(context: Context) {
        val request = OneTimeWorkRequestBuilder<DriveBackupWorker>()
            .setConstraints(networkConstraints)
            .setInitialDelay(30, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_ONE_TIME, ExistingWorkPolicy.KEEP, request)
    }

    fun scheduleDailySync(context: Context) {
        val request = PeriodicWorkRequestBuilder<DriveBackupWorker>(24, TimeUnit.HOURS)
            .setConstraints(networkConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(UNIQUE_DAILY, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancelAll(context: Context) {
        val wm = WorkManager.getInstance(context.applicationContext)
        wm.cancelUniqueWork(UNIQUE_ONE_TIME)
        wm.cancelUniqueWork(UNIQUE_DAILY)
    }
}

class DriveBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    private val fileStampFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss", Locale.US)

    override suspend fun doWork(): Result {
        val app = applicationContext as? BukuKasApp ?: return Result.failure()
        val prefs = app.shopPrefs
        if (!prefs.profile.value.driveSyncEnabled) return Result.success()

        val token = when (val auth = DriveAuth.requestToken(applicationContext)) {
            is DriveTokenResult.Token -> auth.accessToken
            is DriveTokenResult.NeedsConsent -> {
                prefs.update { it.copy(lastCloudError = "Perlu hubungkan ulang akun Google Drive.") }
                return Result.failure()
            }
            is DriveTokenResult.Failure -> {
                prefs.update { it.copy(lastCloudError = auth.message) }
                return Result.failure()
            }
        }

        return try {
            val services = app.database.serviceDao().getAll()
            val transactions = app.database.transactionDao().getAllOrdered()
            val json = BackupCodec.encodeJson(services, transactions)
            val fileName = "buku-kas-${LocalDateTime.now().format(fileStampFormatter)}.json"
            DriveRestClient.uploadSnapshotAndRotate(token, fileName, json)
            prefs.update {
                it.copy(
                    lastCloudSyncEpochMs = System.currentTimeMillis(),
                    lastCloudError = "",
                    cloudDirty = false,
                )
            }
            Result.success()
        } catch (e: DriveAuthException) {
            prefs.update { it.copy(lastCloudError = e.message ?: "Izin Google Drive berakhir.") }
            Result.failure()
        } catch (e: IOException) {
            prefs.update { it.copy(lastCloudError = e.message ?: "Gagal upload ke Google Drive.") }
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
