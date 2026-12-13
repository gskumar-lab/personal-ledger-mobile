package com.gskumar.personalledger.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

sealed class UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class UpdateAvailable(
        val currentVersion: String,
        val latestVersion: String,
        val releaseNotes: String,
        val apkUrl: String?,
        val releasePageUrl: String
    ) : UpdateCheckResult()
}

object UpdateChecker {
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/gskumar-lab/personal-ledger-mobile/releases/latest"

    fun parseVersionSegments(version: String): List<Int> {
        val cleaned = version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        if (cleaned.isEmpty()) return emptyList()
        return cleaned.split('.').map { part ->
            part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    fun isNewerVersion(latestTag: String, currentVersion: String): Boolean {
        val latest = parseVersionSegments(latestTag)
        val current = parseVersionSegments(currentVersion)
        if (latest.isEmpty() || current.isEmpty()) return false
        val maxLen = maxOf(latest.size, current.size)
        for (i in 0 until maxLen) {
            val l = latest.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    fun parseLatestReleaseJson(rawJson: String, currentVersion: String): Result<UpdateCheckResult> =
        runCatching {
            val root = Json.parseToJsonElement(rawJson).jsonObject
            val tagName = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            require(tagName.isNotEmpty()) { "Release metadata missing tag_name." }

            val htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.ifEmpty { "https://github.com/gskumar-lab/personal-ledger-mobile/releases/latest" }
                ?: "https://github.com/gskumar-lab/personal-ledger-mobile/releases/latest"
            val body = root["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

            val assets = root["assets"] as? JsonArray
            val apkUrl = assets?.mapNotNull { el ->
                val obj = el.jsonObject
                val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val url = obj["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (name.endsWith(".apk", ignoreCase = true) && url.isNotEmpty()) url else null
            }?.firstOrNull()

            if (isNewerVersion(tagName, currentVersion)) {
                UpdateCheckResult.UpdateAvailable(
                    currentVersion = currentVersion,
                    latestVersion = tagName,
                    releaseNotes = body,
                    apkUrl = apkUrl,
                    releasePageUrl = htmlUrl
                )
            } else {
                UpdateCheckResult.UpToDate(currentVersion)
            }
        }

    suspend fun checkForUpdate(currentVersion: String): Result<UpdateCheckResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "personal-ledger-mobile/$currentVersion")
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        error("GitHub returned HTTP $code.")
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    parseLatestReleaseJson(body, currentVersion).getOrThrow()
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun downloadApk(
        apkUrl: String,
        targetFile: File,
        onProgress: (Int?) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            targetFile.parentFile?.mkdirs()
            val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "personal-ledger-mobile")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("Download failed with HTTP $code.")
                }
                val total = conn.contentLengthLong
                val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp")
                conn.inputStream.use { input ->
                    tmp.outputStream().use { output ->
                        val buf = ByteArray(16 * 1024)
                        var downloaded = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            if (total > 0L) {
                                onProgress(((downloaded * 100L) / total).toInt().coerceIn(0, 100))
                            } else {
                                onProgress(null)
                            }
                        }
                    }
                }
                if (targetFile.exists()) targetFile.delete()
                if (!tmp.renameTo(targetFile)) {
                    tmp.copyTo(targetFile, overwrite = true)
                    tmp.delete()
                }
                targetFile
            } finally {
                conn.disconnect()
            }
        }
    }
}
