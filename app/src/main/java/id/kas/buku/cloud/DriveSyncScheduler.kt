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
import androidx.work.workDataOf
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import id.kas.buku.BukuKasApp
import id.kas.buku.data.BackupCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

sealed class DriveTokenResult {
    data class Token(val accessToken: String) : DriveTokenResult()
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveTokenResult()
    data class RetryableFailure(val message: String) : DriveTokenResult()
    data class Failure(val message: String) : DriveTokenResult()
}

object DriveAuth {
    private const val SCOPE_DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
    private val RETRYABLE_STATUS_CODES = setOf(
        CommonStatusCodes.NETWORK_ERROR,
        CommonStatusCodes.INTERNAL_ERROR,
        CommonStatusCodes.INTERRUPTED,
        CommonStatusCodes.TIMEOUT,
    )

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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val cause = if (e is ExecutionException) e.cause ?: e else e
            val isTransient = cause is IOException ||
                (cause is ApiException && cause.statusCode in RETRYABLE_STATUS_CODES)
            if (isTransient) {
                DriveTokenResult.RetryableFailure("Koneksi ke Google Drive terganggu. Mencoba ulang nanti.")
            } else {
                DriveTokenResult.Failure(
                    "Gagal login Google Drive. Pastikan package & SHA-1 OAuth terdaftar.",
                )
            }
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
    internal const val KEY_PERIODIC = "is_periodic"

    private val networkConstraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun enqueueDebouncedSync(context: Context, followUp: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<DriveBackupWorker>()
            .setConstraints(networkConstraints)
            .setInitialDelay(30, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        val policy = if (followUp) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_ONE_TIME, policy, request)
    }

    fun scheduleDailySync(context: Context) {
        val request = PeriodicWorkRequestBuilder<DriveBackupWorker>(24, TimeUnit.HOURS)
            .setConstraints(networkConstraints)
            .setInputData(workDataOf(KEY_PERIODIC to true))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(UNIQUE_DAILY, ExistingPeriodicWorkPolicy.UPDATE, request)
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
        val profile = prefs.profile.value
        if (!profile.driveSyncEnabled) return Result.success()

        val isPeriodic = inputData.getBoolean(DriveSyncScheduler.KEY_PERIODIC, false)
        if (isPeriodic && !profile.cloudDirty) return Result.success()

        val token = when (val auth = DriveAuth.requestToken(applicationContext)) {
            is DriveTokenResult.Token -> auth.accessToken
            is DriveTokenResult.NeedsConsent -> {
                prefs.update { it.copy(lastCloudError = "Perlu hubungkan ulang akun Google Drive.") }
                return Result.failure()
            }
            is DriveTokenResult.RetryableFailure -> {
                prefs.update { it.copy(lastCloudError = auth.message) }
                return if (runAttemptCount < 3) Result.retry() else Result.failure()
            }
            is DriveTokenResult.Failure -> {
                prefs.update { it.copy(lastCloudError = auth.message) }
                return Result.failure()
            }
        }

        return try {
            val revisionAtStart = prefs.profile.value.dataRevision
            val currentProfile = prefs.profile.value
            val services = app.database.serviceDao().getAll()
            val transactions = app.database.transactionDao().getAllOrdered()
            val json = BackupCodec.encodeJson(services, transactions, shopProfile = currentProfile)
            val fileName = "buku-kas-${LocalDateTime.now().format(fileStampFormatter)}.json"
            DriveRestClient.uploadSnapshotAndRotate(token, fileName, json)
            prefs.update {
                it.copy(
                    lastCloudSyncEpochMs = System.currentTimeMillis(),
                    lastCloudError = "",
                    cloudDirty = it.dataRevision != revisionAtStart,
                )
            }
            if (prefs.profile.value.cloudDirty) {
                DriveSyncScheduler.enqueueDebouncedSync(applicationContext, followUp = true)
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: DriveAuthException) {
            prefs.update { it.copy(lastCloudError = e.message ?: "Izin Google Drive berakhir.") }
            Result.failure()
        } catch (e: IOException) {
            prefs.update { it.copy(lastCloudError = e.message ?: "Gagal upload ke Google Drive.") }
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
