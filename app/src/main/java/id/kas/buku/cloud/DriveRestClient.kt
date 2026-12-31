package id.kas.buku.cloud

import id.kas.buku.data.readUtf8Bounded
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

@Serializable
data class DriveFileEntry(
    val id: String,
    val name: String,
    val createdTime: String = "",
    val size: String = "0",
)

@Serializable
data class DriveFileListPage(
    val files: List<DriveFileEntry> = emptyList(),
    val nextPageToken: String? = null,
)

@Serializable
private data class DriveUploadMetadata(
    val name: String,
    val parents: List<String>,
)

class DriveAuthException(message: String) : IOException(message)

object DriveBackupPlanner {
    private val json = Json { ignoreUnknownKeys = true }
    private val isoDatePrefix = Regex("\\d{4}-\\d{2}-\\d{2}")

    fun parseFileListPage(rawJson: String): DriveFileListPage =
        try {
            json.decodeFromString<DriveFileListPage>(rawJson)
        } catch (_: Exception) {
            throw IOException("Respon daftar backup Google Drive tidak valid.")
        }

    // Keep the newest snapshot per local calendar day (up to keepCount distinct days) so rapid edits don't evict prior days.
    fun selectBackupsToDelete(
        files: List<DriveFileEntry>,
        keepCount: Int = 7,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<DriveFileEntry> {
        val safeKeep = keepCount.coerceAtLeast(1)
        val sortedNewestFirst = files.sortedByDescending { it.createdTime }
        val keptDays = HashSet<String>()
        val toDelete = mutableListOf<DriveFileEntry>()
        for (entry in sortedNewestFirst) {
            val dayKey = runCatching {
                Instant.parse(entry.createdTime).atZone(zoneId).toLocalDate().toString()
            }.getOrElse {
                entry.createdTime.take(10).takeIf { isoDatePrefix.matches(it) } ?: entry.id
            }
            if (dayKey !in keptDays && keptDays.size < safeKeep) {
                keptDays.add(dayKey)
            } else {
                toDelete.add(entry)
            }
        }
        return toDelete
    }

    fun buildMultipartBody(
        fileName: String,
        contentJson: String,
        boundary: String,
    ): ByteArray {
        val meta = json.encodeToString(
            DriveUploadMetadata(name = fileName, parents = listOf("appDataFolder")),
        )
        val out = ByteArrayOutputStream()
        fun writeUtf8(s: String) = out.write(s.toByteArray(Charsets.UTF_8))

        writeUtf8("--$boundary\r\n")
        writeUtf8("Content-Type: application/json; charset=UTF-8\r\n\r\n")
        writeUtf8(meta)
        writeUtf8("\r\n--$boundary\r\n")
        writeUtf8("Content-Type: application/json; charset=UTF-8\r\n\r\n")
        writeUtf8(contentJson)
        writeUtf8("\r\n--$boundary--\r\n")
        return out.toByteArray()
    }
}

object DriveRestClient {
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_SNAPSHOTS = 7
    private const val MAX_LIST_PAGES = 10

    fun listBackups(accessToken: String): List<DriveFileEntry> {
        val fields = URLEncoder.encode("nextPageToken,files(id,name,createdTime,size)", "UTF-8")
        val order = URLEncoder.encode("createdTime desc", "UTF-8")
        val query = URLEncoder.encode("trashed = false and name contains 'buku-kas-'", "UTF-8")
        val allFiles = mutableListOf<DriveFileEntry>()
        var pageToken: String? = null
        var pages = 0
        while (pages < MAX_LIST_PAGES) {
            val tokenParam = pageToken?.let { "&pageToken=${URLEncoder.encode(it, "UTF-8")}" }.orEmpty()
            val url = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&pageSize=25&orderBy=$order&fields=$fields&q=$query$tokenParam"
            val page = DriveBackupPlanner.parseFileListPage(execute(url, "GET", accessToken))
            allFiles.addAll(page.files)
            pageToken = page.nextPageToken?.takeIf { it.isNotBlank() } ?: break
            pages++
        }
        return allFiles
    }

    fun uploadSnapshotAndRotate(
        accessToken: String,
        fileName: String,
        jsonContent: String,
    ): Int? {
        val boundary = "buku_kas_${UUID.randomUUID().toString().replace("-", "")}"
        val bodyBytes = DriveBackupPlanner.buildMultipartBody(fileName, jsonContent, boundary)
        val url = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name"
        execute(
            urlStr = url,
            method = "POST",
            accessToken = accessToken,
            contentType = "multipart/related; boundary=$boundary",
            bodyBytes = bodyBytes,
        )
        val existing = runCatching { listBackups(accessToken) }.getOrNull() ?: return null
        val stale = DriveBackupPlanner.selectBackupsToDelete(existing, MAX_SNAPSHOTS)
        var deletedCount = 0
        for (entry in stale) {
            if (runCatching { deleteFile(accessToken, entry.id) }.isSuccess) {
                deletedCount++
            }
        }
        return (existing.size - deletedCount).coerceAtLeast(1)
    }

    fun downloadBackup(accessToken: String, fileId: String): String {
        val safeId = URLEncoder.encode(fileId, "UTF-8")
        return execute("https://www.googleapis.com/drive/v3/files/$safeId?alt=media", "GET", accessToken)
    }

    private fun deleteFile(accessToken: String, fileId: String) {
        val safeId = URLEncoder.encode(fileId, "UTF-8")
        execute("https://www.googleapis.com/drive/v3/files/$safeId", "DELETE", accessToken)
    }

    private fun execute(
        urlStr: String,
        method: String,
        accessToken: String,
        contentType: String? = null,
        bodyBytes: ByteArray? = null,
    ): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
            if (bodyBytes != null) {
                doOutput = true
                contentType?.let { setRequestProperty("Content-Type", it) }
                setFixedLengthStreamingMode(bodyBytes.size)
            }
        }
        return try {
            if (bodyBytes != null) {
                conn.outputStream.use { it.write(bodyBytes) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { readUtf8Bounded(it, label = "Respon Google Drive") }.orEmpty()
            when {
                code in 200..299 -> text
                code == 401 || code == 403 -> throw DriveAuthException("Izin Google Drive ditolak ($code). Hubungkan ulang akun.")
                else -> throw IOException("Google Drive error ($code). Coba lagi nanti.")
            }
        } finally {
            conn.disconnect()
        }
    }
}
