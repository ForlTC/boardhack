package com.ugolki.assistant.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun parsesVersions() {
        assertEquals(SemanticVersion(1, 0, 0), BoardHackVersions.parse("v1.0"))
        assertEquals(SemanticVersion(1, 2, 3), BoardHackVersions.parse("1.2.3"))
        assertEquals(SemanticVersion(2, 0, 0), BoardHackVersions.parse("v2"))
        assertNull(BoardHackVersions.parse("release-x"))
        assertNull(BoardHackVersions.parse(null))
    }

    @Test
    fun comparesVersions() {
        val current = SemanticVersion(1, 0, 0)
        assertTrue(BoardHackVersions.isNewer(SemanticVersion(1, 0, 1), current))
        assertTrue(BoardHackVersions.isNewer(SemanticVersion(1, 1, 0), current))
        assertTrue(BoardHackVersions.isNewer(SemanticVersion(2, 0, 0), current))
        assertFalse(BoardHackVersions.isNewer(current, current))
        assertFalse(BoardHackVersions.isNewer(SemanticVersion(0, 9, 9), current))
    }

    @Test
    fun parsesLatestReleaseApkAsset() {
        val release = GithubReleaseParser.parse(FIXTURE, FALLBACK_URL)

        assertNotNull(release)
        assertEquals("v1.1.0", release!!.tagName)
        assertEquals(SemanticVersion(1, 1, 0), release.version)
        assertEquals("https://example.invalid/app.apk", release.apkUrl)
        assertEquals(70031526L, release.apkSizeBytes)
        assertEquals("e5cc3249ebf55785b7f0b5e5728565bcf9708e6a404c1f662420ebc62b243a25", release.apkSha256)

        val pending = GithubReleaseParser.toPendingUpdate(release)
        assertEquals("1.1.0", pending.versionName)
        assertEquals(release.apkUrl, pending.downloadUrl)
    }

    @Test
    fun rejectsPrereleaseAndMissingApk() {
        assertNull(GithubReleaseParser.parse(FIXTURE.replace("\"prerelease\": false", "\"prerelease\": true"), FALLBACK_URL))
        assertNull(GithubReleaseParser.parse(FIXTURE.replace("\"app.apk\"", "\"other.apk\""), FALLBACK_URL))
    }

    private companion object {
        const val FALLBACK_URL = "https://github.com/YOUR_GITHUB_NAME/boardhack-site/releases/latest/download/app.apk"
        val FIXTURE = """
            {
              "tag_name": "v1.1.0",
              "name": "BoardHack 1.1.0",
              "prerelease": false,
              "published_at": "2026-12-09T12:54:00Z",
              "html_url": "https://github.com/YOUR_GITHUB_NAME/boardhack-site/releases/tag/v1.1.0",
              "assets": [
                {
                  "id": 1,
                  "name": "checksums.txt",
                  "size": 128,
                  "browser_download_url": "https://example.invalid/checksums.txt"
                },
                {
                  "id": 2,
                  "url": "https://api.github.com/repos/x/y/assets/2",
                  "name": "app.apk",
                  "label": "",
                  "uploader": {"login": "octocat", "id": 99},
                  "size": 70031526,
                  "digest": "sha256:e5cc3249ebf55785b7f0b5e5728565bcf9708e6a404c1f662420ebc62b243a25",
                  "browser_download_url": "https://example.invalid/app.apk"
                }
              ]
            }
        """.trimIndent()
    }
}
