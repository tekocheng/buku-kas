package id.kas.buku

import id.kas.buku.cloud.DriveBackupPlanner
import id.kas.buku.cloud.DriveFileEntry
import id.kas.buku.data.ShopProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.ZoneId
import java.time.ZoneOffset

class DriveSyncHelperTest {
    @Test
    fun parseFileListHandlesValidResponse() {
        val raw = """
            {
              "nextPageToken": "tok-2",
              "files": [
                {"id": "f1", "name": "buku-kas-2026-12-30-120000.json", "createdTime": "2026-12-30T04:00:00Z", "size": "1234"}
              ]
            }
        """.trimIndent()
        val page = DriveBackupPlanner.parseFileListPage(raw)
        assertEquals("tok-2", page.nextPageToken)
        assertEquals(1, page.files.size)
        assertEquals("f1", page.files.single().id)
        assertEquals("1234", page.files.single().size)
    }

    @Test(expected = IOException::class)
    fun parseFileListRejectsMalformedJson() {
        DriveBackupPlanner.parseFileListPage("{not valid")
    }

    @Test
    fun selectBackupsToDeleteKeepsNewestSeven() {
        val files = (1..10).map { i ->
            val day = i.toString().padStart(2, '0')
            DriveFileEntry(id = "id-$day", name = "buku-kas-2026-12-$day.json", createdTime = "2026-12-${day}T00:00:00Z")
        }
        val toDelete = DriveBackupPlanner.selectBackupsToDelete(files, keepCount = 7, zoneId = ZoneOffset.UTC)
        assertEquals(listOf("id-03", "id-02", "id-01"), toDelete.map { it.id })
        assertTrue(DriveBackupPlanner.selectBackupsToDelete(files.take(7), keepCount = 7, zoneId = ZoneOffset.UTC).isEmpty())
    }

    @Test
    fun selectBackupsToDeleteDeduplicatesSameDayEditsWithoutEvictingOlderDays() {
        val olderDays = (1..6).map { i ->
            val day = i.toString().padStart(2, '0')
            DriveFileEntry(id = "day-$day", name = "buku-kas-2026-12-$day.json", createdTime = "2026-12-${day}T23:00:00Z")
        }
        val sameDayEdits = (1..7).map { h ->
            val hh = h.toString().padStart(2, '0')
            DriveFileEntry(id = "today-$hh", name = "buku-kas-2026-12-07-$hh.json", createdTime = "2026-12-07T$hh:00:00Z")
        }
        val toDelete = DriveBackupPlanner.selectBackupsToDelete(olderDays + sameDayEdits, keepCount = 7, zoneId = ZoneOffset.UTC)
        assertEquals(
            listOf("today-06", "today-05", "today-04", "today-03", "today-02", "today-01"),
            toDelete.map { it.id },
        )
    }

    @Test
    fun selectBackupsToDeleteBucketsByLocalTimeZone() {
        val wib = ZoneId.of("Asia/Jakarta")
        val files = listOf(
            // 2026-12-06 23:00 UTC is 2026-12-07 06:00 WIB (same local day as 08:00 WIB).
            DriveFileEntry(id = "wib-06", name = "buku-kas-06.json", createdTime = "2026-12-06T23:00:00Z"),
            DriveFileEntry(id = "wib-08", name = "buku-kas-08.json", createdTime = "2026-12-07T01:00:00Z"),
            DriveFileEntry(id = "wib-prev", name = "buku-kas-prev.json", createdTime = "2026-12-06T15:00:00Z"),
        )
        val toDelete = DriveBackupPlanner.selectBackupsToDelete(files, keepCount = 2, zoneId = wib)
        assertEquals(listOf("wib-06"), toDelete.map { it.id })
    }

    @Test
    fun selectBackupsToDeleteHandlesBlankCreatedTimeIndividually() {
        val files = listOf(
            DriveFileEntry(id = "a", name = "buku-kas-a.json", createdTime = ""),
            DriveFileEntry(id = "b", name = "buku-kas-b.json", createdTime = ""),
        )
        assertTrue(DriveBackupPlanner.selectBackupsToDelete(files, keepCount = 7).isEmpty())
    }

    @Test
    fun buildMultipartBodyContainsAppDataFolderAndJson() {
        val bytes = DriveBackupPlanner.buildMultipartBody(
            fileName = "buku-kas-test.json",
            contentJson = """{"schemaVersion":1}""",
            boundary = "bnd123",
        )
        val text = bytes.toString(Charsets.UTF_8)
        assertTrue(text.contains("--bnd123"))
        assertTrue(text.contains("\"appDataFolder\""))
        assertTrue(text.contains("buku-kas-test.json"))
        assertTrue(text.contains("""{"schemaVersion":1}"""))
        assertTrue(text.contains("--bnd123--"))
    }

    @Test
    fun backupOverdueUsesNewestLocalOrCloudSync() {
        val now = 1_800_000_000_000L
        assertFalse(ShopProfile(lastBackupEpochMs = 0L, lastCloudSyncEpochMs = now - 3_600_000L).isBackupOverdue(now))
        assertTrue(ShopProfile(lastBackupEpochMs = 0L, lastCloudSyncEpochMs = now - 8L * 86_400_000L).isBackupOverdue(now))
    }
}
