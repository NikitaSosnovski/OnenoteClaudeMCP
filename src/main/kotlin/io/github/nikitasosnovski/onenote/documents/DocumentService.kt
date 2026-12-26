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

enum class PdfMode { ATTACHMENT, PRINTOUT, BOTH }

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

}
