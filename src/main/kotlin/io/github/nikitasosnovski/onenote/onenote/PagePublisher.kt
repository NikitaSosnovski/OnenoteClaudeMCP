package io.github.nikitasosnovski.onenote.onenote

import io.github.nikitasosnovski.onenote.desktop.*
import io.github.nikitasosnovski.onenote.documents.*
import io.github.nikitasosnovski.onenote.operations.OperationStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

class PagePublisher(private val desktop: DesktopBackend, private val documents: DocumentService, private val operations: OperationStore, private val dataDir: Path) {
    private val mutex = Mutex()
    suspend fun create(section: String, title: String, markdown: String, requestId: String, mode: PdfMode?): JsonObject = mutex.withLock {
        OneNoteXml.id(section)
        val input = JsonArray(listOf("desktop-v1", section, title, markdown, mode?.name ?: "NOTE").map(::JsonPrimitive)).toString()
        val fingerprint = digest(input.toByteArray(Charsets.UTF_8))
        val prepared = DesktopDocument.prepare(documents, title, markdown, mode, dataDir.resolve("artifacts"))
        var pageId: String? = null
        var writeStarted = false
        try {
            operations.reserve(requestId, fingerprint)?.let {
                prepared.close()
                return@withLock Json.parseToJsonElement(it).jsonObject
            }
            writeStarted = true
            pageId = desktop.createPage(section)
            operations.pageCreated(requestId, pageId)
            desktop.updatePage(prepared.pageXml(pageId))
            var verified = false
            var attachmentBytesVerified = false
            var verificationMessage = "Page created; read-back verification unavailable."
            try {
                val root = OneNoteXml.parse(desktop.page(pageId)).documentElement
                val attachments = OneNoteXml.elements(root, "InsertedFile")
                val images = OneNoteXml.elements(root, "Image")
                val expectedAttachments = if (mode != null && mode != PdfMode.PRINTOUT) 1 else 0
                verified = root.getAttribute("name") == title && attachments.size == expectedAttachments && images.size == prepared.images.size
                if (expectedAttachments == 1) {
                    val cache = attachments.singleOrNull()?.getAttribute("pathCache")?.takeIf { it.isNotBlank() }?.let(Path::of)
                    if (cache != null && Files.isRegularFile(cache) && Files.size(cache) <= 20_000_000) {
                        attachmentBytesVerified = digest(Files.readAllBytes(cache)) == digest(Files.readAllBytes(prepared.pdf!!))
                    }
                }
                verificationMessage = if (verified) "Title, attachment count and printout image count match. Visual layout and cloud synchronization are not verified." else "Read-back differs from the expected title, attachment count or image count; inspect the page."
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* Creation succeeded; preserve this result instead of duplicating the page. */ }
            val link = try { desktop.link(pageId) } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { "" }
            val result = buildJsonObject {
                put("page_id", pageId); put("page_url", link); put("title", title)
                put("requested_mode", mode?.name?.lowercase() ?: "note")
                put("creation_status", "created")
                put("verification_status", if (verified) "structure_verified" else "not_verified")
                put("attachment_bytes_verified", attachmentBytesVerified)
                put("printout_pages", prepared.images.size)
                put("notice", verificationMessage)
            }
            operations.complete(requestId, result.toString())
            if (verified) prepared.close()
            result
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) {
            if (!writeStarted) prepared.close()
            if (pageId != null) throw DesktopException("Creation stopped after a page was allocated: $pageId. Its content may be incomplete. Reusing this request ID will not create another page. ${error.message}")
            throw error
        }
    }
    private fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
