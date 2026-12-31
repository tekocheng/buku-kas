package id.kas.buku.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import id.kas.buku.data.readUtf8Bounded
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

@Serializable
data class GitHubAssetDto(
    val name: String,
    val browser_download_url: String,
    val size: Long = 0L,
    val digest: String? = null,
)

@Serializable
data class GitHubReleaseDto(
    val tag_name: String,
    val name: String = "",
    val html_url: String = "",
    val body: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList(),
)

data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val isPrerelease: Boolean = false,
    val ciBuild: Int = 0,
) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int {
        val base = compareValuesBy(this, other, SemVer::major, SemVer::minor, SemVer::patch)
        if (base != 0) return base
        if (this.isPrerelease != other.isPrerelease) {
            return if (this.isPrerelease) -1 else 1
        }
        return this.ciBuild.compareTo(other.ciBuild)
    }
}

enum class UpdateChannel(val label: String) {
    STABLE("Stabil"),
    CI("CI"),
}

data class UpdateInfo(
    val tagName: String,
    val versionName: String,
    val releaseUrl: String,
    val notes: String,
    val apkName: String?,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long,
    val expectedSha256: String?,
    val sha256SumsUrl: String?,
    val isPrerelease: Boolean = false,
)

sealed class InstallResult {
    data object Launched : InstallResult()
    data class NeedsInstallPermission(val settingsIntent: Intent) : InstallResult()
    data class Failed(val message: String) : InstallResult()
}

object UpdatePlanner {
    private val json = Json { ignoreUnknownKeys = true }
    private val semVerRegex = Regex("""^v?(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.-]+))?$""")
    private val ciSuffixRegex = Regex("""^ci\.(\d+)(?:\.[0-9a-fA-F]+)?$""")
    private val sha256HexRegex = Regex("""^[0-9a-fA-F]{64}$""")
    private val safeFileRegex = Regex("""[^A-Za-z0-9._-]""")

    fun parseSemVer(raw: String): SemVer? {
        val cleaned = raw.trim().removeSuffix("-debug")
        val match = semVerRegex.matchEntire(cleaned) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: return null
        val patch = match.groupValues[3].toIntOrNull() ?: return null
        val pre = match.groupValues[4]
        if (pre.isEmpty()) return SemVer(major, minor, patch)
        val ciMatch = ciSuffixRegex.matchEntire(pre)
        val ciBuild = ciMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return SemVer(major, minor, patch, isPrerelease = true, ciBuild = ciBuild)
    }

    fun isNewerVersion(candidate: String, current: String): Boolean {
        val cand = parseSemVer(candidate) ?: return false
        val curr = parseSemVer(current) ?: return false
        return cand > curr
    }

