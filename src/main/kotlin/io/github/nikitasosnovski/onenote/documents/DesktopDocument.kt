package io.github.nikitasosnovski.onenote.documents

import io.github.nikitasosnovski.onenote.desktop.OneNoteXml
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.rendering.PDFRenderer
import org.jsoup.Jsoup
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO

data class PrintoutImage(val path: Path, val width: Float, val height: Float)

class DesktopDocument(val title: String, val html: String, val pdf: Path?, val images: List<PrintoutImage>, val mode: PdfMode?, private val directory: Path?) : AutoCloseable {
    fun pageXml(pageId: String): String {
        val doc = OneNoteXml.document()
        val page = OneNoteXml.add(doc, "Page", "ID" to pageId)
        val titleNode = OneNoteXml.add(OneNoteXml.add(OneNoteXml.add(page, "Title"), "OE"), "T")
        titleNode.textContent = org.jsoup.nodes.Entities.escape(title)
        if (mode == null) {
            val outline = OneNoteXml.add(page, "Outline")
            OneNoteXml.add(outline, "Position", "x" to "36", "y" to "90", "z" to "0")
            val children = OneNoteXml.add(outline, "OEChildren")
            Jsoup.parse(html).body().children().forEach { appendBlock(children, it) }
        }
        if (pdf != null && mode != PdfMode.PRINTOUT) {
            val attachment = OneNoteXml.add(page, "InsertedFile", "pathSource" to pdf.toAbsolutePath().toString(), "preferredName" to "${safeName(title)}.pdf")
            OneNoteXml.add(attachment, "Position", "x" to "36", "y" to "90", "z" to "0")
        }
        var y = if (mode == PdfMode.BOTH) 180f else 90f
        images.forEachIndexed { index, image ->
            val node = OneNoteXml.add(page, "Image", "format" to "png", "isPrintOut" to "true", "originalPageNumber" to index.toString(), "alt" to "$title — page ${index + 1}")
            OneNoteXml.add(node, "Position", "x" to "36", "y" to y.toString(), "z" to "0")
            OneNoteXml.add(node, "Size", "width" to image.width.toString(), "height" to image.height.toString())
            OneNoteXml.add(node, "File", "path" to image.path.toAbsolutePath().toString())
            y += image.height + 18f
        }
        return OneNoteXml.serialize(doc)
    }
    override fun close() {
        images.forEach { Files.deleteIfExists(it.path) }
        pdf?.let { Files.deleteIfExists(it) }
        directory?.let { Files.deleteIfExists(it) }
    }
    companion object {
        private fun appendBlock(parent: org.w3c.dom.Element, block: org.jsoup.nodes.Element) {
            fun text(value: String) { OneNoteXml.add(OneNoteXml.add(parent, "OE"), "T").textContent = value }
            when (block.tagName()) {
                "table" -> {
                    val rows = block.select("tr")
                    val count = rows.maxOfOrNull { it.children().size } ?: 0
                    if (count == 0) return
                    val table = OneNoteXml.add(OneNoteXml.add(parent, "OE"), "Table", "bordersVisible" to "true", "hasHeaderRow" to "true")
                    val columns = OneNoteXml.add(table, "Columns")
                    repeat(count) { OneNoteXml.add(columns, "Column", "index" to it.toString(), "width" to "180") }
                    rows.forEach { row ->
                        val targetRow = OneNoteXml.add(table, "Row")
                        repeat(count) { column ->
                            val children = OneNoteXml.add(OneNoteXml.add(targetRow, "Cell"), "OEChildren")
                            OneNoteXml.add(OneNoteXml.add(children, "OE"), "T").textContent = row.children().getOrNull(column)?.html().orEmpty()
                        }
                    }
                }
                "ul", "ol" -> block.children().forEachIndexed { index, li ->
                    val own = li.clone().apply { select("ul,ol").remove() }
                    text((if (block.tagName() == "ol") "${index + 1}. " else "• ") + own.html())
                    li.children().filter { it.tagName() in setOf("ul", "ol") }.forEach { appendBlock(parent, it) }
                }
                "pre" -> text(org.jsoup.nodes.Entities.escape(block.wholeText()).replace("\n", "<br/>"))
                "h1", "h2", "h3", "h4", "h5", "h6" -> text("<span style=\"font-weight:bold;font-size:16pt\">${block.html()}</span>")
                "hr" -> text("────────────")
                else -> text(block.html())
            }
        }
        fun safeName(title: String) = title.replace(Regex("[^\\p{L}\\p{N} ._-]"), "_").take(80)
        fun prepare(service: DocumentService, title: String, markdown: String, mode: PdfMode?, dataDir: Path): DesktopDocument {
            val html = service.html(title, markdown)
            if (mode == null) return DesktopDocument(title, html, null, emptyList(), null, null)
            val bytes = service.pdf(title, markdown)
            require(bytes.size <= 20_000_000) { "PDF exceeds the 20 MB application limit." }
            Files.createDirectories(dataDir)
            val directory = Files.createTempDirectory(dataDir, "document-")
            val pdf = directory.resolve("document.pdf")
            val images = mutableListOf<PrintoutImage>()
            try {
                Files.write(pdf, bytes)
                if (mode != PdfMode.ATTACHMENT) PDDocument.load(bytes).use { document ->
                    require(document.numberOfPages <= 20) { "Printouts are limited to 20 PDF pages. Shorten the document or choose attachment mode." }
                    val renderer = PDFRenderer(document)
                    var imageBytes = 0L
                    repeat(document.numberOfPages) { index ->
                        val path = directory.resolve("page-$index.png")
                        val rectangle = document.getPage(index).cropBox
                        images.add(PrintoutImage(path, rectangle.width, rectangle.height))
                        val image = renderer.renderImageWithDPI(index, 144f)
                        try { check(ImageIO.write(image, "png", path.toFile())) } finally { image.flush() }
                        imageBytes += Files.size(path)
                        require(imageBytes <= 60_000_000) { "Printout images exceed the 60 MB application limit." }
                    }
                }
                return DesktopDocument(title, html, pdf, images, mode, directory)
            } catch (error: Exception) {
                DesktopDocument(title, html, pdf, images, mode, directory).close()
                throw error
            }
        }
    }
}
