package id.kas.buku

import id.kas.buku.updater.UpdateChannel
import id.kas.buku.updater.UpdatePlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePlannerTest {
    @Test
    fun semVerComparisonHandlesStableCiAndDebugSuffixes() {
        assertTrue(UpdatePlanner.isNewerVersion("v1.0.2", "1.0.1"))
        assertFalse(UpdatePlanner.isNewerVersion("v1.0.1", "1.0.2-ci.23.abc1234"))
        assertTrue(UpdatePlanner.isNewerVersion("v1.0.2", "1.0.2-ci.23.abc1234"))
        assertTrue(UpdatePlanner.isNewerVersion("v1.0.1", "1.0.1-ci.20.abc1234"))
        assertTrue(UpdatePlanner.isNewerVersion("1.0.1-ci.21.def5678", "1.0.1-ci.20.abc1234-debug"))
        assertFalse(UpdatePlanner.isNewerVersion("v1.0.1", "1.0.1"))
        assertFalse(UpdatePlanner.isNewerVersion("v1.0.0", "1.0.1"))
        assertFalse(UpdatePlanner.isNewerVersion("1.0.2-ci.1.abc", "1.0.2"))
    }

    @Test
    fun allowlistAcceptsOnlyHttpsGitHubHosts() {
        assertTrue(UpdatePlanner.isAllowedDownloadUrl("https://api.github.com/repos/tekocheng/buku-kas/releases/latest"))
        assertTrue(UpdatePlanner.isAllowedDownloadUrl("https://github.com/tekocheng/buku-kas/releases/download/v1.0.2/BukuKas.apk"))
        assertTrue(UpdatePlanner.isAllowedDownloadUrl("https://objects.githubusercontent.com/some/path"))
        assertTrue(UpdatePlanner.isAllowedDownloadUrl("https://release-assets.githubusercontent.com/some/path"))

        assertFalse(UpdatePlanner.isAllowedDownloadUrl("http://github.com/tekocheng/buku-kas/releases/latest"))
        assertFalse(UpdatePlanner.isAllowedDownloadUrl("https://evil.com/BukuKas.apk"))
        assertFalse(UpdatePlanner.isAllowedDownloadUrl("https://github.com.evil.com/BukuKas.apk"))
        assertFalse(UpdatePlanner.isAllowedDownloadUrl("https://user:pass@github.com/tekocheng/buku-kas"))
    }

    @Test
    fun parseLatestReleaseExtractsApkDigestAndSkipsPrerelease() {
        val digestHex = "ddcf6b8c161e395ec944a24d14fecaf3355243e746d54c245873c3c06a66b1a3"
        val raw = """
            {
              "tag_name": "v1.0.2",
              "html_url": "https://github.com/tekocheng/buku-kas/releases/tag/v1.0.2",
              "body": "Perbaikan stabilitas",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "BukuKas-v1.0.2.apk",
                  "browser_download_url": "https://github.com/tekocheng/buku-kas/releases/download/v1.0.2/BukuKas-v1.0.2.apk",
                  "size": 1708610,
                  "digest": "sha256:$digestHex"
                },
                {
                  "name": "SHA256SUMS.txt",
                  "browser_download_url": "https://github.com/tekocheng/buku-kas/releases/download/v1.0.2/SHA256SUMS.txt",
                  "size": 85
                }
              ]
            }
        """.trimIndent()
        val info = UpdatePlanner.parseLatestRelease(raw, "1.0.1")
        assertNotNull(info)
        assertEquals("v1.0.2", info?.tagName)
        assertEquals("BukuKas-v1.0.2.apk", info?.apkName)
        assertEquals(digestHex, info?.expectedSha256)
        assertNull(UpdatePlanner.parseLatestRelease(raw, "1.0.2"))

        val prerelease = raw.replace("\"prerelease\": false", "\"prerelease\": true")
        assertNull(UpdatePlanner.parseLatestRelease(prerelease, "1.0.1"))

        val spaced = raw
            .replace("\"name\": \"BukuKas-v1.0.2.apk\"", "\"name\": \"Buku Kas v1.0.2.apk\"")
            .replace("download/v1.0.2/BukuKas-v1.0.2.apk", "download/v1.0.2/Buku%20Kas%20v1.0.2.apk")
        val spacedInfo = UpdatePlanner.parseLatestRelease(spaced, "1.0.1")
        assertEquals("Buku Kas v1.0.2.apk", spacedInfo?.apkName)
        assertEquals(digestHex, UpdatePlanner.parseSha256Sums("$digestHex  Buku Kas v1.0.2.apk\n", spacedInfo!!.apkName!!))
    }

    @Test
    fun parseReleaseListRespectsStableAndCiChannels() {
        val hex = "b".repeat(64)
        val raw = """
            [
              {
                "tag_name": "v1.0.2-ci.5.def5678",
                "html_url": "https://github.com/tekocheng/buku-kas/releases/tag/v1.0.2-ci.5.def5678",
                "prerelease": true,
                "assets": [
                  {"name": "BukuKas-v1.0.2-ci.5.def5678.apk", "browser_download_url": "https://github.com/tekocheng/buku-kas/releases/download/v1.0.2-ci.5.def5678/BukuKas-v1.0.2-ci.5.def5678.apk", "digest": "sha256:$hex"}
                ]
              },
              {
                "tag_name": "v1.0.2-ci.4.abc1234",
                "html_url": "https://github.com/tekocheng/buku-kas/releases/tag/v1.0.2-ci.4.abc1234",
                "prerelease": true,
                "assets": [
                  {"name": "BukuKas-v1.0.2-ci.4.abc1234.apk", "browser_download_url": "https://github.com/tekocheng/buku-kas/releases/download/v1.0.2-ci.4.abc1234/BukuKas-v1.0.2-ci.4.abc1234.apk", "digest": "sha256:$hex"}
                ]
              },
              {
                "tag_name": "v1.0.1",
                "html_url": "https://github.com/tekocheng/buku-kas/releases/tag/v1.0.1",
                "prerelease": false,
                "assets": [
                  {"name": "BukuKas-v1.0.1.apk", "browser_download_url": "https://github.com/tekocheng/buku-kas/releases/download/v1.0.1/BukuKas-v1.0.1.apk", "digest": "sha256:$hex"}
                ]
              }
            ]
        """.trimIndent()
        assertEquals("v1.0.1", UpdatePlanner.parseReleaseList(raw, "1.0.0", UpdateChannel.STABLE)?.tagName)
        assertNull(UpdatePlanner.parseReleaseList(raw, "1.0.2-ci.4.abc1234", UpdateChannel.STABLE))
        val ciUpdate = UpdatePlanner.parseReleaseList(raw, "1.0.2-ci.4.abc1234", UpdateChannel.CI)
        assertEquals("v1.0.2-ci.5.def5678", ciUpdate?.tagName)
        assertTrue(ciUpdate?.isPrerelease == true)
    }

    @Test
    fun parseSha256SumsAndSanitizeFileName() {
        val hex = "a".repeat(64)
        val sums = "$hex  BukuKas-v1.0.2.apk\n"
        assertEquals(hex, UpdatePlanner.parseSha256Sums(sums, "BukuKas-v1.0.2.apk"))
        assertNull(UpdatePlanner.parseSha256Sums(sums, "Other.apk"))
        assertEquals("buku-kas-update.apk", UpdatePlanner.sanitizeApkFileName("../evil.apk"))
        assertEquals("BukuKas_1.0.2.apk", UpdatePlanner.sanitizeApkFileName("BukuKas 1.0.2.apk"))
    }
}
