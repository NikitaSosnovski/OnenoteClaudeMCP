package io.github.nikitasosnovski.onenote

import kotlinx.serialization.json.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.test.*

class StdioTest {
    @TempDir lateinit var directory: Path

    @Test @Timeout(40) fun `real process initializes lists tools reports errors and exits on EOF`() {
        val javaExecutable = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        val builder = ProcessBuilder(javaExecutable, "--enable-native-access=ALL-UNNAMED", "-cp", System.getProperty("app.classpath"),
            "io.github.nikitasosnovski.onenote.MainKt", "serve-stdio")
        builder.environment().apply {
            put("ONENOTE_DATA_DIR", directory.toString())
            put("ONENOTE_CONFIG", directory.resolve("missing.properties").toString())
            remove("MICROSOFT_CLIENT_ID")
        }
        builder.redirectError(directory.resolve("stderr.log").toFile())
        val process = builder.start()
        try {
            val input = process.outputStream.bufferedWriter()
            val output = process.inputStream.bufferedReader()
            fun send(json: String) { input.write(json); input.newLine(); input.flush() }
            fun receive(id: Int): JsonObject {
                while (true) {
                    val line = java.util.concurrent.CompletableFuture.supplyAsync { output.readLine() }.get(15, TimeUnit.SECONDS)
                    assertNotNull(line, "Server closed stdout before responding")
                    val message = Json.parseToJsonElement(line).jsonObject
                    if (message["id"]?.jsonPrimitive?.intOrNull == id) return message
                }
            }
            send("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"test","version":"1"}}}""")
            assertTrue("result" in receive(1))
            send("""{"jsonrpc":"2.0","method":"notifications/initialized"}""")
            send("""{"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}}""")
            val tools = receive(2).getValue("result").jsonObject.getValue("tools").jsonArray
            assertEquals(8, tools.size)
            assertTrue(tools.any { it.jsonObject["name"]?.jsonPrimitive?.content == "create_pdf_page" })
            send("""{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"list_sections","arguments":{"parent_type":"invalid","parent_id":"test"}}}""")
            assertTrue(receive(3).getValue("result").jsonObject.getValue("isError").jsonPrimitive.boolean)
            send("""{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"create_pdf_page","arguments":{"section_id":"x","title":"test","markdown":"test","request_id":"test-12345","mode":"invalid"}}}""")
            assertTrue(receive(4).getValue("result").jsonObject.getValue("isError").jsonPrimitive.boolean)
            input.close()
            assertTrue(process.waitFor(10, TimeUnit.SECONDS), "Server must stop on stdin EOF")
            assertEquals(0, process.exitValue())
        } finally {
            process.destroyForcibly()
        }
    }
}
