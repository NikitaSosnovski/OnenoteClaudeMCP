package io.github.nikitasosnovski.onenote

import io.github.nikitasosnovski.onenote.documents.*
import io.github.nikitasosnovski.onenote.graph.GraphClient
import io.github.nikitasosnovski.onenote.onenote.PagePublisher
import io.github.nikitasosnovski.onenote.operations.OperationStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.*

class PublisherTest {
    @TempDir lateinit var directory: Path

    @Test fun `both mode uploads once and identical retries return original page`() = runBlocking {
        var requests = 0
        HttpClient(MockEngine { request ->
            requests++
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/v1.0/me/onenote/sections/section-1/pages", request.url.encodedPath)
            val body = request.body.toByteArray().toString(Charsets.ISO_8859_1)
            assertContains(body, "<object")
            assertContains(body, "data-render-src")
            respond("""{"id":"page-1","title":"Guide","links":{"oneNoteWebUrl":{"href":"https://example.com/note"}}}""", HttpStatusCode.Created)
        }).use { http ->
            OperationStore(directory.resolve("operations.db")).use { store ->
                val publisher = PagePublisher(GraphClient(http) { "test" }, DocumentService(), store)
                val first = publisher.create("section-1", "Guide", "# Notes", "request-123", PdfMode.BOTH)
                val second = publisher.create("section-1", "Guide", "# Notes", "request-123", PdfMode.BOTH)
                assertEquals(first, second)
                assertEquals("not_verified", first.getValue("verification_status").jsonPrimitive.content)
            }
        }
        assertEquals(1, requests)
    }

    @Test fun `lost create response blocks replay without another POST`() = runBlocking {
        var requests = 0
        HttpClient(MockEngine { requests++; throw java.io.IOException("Connection closed") }).use { http ->
            OperationStore(directory.resolve("operations.db")).use { store ->
                val publisher = PagePublisher(GraphClient(http) { "test" }, DocumentService(), store)
                assertFailsWith<java.io.IOException> { publisher.create("section", "Guide", "Notes", "request-123", null) }
                assertFailsWith<IllegalStateException> { publisher.create("section", "Guide", "Notes", "request-123", null) }
            }
        }
        assertEquals(1, requests)
    }
}
