package com.ugolki.assistant.update

import org.json.JSONObject

/** Semantic version subset used for BoardHack release tags (`v1.2.3`). */
data class SemanticVersion(
    val major: Int,
    val minor: Int = 0,
    val patch: Int = 0,
) : Comparable<SemanticVersion> {
    override fun compareTo(other: SemanticVersion): Int =
        compareValuesBy(this, other, SemanticVersion::major, SemanticVersion::minor, SemanticVersion::patch)

    override fun toString(): String = "$major.$minor.$patch"
}

object BoardHackVersions {
    private val pattern = Regex("""^v?(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:[-+].*)?$""")

    fun parse(raw: String?): SemanticVersion? {
        val match = pattern.matchEntire(raw?.trim().orEmpty()) ?: return null
        val (major, minor, patch) = match.destructured
        return SemanticVersion(
            major = major.toIntOrNull() ?: return null,
            minor = minor.toIntOrNull() ?: 0,
            patch = patch.toIntOrNull() ?: 0,
        )
    }

    fun isNewer(candidate: SemanticVersion, current: SemanticVersion): Boolean =
        candidate > current
}

/** Parsed stable GitHub release with the exact APK asset used by the site. */
data class GithubRelease(
    val tagName: String,
    val version: SemanticVersion,
    val name: String?,
    val publishedAt: String?,
    val htmlUrl: String?,
    val apkUrl: String,
    val apkSizeBytes: Long?,
    val apkSha256: String?,
)

/** What the UI/notification needs to offer an update. */
data class PendingUpdate(
    val tagName: String,
    val versionName: String,
    val downloadUrl: String,
    val releaseUrl: String?,
    val apkSha256: String?,
    val apkSizeBytes: Long?,
)

object GithubReleaseParser {
    /**
     * Parses the payload of `GET /repos/{owner}/{repo}/releases/latest`.
     * That endpoint already excludes drafts/prereleases; the explicit
     * prerelease guard keeps accidental fixtures from being offered.
     */
    fun parse(json: String, fallbackApkUrl: String): GithubRelease? {
        return try {
        val root = JSONObject(json)
        if (root.optBoolean("prerelease", false)) {
            null
        } else {
            val tagName = root.optString("tag_name").takeIf { it.isNotBlank() } ?: return null
            val version = BoardHackVersions.parse(tagName) ?: return null
            val assets = root.optJSONArray("assets") ?: return null

            var apk: JSONObject? = null
            for (index in 0 until assets.length()) {
                val candidate = assets.optJSONObject(index) ?: continue
                if (candidate.optString("name") == "app.apk") {
                    apk = candidate
                    break
                }
            }
            val asset = apk ?: return null

            val size = asset.optLong("size", -1L).takeIf { it >= 0 }
            val digest = asset.optString("digest")
                .removePrefix("sha256:")
                .takeIf { value -> value.isNotBlank() && value.all { ch -> ch.isDigit() || ch in 'a'..'f' || ch in 'A'..'F' } }
            val apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() } ?: fallbackApkUrl

            GithubRelease(
                tagName = tagName,
                version = version,
                name = root.optString("name").takeIf { it.isNotBlank() },
                publishedAt = root.optString("published_at").takeIf { it.isNotBlank() },
                htmlUrl = root.optString("html_url").takeIf { it.isNotBlank() },
                apkUrl = apkUrl,
                apkSizeBytes = size,
                apkSha256 = digest,
            )
        }
        } catch (_: Exception) {
            null
        }
    }

    fun toPendingUpdate(release: GithubRelease): PendingUpdate = PendingUpdate(
        tagName = release.tagName,
        versionName = release.version.toString(),
        downloadUrl = release.apkUrl,
        releaseUrl = release.htmlUrl,
        apkSha256 = release.apkSha256,
        apkSizeBytes = release.apkSizeBytes,
    )
}
