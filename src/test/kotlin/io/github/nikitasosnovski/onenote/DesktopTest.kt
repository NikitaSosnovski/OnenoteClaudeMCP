package io.github.nikitasosnovski.onenote

import io.github.nikitasosnovski.onenote.desktop.*
import io.github.nikitasosnovski.onenote.documents.*
import io.github.nikitasosnovski.onenote.onenote.*
import io.github.nikitasosnovski.onenote.operations.OperationStore
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.*

class FakeDesktop : DesktopBackend {
    var hierarchyXml = "<one:Notebooks xmlns:one='${OneNoteXml.NS}'/>"
    var pageXml = ""
    var creates = 0
    var failUpdate = false
    override suspend fun hierarchy(id: String, scope: Int) = hierarchyXml
    override suspend fun page(id: String) = pageXml
    override suspend fun createPage(sectionId: String): String { creates++; return "created-page" }
    override suspend fun link(id: String) = "onenote:#page-id=$id"
    override suspend fun updatePage(xml: String) {
        if (failUpdate) throw DesktopException("simulated update failure")
        val doc = OneNoteXml.parse(xml)
        val root = doc.documentElement
        root.setAttribute("name", org.jsoup.Jsoup.parse(OneNoteXml.elements(root, "T").first().textContent).text())
        OneNoteXml.elements(root, "InsertedFile").forEach { it.setAttribute("pathCache", it.getAttribute("pathSource")) }
        pageXml = OneNoteXml.serialize(doc)
    }
}

class DesktopTest {
    @TempDir lateinit var directory: Path

    @Test fun `listing keeps direct children and excludes recycle bins`() = runBlocking {
        val fake = FakeDesktop()
        fake.hierarchyXml = """<one:Notebook xmlns:one="${OneNoteXml.NS}"><one:Section ID="direct" name="Direct"/><one:SectionGroup ID="nested" name="Group"><one:Section ID="hidden" name="Nested"/></one:SectionGroup><one:SectionGroup ID="trash" name="Bin" isRecycleBin="true"/></one:Notebook>"""
        val reader = NoteReader(fake)
        assertEquals(1, reader.list("notebooks/notebook/sections").getValue("items").jsonArray.size)
        assertEquals(1, reader.list("notebooks/notebook/sectionGroups").getValue("items").jsonArray.size)
    }

    @Test fun `cursor is bound to collection and traverses every item`() = runBlocking<Unit> {
        val fake = FakeDesktop()
        fake.hierarchyXml = "<one:Notebooks xmlns:one='${OneNoteXml.NS}'>" + (1..51).joinToString("") { "<one:Notebook ID='n$it' name='Notebook $it'/>" } + "</one:Notebooks>"
        val reader = NoteReader(fake)
        val first = reader.list("notebooks")
        assertEquals(50, first.getValue("items").jsonArray.size)
        val cursor = first.getValue("next_cursor").jsonPrimitive.content
        assertEquals(1, reader.list("notebooks", cursor).getValue("items").jsonArray.size)
        assertFailsWith<IllegalArgumentException> { reader.list("sections/s/pages", cursor) }
    }

    @Test fun `page text includes table cells links unicode and attachment labels`() {
        val text = NoteReader.readableText("""<one:Page xmlns:one="${OneNoteXml.NS}"><one:Title><one:OE><one:T>Grüße</one:T></one:OE></one:Title><one:Outline><one:OEChildren><one:OE><one:Table><one:Row><one:Cell><one:OEChildren><one:OE><one:T>A</one:T></one:OE></one:OEChildren></one:Cell><one:Cell><one:OEChildren><one:OE><one:T><![CDATA[<a href="https://example.com">B</a>]]></one:T></one:OE></one:OEChildren></one:Cell></one:Row></one:Table></one:OE></one:OEChildren></one:Outline><one:InsertedFile preferredName="guide.pdf"/></one:Page>""")
        assertContains(text, "Grüße")
        assertContains(text, "A | B (https://example.com)")
        assertContains(text, "[Attachment: guide.pdf]")
    }

    @Test fun `XML rejects external entities`() {
        assertFails { OneNoteXml.parse("<!DOCTYPE foo [<!ENTITY xxe SYSTEM 'file:///secret'>]><foo>&xxe;</foo>") }
    }

    @Test fun `ordinary notes use native tables instead of unsupported HTML table text`() {
        val note = DesktopDocument.prepare(DocumentService(), "Title", "# Heading\n\n- First\n- Second\n\n| Key | Value |\n| --- | --- |\n| One | Two |", null, directory)
        note.use {
            val root = OneNoteXml.parse(it.pageXml("page-id")).documentElement
            assertEquals(1, OneNoteXml.elements(root, "Table").size)
            assertEquals(2, OneNoteXml.elements(root, "Row").size)
            assertEquals(4, OneNoteXml.elements(root, "Cell").size)
            assertFalse(OneNoteXml.elements(root, "T").any { text -> text.textContent.contains("<table") })
            val text = NoteReader.readableText(it.pageXml("page-id"))
            assertContains(text, "First")
            assertContains(text, "One | Two")
        }
    }

    @Test fun `all PDF modes create expected desktop XML and replay without duplicate writes`() = runBlocking {
        for (mode in PdfMode.entries) {
            val fake = FakeDesktop()
            OperationStore(directory.resolve("${mode.name}.db")).use { store ->
                val publisher = PagePublisher(fake, DocumentService(), store, directory)
                val first = publisher.create("section", "Test & <title>", "# Hello\n\nPDF content.", "request-${mode.name}", mode)
                assertEquals("structure_verified", first.getValue("verification_status").jsonPrimitive.content)
                val root = OneNoteXml.parse(fake.pageXml).documentElement
                assertEquals(if (mode == PdfMode.PRINTOUT) 0 else 1, OneNoteXml.elements(root, "InsertedFile").size)
                assertEquals(if (mode == PdfMode.ATTACHMENT) 0 else 1, OneNoteXml.elements(root, "Image").size)
                assertEquals(first, publisher.create("section", "Test & <title>", "# Hello\n\nPDF content.", "request-${mode.name}", mode))
                assertEquals(1, fake.creates)
            }
        }
    }

    @Test fun `failed update preserves allocated page ID and blocks duplicate creation`() = runBlocking {
        val fake = FakeDesktop().apply { failUpdate = true }
        OperationStore(directory.resolve("partial.db")).use { store ->
            val publisher = PagePublisher(fake, DocumentService(), store, directory)
            val error = assertFailsWith<DesktopException> { publisher.create("section", "Test", "Notes", "request-123", null) }
            assertContains(error.message!!, "created-page")
            val replay = assertFailsWith<IllegalStateException> { publisher.create("section", "Test", "Notes", "request-123", null) }
            assertContains(replay.message!!, "created-page")
            assertEquals(1, fake.creates)
        }
    }
}
