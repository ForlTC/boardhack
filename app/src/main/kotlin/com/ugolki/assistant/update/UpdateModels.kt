package com.ugolki.assistant.update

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
        if (Regex(""""prerelease"\s*:\s*true""").containsMatchIn(json)) return null

        val tagName = stringField(json, "tag_name")?.takeIf { it.isNotBlank() } ?: return null
        val version = BoardHackVersions.parse(tagName) ?: return null
        val apk = assetObjects(json).firstOrNull { stringField(it, "name") == "app.apk" } ?: return null

        val size = Regex(""""size"\s*:\s*(\d+)""").find(apk)?.groupValues?.getOrNull(1)?.toLongOrNull()
        val digest = Regex(""""digest"\s*:\s*"sha256:([0-9a-fA-F]+)\"""").find(apk)?.groupValues?.getOrNull(1)
        val apkUrl = stringField(apk, "browser_download_url")?.takeIf { it.isNotBlank() } ?: fallbackApkUrl

        return GithubRelease(
            tagName = tagName,
            version = version,
            name = stringField(json, "name"),
            publishedAt = stringField(json, "published_at"),
            htmlUrl = stringField(json, "html_url"),
            apkUrl = apkUrl,
            apkSizeBytes = size,
            apkSha256 = digest,
        )
    }

    fun toPendingUpdate(release: GithubRelease): PendingUpdate = PendingUpdate(
        tagName = release.tagName,
        versionName = release.version.toString(),
        downloadUrl = release.apkUrl,
        releaseUrl = release.htmlUrl,
        apkSha256 = release.apkSha256,
        apkSizeBytes = release.apkSizeBytes,
    )

    private fun stringField(json: String, field: String): String? {
        val match = Regex(""""${Regex.escape(field)}"\s*:\s*"((?:\\.|[^"\\])*)"""").find(json) ?: return null
        return unescape(match.groupValues[1])
    }

    private fun assetObjects(json: String): List<String> {
        val assetsIndex = json.indexOf("\"assets\"")
        if (assetsIndex < 0) return emptyList()
        val arrayStart = json.indexOf('[', assetsIndex)
        if (arrayStart < 0) return emptyList()

        val objects = mutableListOf<String>()
        var index = arrayStart + 1
        while (index < json.length) {
            when (json[index]) {
                ']' -> return objects
                '{' -> {
                    val end = matchingBrace(json, index)
                    if (end < 0) return objects
                    objects += json.substring(index, end + 1)
                    index = end + 1
                }
                else -> index++
            }
        }
        return objects
    }

    private fun matchingBrace(json: String, start: Int): Int {
        var depth = 0
        var inString = false
        var escaped = false
        for (index in start until json.length) {
            val ch = json[index]
            if (inString) {
                when {
                    escaped -> escaped = false
                    ch == '\\' -> escaped = true
                    ch == '"' -> inString = false
                }
                continue
            }
            when (ch) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return index
                }
            }
        }
        return -1
    }

    private fun unescape(value: String): String {
        val result = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val ch = value[index]
            if (ch != '\\' || index + 1 >= value.length) {
                result.append(ch)
                index++
                continue
            }
            when (val next = value[index + 1]) {
                'n' -> result.append('\n')
                'r' -> result.append('\r')
                't' -> result.append('\t')
                'b' -> result.append('\b')
                'f' -> result.append('\u000C')
                'u' -> {
                    val hex = value.substring(index + 2, minOf(value.length, index + 6))
                    val code = hex.toIntOrNull(16)
                    if (code != null) {
                        result.append(code.toChar())
                        index += 4
                    }
                }
                else -> result.append(next)
            }
            index += 2
        }
        return result.toString()
    }
}
