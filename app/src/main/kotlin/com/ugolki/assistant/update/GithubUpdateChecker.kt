package com.ugolki.assistant.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks the latest stable GitHub release for an `app.apk` asset.
 *
 * The request is anonymous and tiny (JSON only, a few KB); it carries no
 * identifiers. All failures are swallowed by returning null — an update
 * check must never disturb a game.
 */
class GithubUpdateChecker(
    private val repo: String,
    private val currentVersion: String,
    private val endpointOverride: String = "",
    private val timeoutMs: Int = 5000,
) {
    suspend fun fetchLatestIfNewer(): PendingUpdate? = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(endpoint()).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "BoardHack-Android")
            }
            try {
                if (connection.responseCode !in 200..299) return@withContext null
                val json = connection.inputStream.bufferedReader().use { it.readText() }
                val release = GithubReleaseParser.parse(json, latestDownloadUrl()) ?: return@withContext null
                val current = BoardHackVersions.parse(currentVersion) ?: return@withContext null
                if (!BoardHackVersions.isNewer(release.version, current)) return@withContext null
                GithubReleaseParser.toPendingUpdate(release)
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    private fun endpoint(): String =
        endpointOverride.ifBlank { "https://api.github.com/repos/$repo/releases/latest" }

    private fun latestDownloadUrl(): String =
        "https://github.com/$repo/releases/latest/download/app.apk"
}