    fun isAllowedDownloadUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.userInfo != null) return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        return host == "github.com" ||
            host == "api.github.com" ||
            host.endsWith(".githubusercontent.com")
    }

    fun parseSha256Digest(raw: String?): String? {
        val cleaned = raw?.trim()?.removePrefix("sha256:")?.removePrefix("SHA256:") ?: return null
        return cleaned.takeIf { sha256HexRegex.matches(it) }?.lowercase(Locale.ROOT)
    }

    fun parseSha256Sums(sumsText: String, targetFileName: String): String? {
        val targetBase = targetFileName.substringAfterLast('/').substringAfterLast('\\')
        for (line in sumsText.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val parts = trimmed.split(Regex("\\s+"), limit = 2)
            if (parts.size != 2) continue
            val digest = parseSha256Digest(parts[0]) ?: continue
            val name = parts[1].trim().removePrefix("*").substringAfterLast('/')
            if (name == targetBase) return digest
        }
        return null
    }

    fun sanitizeApkFileName(rawName: String): String {
        if (rawName.contains("..") || rawName.contains('/') || rawName.contains('\\')) {
            return "buku-kas-update.apk"
        }
        val cleaned = rawName.replace(safeFileRegex, "_").trim('_', '.')
        val withExt = if (cleaned.lowercase(Locale.ROOT).endsWith(".apk")) cleaned else "$cleaned.apk"
        return withExt.takeIf { it.length > 4 } ?: "buku-kas-update.apk"
    }

    fun parseLatestRelease(rawJson: String, currentVersion: String): UpdateInfo? {
        val release = try {
            json.decodeFromString<GitHubReleaseDto>(rawJson)
        } catch (_: Exception) {
            throw IOException("Respon pembaruan GitHub tidak valid.")
        }
        return toUpdateInfo(release, currentVersion, allowPrerelease = false)
    }

    fun parseReleaseList(
        rawJson: String,
        currentVersion: String,
        channel: UpdateChannel,
    ): UpdateInfo? {
        val releases = try {
            json.decodeFromString<List<GitHubReleaseDto>>(rawJson)
        } catch (_: Exception) {
            throw IOException("Respon pembaruan GitHub tidak valid.")
        }
        val allowPrerelease = channel == UpdateChannel.CI
        return releases
            .mapNotNull { toUpdateInfo(it, currentVersion, allowPrerelease = allowPrerelease) }
            .maxByOrNull { parseSemVer(it.tagName) ?: SemVer(0, 0, 0) }
    }

    private fun toUpdateInfo(
        release: GitHubReleaseDto,
        currentVersion: String,
        allowPrerelease: Boolean,
    ): UpdateInfo? {
        if (release.draft) return null
        val parsedVer = parseSemVer(release.tag_name) ?: return null
        val isPre = release.prerelease || parsedVer.isPrerelease
        if (!allowPrerelease && isPre) return null
        if (!isNewerVersion(release.tag_name, currentVersion)) return null

        val releaseUrl = release.html_url.takeIf(::isAllowedDownloadUrl) ?: AppUpdater.RELEASES_PAGE_URL
        val apkAsset = release.assets
            .filter { it.name.lowercase(Locale.ROOT).endsWith(".apk") && isAllowedDownloadUrl(it.browser_download_url) }
            .sortedBy { if (it.name.contains("debug", ignoreCase = true)) 1 else 0 }
            .firstOrNull()
        val sumsAsset = release.assets
            .firstOrNull { it.name.equals("SHA256SUMS.txt", ignoreCase = true) && isAllowedDownloadUrl(it.browser_download_url) }

        return UpdateInfo(
            tagName = release.tag_name,
            versionName = release.tag_name.removePrefix("v"),
            releaseUrl = releaseUrl,
            notes = release.body.trim().take(1_200),
            apkName = apkAsset?.name,
            apkDownloadUrl = apkAsset?.browser_download_url,
            apkSizeBytes = apkAsset?.size ?: 0L,
            expectedSha256 = parseSha256Digest(apkAsset?.digest),
            sha256SumsUrl = sumsAsset?.browser_download_url,
            isPrerelease = isPre,
        )
    }
}

object AppUpdater {
    const val RELEASES_API_URL = "https://api.github.com/repos/tekocheng/buku-kas/releases/latest"
    const val RELEASES_LIST_API_URL = "https://api.github.com/repos/tekocheng/buku-kas/releases?per_page=20"
    const val RELEASES_PAGE_URL = "https://github.com/tekocheng/buku-kas/releases/latest"
    const val CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
    private const val MAX_API_BYTES = 1 * 1024 * 1024
    private const val MAX_APK_BYTES = 50L * 1024L * 1024L
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_REDIRECTS = 5
    private const val FALLBACK_VERSION_NAME = "1.0.2"

