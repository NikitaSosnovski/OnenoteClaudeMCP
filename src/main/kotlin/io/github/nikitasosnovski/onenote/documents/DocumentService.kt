package io.github.nikitasosnovski.onenote.documents

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder
import com.openhtmltopdf.util.XRLog
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.safety.Safelist
import java.io.ByteArrayOutputStream
import java.nio.file.Path
import java.util.UUID

enum class PdfMode { ATTACHMENT, PRINTOUT, BOTH }
data class PagePayload(val contentType: String, val bytes: ByteArray)

class DocumentService(private val fontPath: Path? = null) {
    private val extensions = listOf(TablesExtension.create())
    private val parser = Parser.builder().extensions(extensions).build()
    private val renderer = HtmlRenderer.builder().extensions(extensions).escapeHtml(true).sanitizeUrls(true).build()

    fun html(title: String, markdown: String): String {
        require(title.isNotBlank() && title.length <= 200) { "Title must contain 1–200 characters." }
        require(markdown.isNotBlank() && markdown.length <= 200_000) { "Document must contain 1–200000 characters." }
        val allowed = Safelist.basic().addTags("h1", "h2", "h3", "h4", "h5", "h6", "table", "thead", "tbody", "tr", "th", "td", "hr")
        // No img, style, raw HTML, external CSS, or file resource references from the caller.
        val body = Jsoup.clean(renderer.render(parser.parse(markdown)), allowed)
        val doc = Jsoup.parse("<html><head></head><body></body></html>")
        doc.title(title)
        doc.body().html(body)
        doc.outputSettings().syntax(Document.OutputSettings.Syntax.xml).charset(Charsets.UTF_8)
        return doc.outerHtml()
    }

    fun pdf(title: String, markdown: String): ByteArray {
        val doc = Jsoup.parse(html(title, markdown))
        doc.head().appendElement("style").text("""
            @page { size: A4; margin: 18mm; @bottom-center { content: counter(page); } }
            body { font-family: DocumentFont, sans-serif; font-size: 11pt; line-height: 1.4; }
            h1,h2,h3 { page-break-after: avoid; }
            table { border-collapse: collapse; width: 100%; }
            td,th { border: 1px solid #cccccc; padding: 5px; }
            pre { white-space: pre-wrap; font-size: 9pt; }
        """.trimIndent())
        doc.outputSettings().syntax(Document.OutputSettings.Syntax.xml)
        XRLog.setLoggingEnabled(false)
        return ByteArrayOutputStream().use { output ->
            val builder = PdfRendererBuilder().useFastMode().withHtmlContent(doc.outerHtml(), null).toStream(output)
            // Even renderer-level resource requests must not reach the network or filesystem.
            builder.useUriResolver { _, _ -> null }
            fontPath?.let { builder.useFont(it.toFile(), "DocumentFont") }
            builder.run()
            output.toByteArray()
        }
    }

    fun notePayload(title: String, markdown: String): PagePayload = checked(PagePayload("text/html; charset=utf-8", html(title, markdown).toByteArray(Charsets.UTF_8)))

    fun pdfPayload(title: String, markdown: String, mode: PdfMode): PagePayload {
        val pdf = pdf(title, markdown)
        if (mode != PdfMode.ATTACHMENT) {
            org.apache.pdfbox.pdmodel.PDDocument.load(pdf).use {
                require(it.numberOfPages <= 20) { "Printouts are limited to 20 PDF pages in this version. Shorten the document or explicitly choose attachment mode." }
            }
        }
        val doc = Jsoup.parse("<html><head></head><body></body></html>")
        doc.title(title)
        doc.body().appendElement("h1").text(title)
        doc.body().appendElement("p").text("Generated document. The printout, when present, consists of images; the PDF attachment preserves the original file.")
        val filename = title.replace(Regex("[^\\p{L}\\p{N} ._-]"), "_").take(80) + ".pdf"
        if (mode != PdfMode.PRINTOUT) doc.body().appendElement("object")
            .attr("data", "name:document").attr("data-attachment", filename).attr("type", "application/pdf")
        if (mode != PdfMode.ATTACHMENT) doc.body().appendElement("img")
            .attr("data-render-src", "name:document").attr("alt", "PDF printout").attr("width", "800")
        doc.outputSettings().syntax(Document.OutputSettings.Syntax.xml)
        val boundary = "onenote-${UUID.randomUUID()}"
        val bytes = ByteArrayOutputStream().use { output ->
            fun text(value: String) { output.write(value.toByteArray(Charsets.UTF_8)) }
            text("--$boundary\r\nContent-Disposition: form-data; name=\"Presentation\"\r\nContent-Type: text/html; charset=utf-8\r\n\r\n${doc.outerHtml()}\r\n")
            text("--$boundary\r\nContent-Disposition: form-data; name=\"document\"\r\nContent-Type: application/pdf\r\n\r\n")
            output.write(pdf)
            text("\r\n--$boundary--\r\n")
            output.toByteArray()
        }
        return checked(PagePayload("multipart/form-data; boundary=$boundary", bytes))
    }

    private fun checked(payload: PagePayload): PagePayload {
        require(payload.bytes.size <= 3_900_000) { "Complete request exceeds the 3.9 MB application limit. Shorten the document." }
        return payload
    }
}
