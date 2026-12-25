package io.github.nikitasosnovski.onenote

import io.github.nikitasosnovski.onenote.graph.*
import io.github.nikitasosnovski.onenote.onenote.NoteReader
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.jupiter.api.Test
import kotlin.test.*

class GraphTest {
    @Test fun `foreign continuation URLs cannot receive the bearer token`() {
        listOf("https://evil.example/v1.0/me/onenote/pages", "http://graph.microsoft.com/v1.0/me/onenote/pages", "https://graph.microsoft.com@evil.example/v1.0/me/onenote/pages").forEach {
            assertFailsWith<IllegalArgumentException> { GraphClient.validateUrl(it) }
        }
    }

    @Test fun `pagination preserves continuation and checks collection`() = runBlocking<Unit> {
        val next = GraphClient.ROOT + "notebooks?skip=50"
        val http = HttpClient(MockEngine { request ->
            assertEquals("Bearer test-token", request.headers[HttpHeaders.Authorization])
            respond("""{"value":[{"id":"n1"}],"@odata.nextLink":"$next"}""", HttpStatusCode.OK)
        })
        http.use {
            val reader = NoteReader(GraphClient(http) { "test-token" })
            assertEquals(next, reader.list("notebooks")["next_cursor"]!!.jsonPrimitive.content)
            assertFailsWith<IllegalArgumentException> { reader.list("sections", next) }
        }
    }

    @Test fun `failed writes are not automatically retried`() = runBlocking {
        var calls = 0
        HttpClient(MockEngine { calls++; respond("unavailable", HttpStatusCode.ServiceUnavailable) }).use { http ->
            assertFailsWith<GraphException> { GraphClient(http) { "test" }.createPage("section", "text/html", "test".toByteArray()) }
        }
        assertEquals(1, calls)
    }

    @Test fun `note reading preserves links and labels untranscribed attachments`() {
        val text = NoteReader.readableText("<h1>Title</h1><p>Read <a href='https://example.com'>source</a></p><table><tr><td>A</td><td>B</td></tr></table><object data-attachment='guide.pdf'></object>")
        assertContains(text, "https://example.com")
        assertContains(text, "A |")
        assertContains(text, "[Attachment: guide.pdf]")
    }
}
