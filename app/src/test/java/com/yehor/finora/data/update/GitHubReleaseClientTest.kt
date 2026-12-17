package com.yehor.finora.data.update

import com.sun.net.httpserver.HttpServer
import com.yehor.finora.domain.update.AppVersion
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

class GitHubReleaseClientTest {

    private lateinit var server: HttpServer
    private val requests = CopyOnWriteArrayList<Pair<String, String?>>()
    private var response: Pair<Int, String> = 404 to ""

    private val client get() = GitHubReleaseClient("http://localhost:${server.address.port}")

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("localhost", 0), 0)
        server.createContext("/") { ex ->
            requests += ex.requestURI.toString() to ex.requestHeaders.getFirst("User-Agent")
            val (status, body) = response
            val bytes = body.toByteArray()
            ex.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) ex.responseBody.use { it.write(bytes) }
            ex.close()
        }
        server.start()
    }

    @After
    fun tearDown() = server.stop(0)

    @Test
    fun `reads tag_name of the latest release`() = runBlocking {
        response = 200 to """{"tag_name":"v1.4.0","name":"1.4.0","html_url":"https://evil.example","assets":[]}"""
        assertEquals(AppVersion(1, 4, 0), client.latestVersion())
        assertEquals("/repos/yehorkarabanov/Finora/releases/latest" to "Finora-Android", requests.single())
    }

    @Test
    fun `http errors and bad payloads throw IOException`() = runBlocking {
        listOf(
            404 to "",
            403 to """{"message":"API rate limit exceeded"}""",
            200 to "not json",
            200 to "[]",
            200 to """{"tag_name":null}""",
            200 to """{"tag_name":"nightly"}""",
        ).forEach { r ->
            response = r
            val error = runCatching { client.latestVersion() }.exceptionOrNull()
            assertTrue("$r -> $error", error is IOException)
        }
    }
}
