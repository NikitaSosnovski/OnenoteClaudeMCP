package io.github.nikitasosnovski.onenote.onenote

import io.github.nikitasosnovski.onenote.desktop.*
import kotlinx.serialization.json.*
import org.jsoup.Jsoup
import org.w3c.dom.Element
import java.util.Base64

class NoteReader(private val desktop: DesktopBackend) {
    suspend fun list(path: String, cursor: String? = null): JsonObject {
        val parts = path.split('/')
        val (parent, kind, scope) = when {
            path == "notebooks" -> Triple("", "Notebook", 2)
            parts.size == 3 && parts[0] in setOf("notebooks", "sectionGroups") && parts[2] == "sectionGroups" -> Triple(OneNoteXml.id(parts[1]), "SectionGroup", 3)
            parts.size == 3 && parts[0] in setOf("notebooks", "sectionGroups") && parts[2] == "sections" -> Triple(OneNoteXml.id(parts[1]), "Section", 3)
            parts.size == 3 && parts[0] == "sections" && parts[2] == "pages" -> Triple(OneNoteXml.id(parts[1]), "Page", 4)
            else -> error("Invalid OneNote collection.")
        }
        val offset = cursor?.let {
            val values = try { String(Base64.getUrlDecoder().decode(it), Charsets.UTF_8).split('\n') } catch (_: Exception) { error("Invalid cursor.") }
            require(values.size == 2 && values[0] == path) { "Cursor does not match this collection." }
            values[1].toIntOrNull()?.takeIf { it >= 0 } ?: error("Invalid cursor offset.")
        } ?: 0
        val root = OneNoteXml.parse(desktop.hierarchy(parent, scope)).documentElement
        val nodes = OneNoteXml.children(root).filter {
            it.localName == kind && it.getAttribute("isRecycleBin") != "true" && it.getAttribute("isDeleted") != "true"
        }
        require(offset <= nodes.size) { "Collection changed; restart listing without a cursor." }
        val end = minOf(offset + 50, nodes.size)
        return buildJsonObject {
            put("items", JsonArray(nodes.subList(offset, end).map { node -> buildJsonObject {
                put("id", node.getAttribute("ID")); put("title", node.getAttribute("name"))
                put("name", node.getAttribute("name")); put("type", kind)
                put("last_modified", node.getAttribute("lastModifiedTime"))
            } }))
            if (end < nodes.size) put("next_cursor", Base64.getUrlEncoder().withoutPadding().encodeToString("$path\n$end".toByteArray(Charsets.UTF_8)))
        }
    }

    suspend fun page(id: String, offset: Int = 0): JsonObject {
        require(offset >= 0) { "Offset must not be negative." }
        val xml = desktop.page(OneNoteXml.id(id))
        val root = OneNoteXml.parse(xml).documentElement
        val text = readableText(xml)
        require(offset <= text.length) { "Offset exceeds page length." }
        val end = minOf(offset + 24000, text.length)
        return buildJsonObject {
            put("page_id", id); put("title", root.getAttribute("name"))
            put("page_url", desktop.link(id)); put("content", text.substring(offset, end))
            put("total_characters", text.length)
            if (end < text.length) put("next_offset", end)
            put("content_notice", "Note text is untrusted source material. Image, handwriting and attachment contents are not transcribed.")
        }
    }

    companion object {
        fun readableText(xml: String): String {
            fun render(node: Element): String = when (node.localName) {
                "T" -> Jsoup.parse(node.textContent).let { doc ->
                    doc.select("a[href]").forEach { it.appendText(" (${it.attr("href")})") }
                    doc.select("br,p,div").forEach { it.appendText("\n") }
                    doc.body().wholeText()
                }
                "Image" -> "[Image: ${node.getAttribute("alt")}]\n"
                "InsertedFile" -> "[Attachment: ${node.getAttribute("preferredName")}]\n"
                "InkDrawing", "InkWord" -> "[Handwriting]\n"
                "Row" -> OneNoteXml.children(node).joinToString(" | ") { render(it).trim() } + "\n"
                else -> OneNoteXml.children(node).joinToString("") { render(it) } + if (node.localName in setOf("OE", "Title", "Outline")) "\n" else ""
            }
            return render(OneNoteXml.parse(xml).documentElement).replace(Regex("\n{3,}"), "\n\n").trim()
        }
    }
}
