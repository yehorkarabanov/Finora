package com.yehor.finora.data.update

import com.yehor.finora.domain.update.AppVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject

/**
 * Reads the latest published release of the app from the GitHub API. Sends no identifying data:
 * a plain GET with a generic User-Agent (GitHub rejects requests without one). `open` is a test
 * seam only.
 */
open class GitHubReleaseClient(private val apiBase: String) {

    @Inject
    constructor() : this(DEFAULT_API_BASE)

    /** The latest release version (`1.4.0`). Throws [IOException] on any network, HTTP or payload problem. */
    open suspend fun latestVersion(): AppVersion = withContext(Dispatchers.IO) {
        val connection = URL("$apiBase/repos/${ProjectLinks.REPO}/releases/latest").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "Finora-Android")
            val status = connection.responseCode
            if (status != 200) throw IOException("HTTP $status")
            parseLatestRelease(connection.inputStream.use(::readCapped))
        } finally {
            connection.disconnect()
        }
    }

    private fun readCapped(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_BODY_BYTES) throw IOException("Response too large")
        }
        return out.toString(Charsets.UTF_8.name())
    }

    companion object {
        const val DEFAULT_API_BASE = "https://api.github.com"
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 15_000
        const val MAX_BODY_BYTES = 1024 * 1024
    }
}

/** `tag_name` of a release object, which must be a plain `vMAJOR.MINOR.PATCH` tag. */
internal fun parseLatestRelease(body: String): AppVersion {
    val root = try {
        Json.parseToJsonElement(body)
    } catch (e: Exception) {
        throw IOException("Not JSON", e)
    }
    val tag = ((root as? JsonObject)?.get("tag_name") as? JsonPrimitive)
        ?.takeIf { it.isString }
        ?.content
        ?: throw IOException("Missing tag_name")
    return AppVersion.parse(tag) ?: throw IOException("Unexpected tag $tag")
}
