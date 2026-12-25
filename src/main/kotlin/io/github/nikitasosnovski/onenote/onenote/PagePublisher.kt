package io.github.nikitasosnovski.onenote.onenote

import io.github.nikitasosnovski.onenote.documents.*
import io.github.nikitasosnovski.onenote.graph.GraphClient
import io.github.nikitasosnovski.onenote.operations.OperationStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import java.security.MessageDigest

class PagePublisher(private val graph: GraphClient, private val documents: DocumentService, private val operations: OperationStore) {
    private val mutex = Mutex()
    suspend fun create(section: String, title: String, markdown: String, requestId: String, mode: PdfMode?): JsonObject = mutex.withLock {
        GraphClient.id(section)
        val input = JsonArray(listOf(section, title, markdown, mode?.name ?: "NOTE").map(::JsonPrimitive)).toString()
        val fingerprint = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val payload = if (mode == null) documents.notePayload(title, markdown) else documents.pdfPayload(title, markdown, mode)
        operations.reserve(requestId, fingerprint)?.let { return@withLock Json.parseToJsonElement(it).jsonObject }
        val page = graph.createPage(section, payload.contentType, payload.bytes)
        val result = buildJsonObject {
            put("page_id", page["id"] ?: JsonNull)
            put("title", page["title"] ?: JsonPrimitive(title))
            put("links", page["links"] ?: JsonObject(emptyMap()))
            put("requested_mode", mode?.name?.lowercase() ?: "note")
            put("creation_status", "created")
            put("verification_status", "not_verified")
            put("notice", "Open the OneNote link to check the attachment and all printout pages. Creation success alone does not verify rendering.")
        }
        operations.complete(requestId, result.toString())
        result
    }
}
