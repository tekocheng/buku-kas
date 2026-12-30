package id.kas.buku.cloud

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@Serializable
data class DriveFileEntry(
    val id: String,
    val name: String,
    val createdTime: String = "",
    val size: String = "0",
)

@Serializable
private data class DriveFileListResponse(
    val files: List<DriveFileEntry> = emptyList(),
)

@Serializable
private data class DriveUploadMetadata(
    val name: String,
    val parents: List<String>,
)

class DriveAuthException(message: String) : IOException(message)

object DriveBackupPlanner {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseFileList(rawJson: String): List<DriveFileEntry> =
        try {
            json.decodeFromString<DriveFileListResponse>(rawJson).files
        } catch (_: Exception) {
            throw IOException("Respon daftar backup Google Drive tidak valid.")
        }

    fun selectBackupsToDelete(files: List<DriveFileEntry>, keepCount: Int = 7): List<DriveFileEntry> {
        val safeKeep = keepCount.coerceAtLeast(1)
        val sortedNewestFirst = files.sortedByDescending { it.createdTime }
        return if (sortedNewestFirst.size <= safeKeep) emptyList() else sortedNewestFirst.drop(safeKeep)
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
        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.UTF_8))

        writeAscii("--$boundary\r\n")
        writeAscii("Content-Type: application/json; charset=UTF-8\r\n\r\n")
        writeAscii(meta)
        writeAscii("\r\n--$boundary\r\n")
        writeAscii("Content-Type: application/json; charset=UTF-8\r\n\r\n")
        writeAscii(contentJson)
        writeAscii("\r\n--$boundary--\r\n")
        return out.toByteArray()
    }
}

object DriveRestClient {
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_SNAPSHOTS = 7

    fun listBackups(accessToken: String): List<DriveFileEntry> {
        val fields = URLEncoder.encode("files(id,name,createdTime,size)", "UTF-8")
        val order = URLEncoder.encode("createdTime desc", "UTF-8")
        val query = URLEncoder.encode("trashed = false and name contains 'buku-kas-'", "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&pageSize=25&orderBy=$order&fields=$fields&q=$query"
        val body = execute(url, "GET", accessToken)
        return DriveBackupPlanner.parseFileList(body)
    }

    fun uploadSnapshotAndRotate(
        accessToken: String,
        fileName: String,
        jsonContent: String,
    ): Int {
        val boundary = "buku_kas_${System.currentTimeMillis()}"
        val bodyBytes = DriveBackupPlanner.buildMultipartBody(fileName, jsonContent, boundary)
        val url = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name"
        execute(
            urlStr = url,
            method = "POST",
            accessToken = accessToken,
            contentType = "multipart/related; boundary=$boundary",
            bodyBytes = bodyBytes,
        )
        val existing = runCatching { listBackups(accessToken) }.getOrDefault(emptyList())
        val stale = DriveBackupPlanner.selectBackupsToDelete(existing, MAX_SNAPSHOTS)
        for (entry in stale) {
            runCatching { deleteFile(accessToken, entry.id) }
        }
        return existing.size.coerceAtLeast(1)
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
            val text = stream?.use { it.bufferedReader(Charsets.UTF_8).readText() }.orEmpty()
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