    @Suppress("DEPRECATION")
    fun currentVersionName(context: Context): String =
        runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName.orEmpty().ifBlank { FALLBACK_VERSION_NAME }
        }.getOrDefault(FALLBACK_VERSION_NAME)

    suspend fun checkForUpdate(
        currentVersion: String,
        channel: UpdateChannel = UpdateChannel.STABLE,
    ): Result<UpdateInfo?> = withContext(Dispatchers.IO) {
        try {
            // Use /releases/latest for Stable so >20 CI prereleases never hide the latest stable release.
            val endpoint = if (channel == UpdateChannel.STABLE) RELEASES_API_URL else RELEASES_LIST_API_URL
            val body = openAllowedHttpsConnection(endpoint, accept = "application/vnd.github+json").let { conn ->
                try {
                    when (val code = conn.responseCode) {
                        in 200..299 -> conn.inputStream.use {
                            readUtf8Bounded(it, maxBytes = MAX_API_BYTES, label = "Respon GitHub")
                        }
                        404 -> return@withContext Result.success(null)
                        403 -> throw IOException("Batas cek GitHub tercapai. Coba lagi nanti.")
                        else -> throw IOException("Gagal cek pembaruan (HTTP $code).")
                    }
                } finally {
                    conn.disconnect()
                }
            }

            val parsed = if (channel == UpdateChannel.STABLE) {
                UpdatePlanner.parseLatestRelease(body, currentVersion)
            } else {
                UpdatePlanner.parseReleaseList(body, currentVersion, channel)
            } ?: return@withContext Result.success(null)
            if (parsed.expectedSha256 == null && parsed.apkName != null && parsed.sha256SumsUrl != null) {
                val resolvedHash = fetchSha256FromSums(parsed.sha256SumsUrl, parsed.apkName)
                Result.success(parsed.copy(expectedSha256 = resolvedHash))
            } else {
                Result.success(parsed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IOException(e.message ?: "Gagal memeriksa pembaruan."))
        }
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        info: UpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): Result<File> = withContext(Dispatchers.IO) {
        val url = info.apkDownloadUrl
            ?: return@withContext Result.failure(IOException("Rilis ini belum menyediakan file APK."))
        val expectedHash = info.expectedSha256
            ?: return@withContext Result.failure(IOException("Checksum SHA-256 tidak tersedia. Unduh manual dari halaman rilis."))
        if (!UpdatePlanner.isAllowedDownloadUrl(url)) {
            return@withContext Result.failure(SecurityException("URL unduhan tidak diizinkan."))
        }

        val updatesDir = File(context.cacheDir, "updates").apply {
            if (exists()) listFiles()?.forEach { it.delete() } else mkdirs()
        }
        val safeName = UpdatePlanner.sanitizeApkFileName(info.apkName ?: "buku-kas-${info.versionName}.apk")
        val targetFile = File(updatesDir, safeName)

        try {
            val conn = openAllowedHttpsConnection(url, accept = "application/vnd.android.package-archive")
            val digest = MessageDigest.getInstance("SHA-256")
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IOException("Gagal mengunduh APK (HTTP $code).")
                }
                val declaredLength = conn.contentLengthLong.takeIf { it > 0L } ?: info.apkSizeBytes
                if (declaredLength > MAX_APK_BYTES) {
                    throw IOException("Ukuran APK melebihi batas 50 MB.")
                }

                var downloaded = 0L
                var lastReported = 0L
                val buf = ByteArray(16 * 1024)
                conn.inputStream.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            downloaded += read
                            if (downloaded > MAX_APK_BYTES) {
                                throw IOException("Ukuran APK melebihi batas 50 MB.")
                            }
                            digest.update(buf, 0, read)
                            output.write(buf, 0, read)
                            if (downloaded - lastReported >= 64 * 1024) {
                                lastReported = downloaded
                                onProgress(downloaded, declaredLength)
                            }
                        }
                    }
                }
                onProgress(downloaded, declaredLength)
            } finally {
                conn.disconnect()
            }

            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                targetFile.delete()
                return@withContext Result.failure(SecurityException("Checksum SHA-256 APK tidak cocok. File dibatalkan."))
            }
            Result.success(targetFile)
        } catch (e: CancellationException) {
            targetFile.delete()
            throw e
        } catch (e: Exception) {
            targetFile.delete()
            Result.failure(IOException(e.message ?: "Gagal mengunduh pembaruan."))
        }
    }

    fun installApk(context: Context, apkFile: File): InstallResult {
        if (!apkFile.isFile) return InstallResult.Failed("File APK tidak ditemukan. Unduh ulang pembaruan.")
        if (!context.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return InstallResult.NeedsInstallPermission(intent)
        }
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            InstallResult.Launched
        } catch (e: Exception) {
            InstallResult.Failed(e.message ?: "Gagal membuka pemasang APK.")
        }
    }

    private fun fetchSha256FromSums(sumsUrl: String, targetFileName: String): String? = runCatching {
        val conn = openAllowedHttpsConnection(sumsUrl, accept = "text/plain")
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            val text = conn.inputStream.use { readUtf8Bounded(it, maxBytes = 64 * 1024, label = "SHA256SUMS") }
            UpdatePlanner.parseSha256Sums(text, targetFileName)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun openAllowedHttpsConnection(startUrl: String, accept: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS + 1) {
            if (!UpdatePlanner.isAllowedDownloadUrl(currentUrl)) {
                throw SecurityException("URL pembaruan tidak diizinkan.")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "BukuKas-Android")
            }
            val code = try {
                conn.responseCode
            } catch (e: Exception) {
                conn.disconnect()
                throw e
            }
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location").orEmpty()
                conn.disconnect()
                if (location.isBlank()) throw IOException("Redirect pembaruan kosong.")
                currentUrl = URI(currentUrl).resolve(location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Terlalu banyak redirect saat memeriksa pembaruan.")
    }
}
