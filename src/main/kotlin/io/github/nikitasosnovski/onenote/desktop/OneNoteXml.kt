package io.github.nikitasosnovski.onenote.desktop

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.io.StringWriter
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

object OneNoteXml {
    const val NS = "http://schemas.microsoft.com/office/onenote/2013/onenote"
    private fun factory() = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        setFeature("http://xml.org/sax/features/external-general-entities", false)
        setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
        setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
    }
    fun parse(xml: String): Document = factory().newDocumentBuilder().parse(InputSource(StringReader(xml)))
    fun document(): Document = factory().newDocumentBuilder().newDocument()
    fun serialize(doc: Document): String = StringWriter().also {
        TransformerFactory.newInstance().apply {
            setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
            setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "")
        }.newTransformer().transform(DOMSource(doc), StreamResult(it))
    }.toString()
    fun add(parent: Node, name: String, vararg attrs: Pair<String, String>): Element {
        val doc = if (parent is Document) parent else parent.ownerDocument
        return doc.createElementNS(NS, "one:$name").also { e ->
            attrs.forEach { e.setAttribute(it.first, it.second) }; parent.appendChild(e)
        }
    }
    fun children(parent: Node): List<Element> = (0 until parent.childNodes.length).mapNotNull { parent.childNodes.item(it) as? Element }
    fun elements(parent: Element, name: String): List<Element> = parent.getElementsByTagNameNS(NS, name).let { nodes ->
        (0 until nodes.length).map { nodes.item(it) as Element }
    }
    fun id(id: String): String {
        require(id.isNotBlank() && id.length <= 1024 && !id.any { it.isISOControl() }) { "Invalid OneNote object ID." }
        return id
    }
}
