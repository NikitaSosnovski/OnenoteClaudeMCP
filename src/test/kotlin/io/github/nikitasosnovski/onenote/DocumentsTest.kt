package io.github.nikitasosnovski.onenote

import io.github.nikitasosnovski.onenote.documents.*
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.jupiter.api.Test
import kotlin.test.*

class DocumentsTest {
    private val service = DocumentService()

    @Test fun `pdf contains readable headings code and tables`() {
        val bytes = service.pdf("Study guide", "# Binary trees\n\nA tree has nodes.\n\n```kotlin\nval root = 1\n```\n\n| Term | Meaning |\n| --- | --- |\n| Leaf | No children |")
        PDDocument.load(bytes).use { pdf ->
            val text = PDFTextStripper().getText(pdf)
            assertTrue(pdf.numberOfPages >= 1)
            assertContains(text, "Binary trees")
            assertContains(text, "val root = 1")
            assertContains(text, "No children")
        }
    }

    @Test fun `caller html and images cannot become active renderer resources`() {
        val html = service.html("<title>", "<script>alert(1)</script>\n\n![secret](file:///C:/secret.txt)\n\n[bad](javascript:alert(1))")
        assertFalse(html.contains("<script>"))
        assertFalse(html.contains("<img"))
        assertFalse(html.contains("href=\"javascript:"))
        assertContains(html, "&lt;title&gt;")
    }

    @Test fun `invalid document inputs fail before rendering`() {
        assertFailsWith<IllegalArgumentException> { service.pdf("", "text") }
        assertFailsWith<IllegalArgumentException> { service.pdf("title", "x".repeat(200001)) }
    }
}
